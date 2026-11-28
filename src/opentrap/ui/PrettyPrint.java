package opentrap.ui;

import java.util.Locale;
import java.util.Set;

/**
 * Pretty-printing for the Pretty view of a read-only message: JSON and markup
 * bodies are re-indented for reading, the way the reference shows them. Only
 * the text on screen changes; the message bytes are untouched, and an editable
 * message is never reformatted, because its Pretty view is what gets sent.
 *
 * <p>Pure text functions, so they are unit tested. Each one returns its input
 * unchanged when the body is not what it expects, so a malformed body is shown
 * as it arrived instead of being mangled.
 */
public final class PrettyPrint {
    private PrettyPrint() {}

    /** Bodies above this size are shown as they arrived: formatting them is slow and nobody reads them whole. */
    static final int MAX_CHARS = 400_000;

    private static final String INDENT = "  ";

    /** Reformat a whole message: the head is kept, the body is pretty-printed by content type. */
    public static String message(String text, String contentType) {
        if (text == null || text.length() > MAX_CHARS) return text;
        int sep = text.indexOf("\r\n\r\n");
        int len = 4;
        if (sep < 0) { sep = text.indexOf("\n\n"); len = 2; }
        if (sep < 0) return text;
        String head = text.substring(0, sep + len);
        String body = text.substring(sep + len);
        if (body.isBlank()) return text;
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        String trimmed = body.trim();
        String out;
        if (ct.contains("json") || trimmed.startsWith("{") || trimmed.startsWith("[")) out = json(body);
        else if (ct.contains("html") || ct.contains("xml") || trimmed.startsWith("<")) out = markup(body);
        else return text;
        return head + out;
    }

    /**
     * Re-indent JSON: one member per line, two spaces a level, no space after
     * the colon. Returns the input unchanged if the brackets do not balance.
     */
    public static String json(String body) {
        if (body == null) return null;
        String s = body.trim();
        if (s.isEmpty() || (s.charAt(0) != '{' && s.charAt(0) != '[')) return body;
        StringBuilder out = new StringBuilder(s.length() + s.length() / 4);
        int depth = 0;
        boolean inString = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inString) {
                out.append(c);
                if (c == '\\' && i + 1 < s.length()) out.append(s.charAt(++i));
                else if (c == '"') inString = false;
                continue;
            }
            switch (c) {
                case '"' -> { inString = true; out.append(c); }
                case '{', '[' -> {
                    out.append(c);
                    int next = skipSpace(s, i + 1);
                    if (next < s.length() && (s.charAt(next) == '}' || s.charAt(next) == ']')) {
                        // An empty object or array still opens and closes on its own lines, as the reference shows it.
                        newline(out, depth);
                        out.append(s.charAt(next));
                        i = next;
                    } else {
                        depth++;
                        newline(out, depth);
                    }
                }
                case '}', ']' -> {
                    depth--;
                    if (depth < 0) return body;
                    newline(out, depth);
                    out.append(c);
                }
                case ',' -> { out.append(c); newline(out, depth); }
                case ':' -> out.append(c);
                default -> { if (!Character.isWhitespace(c)) out.append(c); }
            }
        }
        if (depth != 0 || inString) return body;
        return out.toString();
    }

    private static int skipSpace(String s, int i) {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        return i;
    }

    private static void newline(StringBuilder out, int depth) {
        out.append('\n');
        for (int i = 0; i < depth; i++) out.append(INDENT);
    }

    private static final Set<String> VOID = Set.of("area", "base", "br", "col", "embed", "hr", "img", "input",
            "link", "meta", "param", "source", "track", "wbr");
    private static final Set<String> RAW_TEXT = Set.of("script", "style");

    /**
     * Re-indent HTML or XML: each tag on its own line, two spaces a level, text
     * between tags on a line of its own. Script and style content is kept as
     * written. The document's first line keeps its declaration and root tag
     * together, as the reference does.
     */
    public static String markup(String body) {
        if (body == null) return null;
        String s = body.trim();
        if (s.isEmpty() || s.charAt(0) != '<') return body;
        StringBuilder out = new StringBuilder(s.length() + s.length() / 3);
        int depth = 0;
        int i = 0;
        boolean first = true;
        boolean afterDeclaration = false;
        while (i < s.length()) {
            if (s.charAt(i) == '<') {
                int end;
                boolean comment = s.startsWith("<!--", i);
                if (comment) {
                    end = s.indexOf("-->", i);
                    end = end < 0 ? s.length() : end + 3;
                } else {
                    end = tagEnd(s, i);
                }
                String tag = s.substring(i, end);
                String name = tagName(tag);
                boolean closing = tag.startsWith("</");
                boolean declaration = tag.startsWith("<!") || tag.startsWith("<?");
                boolean selfClosing = tag.endsWith("/>") || declaration || comment || VOID.contains(name);
                if (closing) depth = Math.max(0, depth - 1);
                if (first) first = false;
                else if (afterDeclaration) { /* the root tag stays on the declaration's line */ }
                else newline(out, depth);
                out.append(tag);
                afterDeclaration = declaration && !comment && out.indexOf("\n") < 0;
                i = end;
                if (!closing && !selfClosing) {
                    depth++;
                    if (RAW_TEXT.contains(name)) {
                        // Keep script and style content as written, indented as one block.
                        int close = indexOfIgnoreCase(s, "</" + name, i);
                        if (close < 0) close = s.length();
                        String raw = s.substring(i, close).strip();
                        if (!raw.isEmpty()) {
                            for (String line : raw.split("\r?\n")) {
                                newline(out, depth);
                                out.append(line.strip());
                            }
                        }
                        i = close;
                    }
                }
            } else {
                int next = s.indexOf('<', i);
                if (next < 0) next = s.length();
                String text = s.substring(i, next).strip();
                if (!text.isEmpty()) {
                    afterDeclaration = false;
                    newline(out, depth);
                    out.append(text.replaceAll("\\s*\r?\n\\s*", " "));
                }
                i = next;
            }
        }
        return out.toString();
    }

    /** One past the closing {@code >} of the tag starting at {@code from}, honouring quoted attribute values. */
    private static int tagEnd(String s, int from) {
        char quote = 0;
        for (int i = from + 1; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quote != 0) { if (c == quote) quote = 0; }
            else if (c == '"' || c == '\'') quote = c;
            else if (c == '>') return i + 1;
        }
        return s.length();
    }

    private static String tagName(String tag) {
        int i = tag.startsWith("</") ? 2 : 1;
        int j = i;
        while (j < tag.length() && (Character.isLetterOrDigit(tag.charAt(j)) || tag.charAt(j) == '-' || tag.charAt(j) == ':')) j++;
        return tag.substring(i, j).toLowerCase(Locale.ROOT);
    }

    private static int indexOfIgnoreCase(String s, String needle, int from) {
        return s.toLowerCase(Locale.ROOT).indexOf(needle.toLowerCase(Locale.ROOT), from);
    }
}
