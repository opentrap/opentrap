#!/usr/bin/env python3
"""Validate a built Jekyll site using only the Python 3 standard library.

The HTML checks cover a structural and accessibility subset, not full W3C
validation. Build first, then run:

    jekyll build --source docs --destination _site
    python3 tools/check-site.py --source docs --site _site --baseurl /open-suite
"""

from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import sys
from dataclasses import dataclass
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import unquote, urlsplit

IGNORED_SCHEMES = {"mailto", "http", "https", "javascript", "data", "tel", "ftp"}
CAPTURE_TAGS = {"a", "button", "h1", "h2", "h3", "h4", "h5", "h6"}
VOID_TAGS = {
    "area", "base", "br", "col", "embed", "hr", "img", "input", "link",
    "meta", "param", "source", "track", "wbr",
}
FRONT_MATTER_KEY = re.compile(r"^([A-Za-z][A-Za-z0-9_-]*)\s*:\s*(.*)$")
CSS_RULE_BLOCK = re.compile(r"([^{}]*)\{([^{}]*)\}")
TEXT_VARS = (
    "--ink", "--text", "--fg", "--foreground", "--text-color", "--color-text",
    "--body-text", "--body-color", "--font-color",
)
MUTED_VARS = (
    "--muted", "--muted-text", "--text-muted", "--color-muted", "--fg-muted",
    "--secondary-text", "--muted-ink", "--subtle-text",
)
BG_VARS = (
    "--bg", "--background", "--page-bg", "--bg-color", "--color-bg",
    "--background-color", "--body-bg", "--surface", "--paper",
)
SOFT_VARS = ("--soft", "--soft-bg", "--subtle-bg", "--surface-soft")
CARD_VARS = ("--card",)
ACCENT_SOFT_VARS = ("--accent-soft",)
ORANGE_VARS = ("--orange", "--accent", "--link-color", "--primary")
ON_ORANGE_VARS = ("--on-orange",)
CODE_BG_VARS = ("--code-bg",)
CODE_INK_VARS = ("--code-ink",)
INLINE_CODE_BG_VARS = ("--inline-code-bg",)
PALETTE_VARS = {
    "bg": BG_VARS,
    "soft": SOFT_VARS,
    "card": CARD_VARS,
    "accent_soft": ACCENT_SOFT_VARS,
    "ink": TEXT_VARS,
    "muted": MUTED_VARS,
    "orange": ORANGE_VARS,
    "on_orange": ON_ORANGE_VARS,
    "code_bg": CODE_BG_VARS,
    "code_ink": CODE_INK_VARS,
    "inline_code_bg": INLINE_CODE_BG_VARS,
}
CONTRAST_PAIRS = (
    ("ink", "bg"),
    ("muted", "bg"),
    ("orange", "bg"),
    ("ink", "soft"),
    ("muted", "soft"),
    ("orange", "soft"),
    ("ink", "card"),
    ("muted", "card"),
    ("ink", "accent_soft"),
    ("ink", "inline_code_bg"),
    ("on_orange", "orange"),
    ("code_ink", "code_bg"),
)
NAMED_COLORS = {
    "black": (0, 0, 0),
    "white": (255, 255, 255),
    "red": (255, 0, 0),
    "green": (0, 128, 0),
    "blue": (0, 0, 255),
    "gray": (128, 128, 128),
    "grey": (128, 128, 128),
    "darkgray": (169, 169, 169),
    "darkgrey": (169, 169, 169),
    "lightgray": (211, 211, 211),
    "lightgrey": (211, 211, 211),
}


def strip_yaml_comment(value: str) -> str:
    """Remove a trailing YAML comment without touching '#' inside quotes."""
    value = value.strip()
    quote = ""
    index = 0
    while index < len(value):
        char = value[index]
        if quote:
            if char == "\\" and index + 1 < len(value):
                index += 2
                continue
            if char == quote:
                quote = ""
        elif char in ("'", '"'):
            quote = char
        elif char == "#" and (index == 0 or value[index - 1].isspace()):
            return value[:index].rstrip()
        index += 1
    return value


class Reporter:
    """Collects check results and prints concise, actionable output."""

    def __init__(self) -> None:
        self.passed = 0
        self.failed = 0

    def check(self, name: str, problems: list[str], success: str, limit: int = 12) -> None:
        if problems:
            self.failed += 1
            print(f"FAIL: {name}: {len(problems)} issue(s)")
            for problem in problems[:limit]:
                print(f"  - {problem}")
            if len(problems) > limit:
                print(f"  - ... and {len(problems) - limit} more")
        else:
            self.passed += 1
            print(f"PASS: {name}: {success}")

    def note(self, message: str) -> None:
        print(f"NOTE: {message}")

    def summary(self) -> None:
        total = self.passed + self.failed
        print(f"Summary: {self.passed} passed, {self.failed} failed (of {total} checks).")
        if self.failed:
            print("FAIL: site validation failed; fix the issues above, rebuild and retry.")
        else:
            print("PASS: site validation succeeded.")


@dataclass(frozen=True)
class Element:
    tag: str
    attrs: dict[str, str]
    line: int


class PageParser(HTMLParser):
    """Small HTMLParser state machine for the structural subset we check."""

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.doctype = False
        self.lang = ""
        self.main_count = 0
        self.ids: dict[str, int] = {}
        self.duplicate_ids: list[str] = []
        self.elements: list[Element] = []
        self.images: list[tuple[str, str, int]] = []
        self.references: list[tuple[str, str, int]] = []
        self.captured: list[tuple[str, str, int, dict[str, str]]] = []
        self._open: list[dict] = []

    def handle_decl(self, decl: str) -> None:
        if decl.strip().lower().startswith("doctype"):
            self.doctype = True

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        tag = tag.lower()
        line = self.getpos()[0]
        values = {key.lower(): (value or "") for key, value in attrs}
        self.elements.append(Element(tag, values, line))
        if tag == "html":
            self.lang = values.get("lang", "").strip()
        if tag == "main":
            self.main_count += 1
        if tag == "img":
            self.images.append((values.get("alt", ""), values.get("aria-hidden", ""), line))
        identifier = values.get("id", "").strip()
        if identifier:
            if identifier in self.ids:
                self.duplicate_ids.append(
                    f'duplicate id="{identifier}" (lines {self.ids[identifier]} and {line})'
                )
            else:
                self.ids[identifier] = line
        for name in ("href", "src"):
            if name in values:
                self.references.append((name, values[name], line))
        if tag in CAPTURE_TAGS and tag not in VOID_TAGS:
            self._open.append({"tag": tag, "attrs": values, "line": line, "pieces": []})

    def handle_endtag(self, tag: str) -> None:
        tag = tag.lower()
        for index in range(len(self._open) - 1, -1, -1):
            frame = self._open[index]
            if frame["tag"] != tag:
                continue
            text = "".join(frame["pieces"]).strip()
            self.captured.append((tag, text, frame["line"], frame["attrs"]))
            del self._open[index]
            break

    def handle_data(self, data: str) -> None:
        for frame in self._open:
            frame["pieces"].append(data)

    def handle_entityref(self, name: str) -> None:
        self.handle_data(f"&{name};")

    def handle_charref(self, name: str) -> None:
        self.handle_data(f"&#{name};")


def display(path: Path, root: Path) -> str:
    try:
        return path.relative_to(root).as_posix()
    except ValueError:
        return path.as_posix()


def line_of(text: str, offset: int) -> int:
    return text.count("\n", 0, offset) + 1


def read_text(path: Path) -> str:
    return path.read_text(encoding="utf-8", errors="replace")


def read_front_matter(path: Path) -> dict[str, str] | None:
    """Parse a small, top-level subset of YAML front matter without PyYAML."""
    lines = read_text(path).splitlines()
    if not lines or lines[0].lstrip("\ufeff").strip() != "---":
        return None
    end = next(
        (index for index, line in enumerate(lines[1:], 1) if line.strip() in ("---", "...")),
        None,
    )
    if end is None:
        return None
    fields: dict[str, str] = {}
    for line in lines[1:end]:
        if line[:1].isspace():
            continue
        match = FRONT_MATTER_KEY.match(line)
        if not match:
            continue
        value = match.group(2).strip()
        quoted = len(value) >= 2 and value[0] == value[-1] and value[0] in ("'", '"')
        if not quoted:
            value = strip_yaml_comment(value)
        if len(value) >= 2 and value[0] == value[-1] and value[0] in ("'", '"'):
            value = value[1:-1].strip()
        fields[match.group(1).lower()] = value
    return fields


def source_markdown(source: Path) -> list[Path]:
    return sorted(
        path for path in source.rglob("*.md")
        if not any(part.startswith(("_", ".")) for part in path.relative_to(source).parts)
    )


def resolve_reference(
    ref: str, page: Path, site: Path, baseurl: str
) -> Path | None:
    """Resolve a site URL reference to a path under the built site, or None to skip."""
    parts = urlsplit(ref.strip())
    if parts.scheme or parts.netloc:
        return None
    path = unquote(parts.path)
    if not path:
        return None
    if baseurl and (path == baseurl or path.startswith(baseurl + "/")):
        path = path[len(baseurl):] or "/"
    if path.startswith("/"):
        candidate = site / path.lstrip("/")
    else:
        candidate = page.parent / path
    if path.endswith("/") or (candidate.exists() and candidate.is_dir()):
        candidate = candidate / "index.html"
    resolved = candidate.resolve()
    try:
        resolved.relative_to(site)
    except ValueError as exc:
        raise ValueError(f"reference escapes the built site: {ref!r}") from exc
    return resolved


def normalize_site_url(url: str, baseurl: str) -> str:
    path = unquote(urlsplit(url.strip()).path)
    if baseurl and (path == baseurl or path.startswith(baseurl + "/")):
        path = path[len(baseurl):] or "/"
    if len(path) > 1 and path.endswith("/"):
        path = path[:-1]
    return path or "/"


def check_front_matter(reporter: Reporter, markdown: list[Path]) -> None:
    problems: list[str] = []
    for path in markdown:
        fields = read_front_matter(path)
        if fields is None:
            problems.append(
                f"{path.as_posix()}: missing YAML front matter; add a leading --- block "
                "with layout and title"
            )
            continue
        missing = [key for key in ("layout", "title") if not fields.get(key, "").strip()]
        if missing:
            problems.append(f"{path.as_posix()}: front matter missing {' and '.join(missing)}")
    reporter.check(
        "front matter", problems,
        f"{len(markdown)} Markdown page(s) have layout and title",
    )


def check_build_output(reporter: Reporter, site: Path, source: Path) -> None:
    required = (
        "index.html",
        "download/index.html",
        "search/index.html",
        "search-index.json",
    )
    problems = [
        f"{name} is missing; run: jekyll build --source {source} --destination {site}"
        for name in required if not (site / name).is_file()
    ]
    reporter.check("build output", problems, f"all {len(required)} required outputs exist")


def parse_pages(site: Path) -> dict[Path, PageParser]:
    pages: dict[Path, PageParser] = {}
    for path in sorted(site.rglob("*.html")):
        parser = PageParser()
        parser.feed(read_text(path))
        parser.close()
        pages[path] = parser
    return pages


def check_structure(reporter: Reporter, pages: dict[Path, PageParser], site: Path) -> None:
    problems: list[str] = []
    for path, doc in pages.items():
        label = display(path, site)
        if not doc.doctype:
            problems.append(f"{label}:1: missing <!doctype html>")
        if not doc.lang:
            problems.append(f"{label}: <html> is missing a non-empty lang attribute")
        if doc.main_count != 1:
            problems.append(f"{label}: expected exactly one <main>, found {doc.main_count}")
        for issue in doc.duplicate_ids:
            problems.append(f"{label}: {issue}")
        for alt, hidden, line in doc.images:
            if not alt.strip() and hidden.strip().lower() != "true":
                problems.append(
                    f"{label}:{line}: <img> needs a non-empty alt attribute "
                    "or aria-hidden=\"true\" when decorative"
                )
        for href, line in (
            (attrs.get("href", ""), line)
            for tag, _, line, attrs in doc.captured if tag == "a"
        ):
            if not href.strip():
                problems.append(f"{label}:{line}: <a> needs a non-empty href")
        for text, line, attrs in (
            (text, line, attrs)
            for tag, text, line, attrs in doc.captured if tag == "button"
        ):
            if not text and not attrs.get("aria-label", "").strip():
                problems.append(f"{label}:{line}: <button> needs text or an aria-label")
        for element in doc.elements:
            for token in element.attrs.get("aria-controls", "").split():
                if token not in doc.ids:
                    problems.append(
                        f"{label}:{element.line}: aria-controls points to missing id '{token}'"
                    )
        headings = [
            (int(tag[1]), text, line)
            for tag, text, line, _ in doc.captured
            if tag in ("h1", "h2", "h3", "h4", "h5", "h6")
        ]
        h1_count = sum(1 for level, _, _ in headings if level == 1)
        if h1_count != 1:
            problems.append(f"{label}: expected exactly one <h1>, found {h1_count}")
        previous_level = 0
        for level, text, line in headings:
            if not text:
                problems.append(f"{label}:{line}: empty heading text")
            if previous_level and level > previous_level + 1:
                problems.append(
                    f"{label}:{line}: heading <h{level}> skips level after <h{previous_level}>"
                )
            previous_level = level
    reporter.check(
        "HTML structure", problems,
        f"{len(pages)} page(s): doctype, lang, one <main>, unique ids, alt text, "
        "links, buttons, aria-controls and headings (subset, not full W3C validation)",
    )


def check_links(reporter: Reporter, pages: dict[Path, PageParser], site: Path, baseurl: str) -> None:
    problems: list[str] = []
    checked = 0
    for path, doc in pages.items():
        label = display(path, site)
        for name, value, line in doc.references:
            raw = value.strip()
            parts = urlsplit(raw)
            if not raw or parts.scheme.lower() in IGNORED_SCHEMES:
                continue
            if raw.startswith("//"):
                continue
            if raw.startswith("#"):
                target_id = unquote(raw[1:])
                if target_id and target_id not in doc.ids:
                    problems.append(
                        f"{label}:{line}: {name}=\"{value}\" has no matching id in this page"
                    )
                continue
            try:
                target = resolve_reference(raw, path, site, baseurl)
            except ValueError as exc:
                problems.append(f"{label}:{line}: {exc}")
                continue
            if target is None:
                continue
            checked += 1
            if not target.exists():
                problems.append(
                    f"{label}:{line}: {name}=\"{value}\" is broken; "
                    f"expected built file {display(target, site)}"
                )
                continue
            if parts.fragment:
                target_doc = pages.get(target)
                if target_doc is not None:
                    fragment = unquote(parts.fragment)
                    if fragment and fragment not in target_doc.ids:
                        problems.append(
                            f"{label}:{line}: {name}=\"{value}\" has no matching id "
                            f"'{fragment}' in {display(target, site)}"
                        )
    reporter.check("internal links and assets", problems, f"{checked} reference(s) resolve")


def check_accessibility(
    reporter: Reporter,
    pages: dict[Path, PageParser],
    site: Path,
    css_text: str,
) -> None:
    problems: list[str] = []
    index = pages.get(site / "index.html")
    if index is None:
        problems.append("index.html was not parsed; cannot check layout accessibility markers")
    else:
        elements = index.elements
        if not any(e.tag == "a" and e.attrs.get("href", "").strip() == "#main" for e in elements):
            problems.append("index.html: add a skip link with href=\"#main\"")
        if "main" not in index.ids:
            problems.append("index.html: #main is missing (the skip link target)")
        if not any(
            e.tag == "nav" and e.attrs.get("aria-label", "").strip() for e in elements
        ):
            problems.append("index.html: <nav> needs a non-empty aria-label")
        toggles = [e for e in elements if e.attrs.get("id") == "nav-toggle"]
        if not toggles:
            problems.append("index.html: #nav-toggle button is missing")
        else:
            attrs = toggles[0].attrs
            if not attrs.get("aria-expanded", "").strip():
                problems.append("index.html: #nav-toggle needs aria-expanded")
            if attrs.get("aria-controls", "").strip() != "primary-nav":
                problems.append("index.html: #nav-toggle needs aria-controls=\"primary-nav\"")
        if "primary-nav" not in index.ids:
            problems.append("index.html: #primary-nav is missing (the nav-toggle target)")
    search = pages.get(site / "search/index.html")
    if search is None:
        problems.append("search/index.html was not parsed; cannot check search page markers")
    else:
        if not any(e.attrs.get("role", "") == "search" for e in search.elements):
            problems.append("search/index.html: add an element with role=\"search\"")
        if "search-input" not in search.ids:
            problems.append("search/index.html: #search-input is missing")
    css_without_comments = re.sub(r"/\*.*?\*/", "", css_text, flags=re.S)
    if ":focus-visible" not in css_without_comments:
        problems.append("style.css: add a :focus-visible rule for keyboard focus")
    if "prefers-reduced-motion" not in css_without_comments:
        problems.append("style.css: add a prefers-reduced-motion rule")
    reporter.check(
        "accessibility markers", problems,
        "skip link, labelled nav, nav toggle, search markers and CSS focus/motion hooks present",
    )


def css_alpha_is_opaque(parts: list[str]) -> bool:
    """A trailing alpha channel is only usable for contrast when it is fully opaque."""
    if len(parts) < 4:
        return True
    alpha = parts[3]
    try:
        if alpha.endswith("%"):
            return float(alpha[:-1]) == 100
        return float(alpha) == 1
    except ValueError:
        return False


def parse_css_color(raw: str) -> tuple[int, int, int] | None:
    value = re.sub(r"!important\s*$", "", raw.strip().lower()).strip()
    if value == "transparent":
        return None
    if value.startswith("#"):
        digits = value[1:]
        if re.fullmatch(r"[0-9a-f]{3,4}", digits):
            if len(digits) == 4 and digits[3] != "f":
                return None
            digits = "".join(char * 2 for char in digits[:3])
        if re.fullmatch(r"[0-9a-f]{6}", digits):
            return tuple(int(digits[i:i + 2], 16) for i in (0, 2, 4))
        if re.fullmatch(r"[0-9a-f]{8}", digits):
            if digits[6:8] != "ff":
                return None
            return tuple(int(digits[i:i + 2], 16) for i in (0, 2, 4))
        return None
    rgb = re.fullmatch(r"rgba?\((.*)\)", value)
    if rgb:
        parts = [part for part in re.split(r"[,/\s]+", rgb.group(1).strip()) if part]
        if not css_alpha_is_opaque(parts):
            return None
        numbers = re.findall(r"[-+]?\d*\.?\d+%?", rgb.group(1))[:3]
        channels: list[int] = []
        for number in numbers:
            channel = float(number[:-1]) * 2.55 if number.endswith("%") else float(number)
            channels.append(max(0, min(255, int(round(channel)))))
        return tuple(channels) if len(channels) == 3 else None
    hsl = re.fullmatch(r"hsla?\((.*)\)", value)
    if hsl:
        parts = [part for part in re.split(r"[,/\s]+", hsl.group(1).strip()) if part]
        if not css_alpha_is_opaque(parts):
            return None
        numbers = [part for part in re.split(r"[,\s/]+", hsl.group(1).strip()) if part]
        if len(numbers) >= 3:
            hue = float(numbers[0].rstrip("deg")) % 360
            saturation = float(numbers[1].rstrip("%")) / 100
            lightness = float(numbers[2].rstrip("%")) / 100
            chroma = (1 - abs(2 * lightness - 1)) * saturation
            second = chroma * (1 - abs((hue / 60) % 2 - 1))
            shift = lightness - chroma / 2
            sectors = [
                (chroma, second, 0.0), (second, chroma, 0.0), (0.0, chroma, second),
                (0.0, second, chroma), (second, 0.0, chroma), (chroma, 0.0, second),
            ]
            base = sectors[int(hue // 60) % 6]
            return tuple(max(0, min(255, int(round((part + shift) * 255)))) for part in base)
    return NAMED_COLORS.get(value)


CSS_VAR_DECL = re.compile(r"(--[A-Za-z][\w-]*)\s*:\s*([^;}]+)")
CSS_VAR_REF = re.compile(r"^var\(\s*(--[\w-]+)\s*(?:,\s*(.+))?\)$")


def css_variables(css: str) -> dict[str, list[str]]:
    variables: dict[str, list[str]] = {}
    for match in CSS_VAR_DECL.finditer(css):
        variables.setdefault(match.group(1).lower(), []).append(match.group(2).strip())
    return variables


def variable_color(name: str, variables: dict[str, list[str]], seen: set[str] | None = None) -> tuple[int, int, int] | None:
    seen = set() if seen is None else set(seen)
    if name in seen:
        return None
    seen.add(name)
    for raw in variables.get(name, []):
        reference = CSS_VAR_REF.match(raw)
        if reference:
            nested = variable_color(reference.group(1), variables, seen)
            if nested is not None:
                return nested
            fallback = parse_css_color(reference.group(2) or "")
            if fallback is not None:
                return fallback
            continue
        color = parse_css_color(raw)
        if color is not None:
            return color
    return None


def first_variable_color(
    names: tuple[str, ...], variables: dict[str, list[str]]
) -> tuple[str | None, tuple[int, int, int] | None]:
    for name in names:
        color = variable_color(name, variables)
        if color is not None:
            return name, color
    return None, None


def relative_luminance(color: tuple[int, int, int]) -> float:
    channels = []
    for channel in color:
        value = channel / 255
        channels.append(value / 12.92 if value <= 0.04045 else ((value + 0.055) / 1.055) ** 2.4)
    return 0.2126 * channels[0] + 0.7152 * channels[1] + 0.0722 * channels[2]


def contrast_ratio(first: tuple[int, int, int], second: tuple[int, int, int]) -> float:
    high, low = sorted((relative_luminance(first), relative_luminance(second)), reverse=True)
    return (high + 0.05) / (low + 0.05)


def css_palette_groups(css_text: str) -> list[tuple[str, dict[str, list[str]]]]:
    """Collect palette variables per :root rule block."""
    without_comments = re.sub(r"/\*.*?\*/", "", css_text, flags=re.S)
    all_variables = css_variables(without_comments)
    groups: list[tuple[str, dict[str, list[str]]]] = []
    for match in CSS_RULE_BLOCK.finditer(without_comments):
        selector = " ".join(match.group(1).split())
        if ":root" not in selector:
            continue
        local = css_variables(match.group(2))
        if not any(name in local for name in BG_VARS):
            continue
        variables = {name: list(values) for name, values in all_variables.items()}
        for name, values in local.items():
            variables[name] = list(values)
        groups.append((selector, variables))
    return groups


def check_contrast(reporter: Reporter, css_text: str) -> None:
    groups = css_palette_groups(css_text)
    if not groups:
        reporter.check(
            "colour contrast",
            ["no palette CSS variables found; define --bg, --soft, --ink, --muted "
             "and --orange in a :root rule block"],
            "",
        )
        return
    problems: list[str] = []
    ratios: list[str] = []
    skipped: list[str] = []
    for label, variables in groups:
        resolved: dict[str, tuple[int, int, int] | None] = {}
        for role, candidates in PALETTE_VARS.items():
            _, color = first_variable_color(candidates, variables)
            resolved[role] = color
        for foreground, background in CONTRAST_PAIRS:
            first = resolved[foreground]
            second = resolved[background]
            if first is None or second is None:
                missing = foreground if first is None else background
                skipped.append(f"{label}: {foreground}/{background} ({missing} undefined)")
                continue
            ratio = contrast_ratio(first, second)
            ratios.append(f"{label} {foreground}/{background} {ratio:.2f}:1")
            if ratio < 4.5:
                problems.append(
                    f"{label}: {foreground}/{background} has {ratio:.2f}:1 contrast; "
                    "WCAG AA needs at least 4.5:1"
                )
    detail = ", ".join(ratios) if ratios else "no contrast pairs could be computed"
    if skipped:
        detail += "; skipped: " + ", ".join(skipped)
    reporter.check("colour contrast", problems, detail + " (minimum 4.5:1)")


def check_css(
    reporter: Reporter, css_text: str, site: Path, baseurl: str
) -> None:
    problems: list[str] = []
    without_comments = re.sub(r"/\*.*?\*/", "", css_text, flags=re.S)
    without_strings = re.sub(
        r"\"(?:\\.|[^\"\\])*\"|'(?:\\.|[^'\\])*'", "", without_comments
    )
    depth = 0
    for offset, char in enumerate(without_strings):
        if char == "{":
            depth += 1
        elif char == "}":
            depth -= 1
            if depth < 0:
                problems.append(f"style.css:{line_of(without_strings, offset)}: unmatched closing brace")
                depth = 0
    if depth:
        problems.append(f"style.css: {depth} unclosed brace(s)")
    for match in re.finditer(r"http://", without_strings, re.I):
        problems.append(
            f"style.css:{line_of(without_strings, match.start())}: insecure http:// reference; "
            "use https:// or a local asset"
        )
    css_page = site / "assets/css/style.css"
    for match in re.finditer(r"url\(\s*(['\"]?)(.*?)\1\s*\)", without_comments, re.I | re.S):
        raw = match.group(2).strip()
        if raw.lower().startswith("http://"):
            problems.append(
                f"style.css:{line_of(without_comments, match.start())}: insecure url({raw}); "
                "use https:// or a local asset"
            )
            continue
        if not raw or raw.startswith(("#", "//", "data:")) or urlsplit(raw).scheme:
            continue
        try:
            target = resolve_reference(raw, css_page, site, baseurl)
        except ValueError as exc:
            problems.append(f"style.css:{line_of(without_comments, match.start())}: {exc}")
            continue
        if target is not None and not target.exists():
            problems.append(
                f"style.css:{line_of(without_comments, match.start())}: url({raw}) is broken; "
                f"expected built file {display(target, site)}"
            )
    if not re.search(r"\.nav-links\s+a\.btn-primary", without_comments):
        problems.append(
            "style.css: define .nav-links a.btn-primary explicitly so nav link rules "
            "cannot override primary CTA button text contrast"
        )
    reporter.check(
        "CSS sanity", problems,
        "balanced braces, resolvable local url() references and no insecure http:// references",
    )


def expected_docs_urls(source: Path, baseurl: str) -> dict[Path, str]:
    docs = source / "docs"
    urls: dict[Path, str] = {}
    for path in sorted(docs.rglob("*.md")):
        if path.name.startswith("_"):
            continue
        fields = read_front_matter(path) or {}
        if fields.get("search-exclude", "").strip().lower() == "true":
            continue
        permalink = fields.get("permalink", "").strip()
        relative = path.relative_to(docs).with_suffix("").as_posix()
        if permalink:
            url = "/" + permalink.lstrip("/")
        elif relative == "index":
            url = "/docs/"
        else:
            url = "/docs/" + relative + "/"
            if url.endswith("/index/"):
                url = url[:-len("index/")]
        if not (url == baseurl or url.startswith(baseurl + "/")):
            url = baseurl + url
        urls[path] = url
    return urls


def check_search_index(reporter: Reporter, site: Path, source: Path, baseurl: str) -> None:
    path = site / "search-index.json"
    problems: list[str] = []
    try:
        data = json.loads(read_text(path))
    except (OSError, json.JSONDecodeError) as exc:
        reporter.check("search index", [f"{path.as_posix()}: invalid JSON ({exc})"], "")
        return
    if not isinstance(data, list) or not data:
        reporter.check(
            "search index",
            [f"{path.as_posix()}: expected a non-empty JSON array of entries"],
            "",
        )
        return
    for number, entry in enumerate(data):
        if not isinstance(entry, dict):
            problems.append(f"entry {number}: expected an object")
            continue
        for field in ("title", "url", "body"):
            value = entry.get(field)
            if not isinstance(value, str) or not value.strip():
                problems.append(f"entry {number}: missing or empty '{field}'")
        url = entry.get("url")
        if isinstance(url, str) and url.strip():
            prefix = baseurl + "/"
            if url.strip() != prefix and not url.strip().startswith(prefix):
                problems.append(
                    f"entry {number}: url '{url}' must start with '{prefix}'; "
                    "search.js assigns entry.url directly to link.href"
                )
            try:
                target = resolve_reference(url, site / "index.html", site, baseurl)
            except ValueError as exc:
                problems.append(f"entry {number}: {exc}")
                continue
            if target is not None and not target.exists():
                problems.append(
                    f"entry {number}: url '{url}' does not resolve to a built file; "
                    f"expected {display(target, site)}"
                )
    expected = expected_docs_urls(source, baseurl)
    if len(data) < len(expected):
        problems.append(
            f"search index has {len(data)} entries but there are {len(expected)} docs pages; "
            "index every docs page"
        )
    indexed = {
        normalize_site_url(entry["url"], baseurl)
        for entry in data if isinstance(entry, dict) and isinstance(entry.get("url"), str)
    }
    for source_path, url in expected.items():
        if normalize_site_url(url, baseurl) not in indexed:
            problems.append(
                f"{source_path.relative_to(source).as_posix()}: URL {url} is missing from the search index"
            )
    reporter.check(
        "search index", problems,
        f"{len(data)} entry/entries, every docs page indexed and every url resolvable",
    )


def check_js(reporter: Reporter, source: Path, skip_node: bool) -> None:
    scripts = sorted((source / "assets/js").glob("*.js"))
    if skip_node:
        reporter.note("JavaScript syntax check skipped (--skip-node)")
        return
    if not scripts:
        reporter.note("JavaScript syntax check skipped: no .js files under assets/js")
        return
    node = shutil.which("node")
    if node is None:
        reporter.note("JavaScript syntax check skipped: node is not on PATH")
        return
    problems: list[str] = []
    for script in scripts:
        result = subprocess.run(
            [node, "--check", str(script)], capture_output=True, text=True
        )
        if result.returncode:
            output = (result.stderr or result.stdout).strip().splitlines()
            detail = output[0] if output else "unknown syntax error"
            problems.append(f"{script.as_posix()}: node --check failed: {detail}")
    reporter.check(
        "JavaScript syntax", problems,
        f"node --check passed for {len(scripts)} file(s)",
    )


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Validate the built Jekyll site (structural subset, not full W3C validation).",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog="Build first with: jekyll build --source docs --destination _site",
    )
    parser.add_argument("--source", default="docs", type=Path, help="Jekyll source directory")
    parser.add_argument("--site", default="_site", type=Path, help="built site directory")
    parser.add_argument("--baseurl", default="/open-suite", help="site base URL path")
    parser.add_argument(
        "--skip-node", action="store_true", help="do not run node --check on site JavaScript"
    )
    args = parser.parse_args(argv)

    source = args.source.resolve()
    site = args.site.resolve()
    baseurl = "/" + args.baseurl.strip("/") if args.baseurl.strip("/") else ""
    reporter = Reporter()
    print(f"Checking site: source={args.source} site={args.site} baseurl={baseurl}")
    print("NOTE: HTML checks are a structural/accessibility subset, not full W3C validation.")

    directory_problems = []
    if not source.is_dir():
        directory_problems.append(f"source directory {source} does not exist")
    if not site.is_dir():
        directory_problems.append(f"built site directory {site} does not exist; build the site first")
    if directory_problems:
        reporter.check("input directories", directory_problems, "source and site directories exist")
        reporter.summary()
        return 1

    markdown = source_markdown(source)
    check_front_matter(reporter, markdown)
    check_build_output(reporter, site, source)

    pages = parse_pages(site)
    if not pages:
        reporter.check("built HTML", ["no .html files found under the built site"], "")
    check_structure(reporter, pages, site)
    check_links(reporter, pages, site, baseurl)

    css_source = source / "assets/css/style.css"
    css_built = site / "assets/css/style.css"
    if css_source.is_file():
        css_text = read_text(css_source)
    elif css_built.is_file():
        css_text = read_text(css_built)
    else:
        css_text = ""
        reporter.check(
            "stylesheet", [f"{css_source.as_posix()} is missing"], "stylesheet present"
        )
    check_accessibility(reporter, pages, site, css_text)
    check_contrast(reporter, css_text)
    check_css(reporter, css_text, site, baseurl)
    check_search_index(reporter, site, source, baseurl)
    check_js(reporter, source, args.skip_node)

    reporter.summary()
    return 1 if reporter.failed else 0


if __name__ == "__main__":
    sys.exit(main())
