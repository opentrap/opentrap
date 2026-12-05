#!/usr/bin/env python3
"""Build the static documentation search index for the Jekyll website.

The index is a plain JSON file that Jekyll copies through unchanged, so the
search page needs no server, plugin or external service. Run this script after
editing a documentation page and use --check in CI to catch a stale index.

Usage:
    python3 tools/build-search-index.py [--source docs] [--output docs/search-index.json]
    python3 tools/build-search-index.py --check
"""

import argparse
import html
import json
import re
import sys
from pathlib import Path


def strip_yaml_comment(value):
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


def read_front_matter(path):
    text = path.read_text(encoding="utf-8")
    lines = text.splitlines(keepends=True)
    if not lines or lines[0].lstrip("\ufeff").strip() != "---":
        return {}, text
    end = next(
        (index for index, line in enumerate(lines[1:], 1) if line.strip() in ("---", "...")),
        None,
    )
    if end is None:
        return {}, text
    fields = {}
    for line in lines[1:end]:
        if line[:1].isspace() or ":" not in line:
            continue
        key, value = line.split(":", 1)
        value = value.strip()
        quoted = len(value) >= 2 and value[0] == value[-1] and value[0] in ("'", '"')
        if not quoted:
            value = strip_yaml_comment(value)
        if len(value) >= 2 and value[0] == value[-1] and value[0] in ("'", '"'):
            value = value[1:-1].strip()
        fields[key.strip().lower()] = value
    return fields, "".join(lines[end + 1:])


def plain_text(markdown):
    text = re.sub(r"<!--.*?-->", " ", markdown, flags=re.S)
    text = re.sub(r"{%.*?%}", " ", text, flags=re.S)
    text = re.sub(r"{{.*?}}", " ", text, flags=re.S)
    text = re.sub(r"<[^>]+>", " ", text)
    text = re.sub(r"```.*?```", " ", text, flags=re.S)
    text = re.sub(r"!\[[^\]]*\]\([^)]*\)", " ", text)
    text = re.sub(r"\[([^\]]+)\]\([^)]*\)", r"\1", text)
    text = re.sub(r"[`*]+", " ", text)
    text = re.sub(r"(?m)^\s*#{1,6}\s*", "", text)
    text = re.sub(r"(?m)^\s*>\s*", "", text)
    text = text.replace("|", " ")
    text = html.unescape(text)
    return re.sub(r"\s+", " ", text).strip()


def page_url(source, path, baseurl, fields=None):
    permalink = (fields or {}).get("permalink", "").strip()
    if permalink:
        url = "/" + permalink.lstrip("/")
        if "." not in url.rsplit("/", 1)[-1]:
            url = url.rstrip("/") + "/"
        return baseurl + url
    relative = path.relative_to(source).as_posix()
    if relative == "index.md":
        return baseurl + "/"
    stem = relative[:-3]
    if stem.endswith("/index"):
        stem = stem[:-6]
    return baseurl + "/" + stem.strip("/") + "/"


def build(source, baseurl, max_body=8000):
    entries = []
    for path in sorted(source.rglob("*.md")):
        if any(part.startswith(("_", ".")) for part in path.relative_to(source).parts):
            continue
        fields, body_markdown = read_front_matter(path)
        if fields.get("search-exclude", "").lower() == "true":
            continue
        title = fields.get("title", "").strip()
        if not title:
            continue
        summary = plain_text(fields.get("description", "") or fields.get("lead", ""))
        body = plain_text(body_markdown)[:max_body]
        if not body:
            body = (summary or title)[:max_body]
        entries.append({
            "title": title,
            "url": page_url(source, path, baseurl, fields),
            "summary": summary,
            "body": body,
        })
    entries.sort(key=lambda item: item["url"])
    return entries


def render(entries):
    front_matter = "---\nlayout: null\npermalink: /search-index.json\n---\n"
    return front_matter + json.dumps(entries, indent=2, ensure_ascii=False) + "\n"


def baseurl_from(source):
    config = source / "_config.yml"
    for line in config.read_text(encoding="utf-8").splitlines():
        match = re.match(r"^baseurl:\s*(.+?)\s*$", line)
        if match:
            value = strip_yaml_comment(match.group(1))
            return value.strip('"').strip("'")
    return ""


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", default="docs", type=Path)
    parser.add_argument("--output", default=None, type=Path)
    parser.add_argument("--check", action="store_true", help="fail if the index is stale")
    args = parser.parse_args()

    source = args.source
    output = args.output or source / "search-index.json"
    data = render(build(source, baseurl_from(source)))

    if args.check:
        if not output.exists() or output.read_text(encoding="utf-8") != data:
            print("FAIL: search index is stale. Run tools/build-search-index.py.", file=sys.stderr)
            return 1
        print("PASS: search index is current")
        return 0

    output.write_text(data, encoding="utf-8")
    print("Wrote {} entries to {}".format(len(json.loads(data.split("---\n", 2)[2])), output))
    return 0


if __name__ == "__main__":
    sys.exit(main())
