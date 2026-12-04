package opensuite.intruder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the payload processing rules do to a payload, as plain functions of
 * text. A payload is treated as bytes in ISO-8859-1, one character a byte, as
 * the rest of Intruder does.
 */
final class PayloadRules {

    private PayloadRules() {}

    static final String[] CASES = {"To lower case", "To upper case", "To Propername", "To ProperName"};

    static final String[] ENCODINGS = {
            "URL-encode key characters", "URL-encode all characters", "URL-encode all characters (Unicode)",
            "HTML-encode key characters", "HTML-encode all characters", "HTML-encode all characters (numeric entities)",
            "HTML-encode all characters (hex entities)", "Base64-encode", "Encode as ASCII hex",
            "Convert to JavaScript constructed string", "Convert to Microsoft SQL Server constructed string",
            "Convert to Oracle constructed string", "Convert to MySQL constructed string"};

    static final String[] DECODINGS = {"URL-decode", "HTML-decode", "Base64-decode", "Decode as ASCII hex"};

    static final String[] RAW = {"Append preprocessed payload", "Prepend preprocessed payload"};

    /** Every digest this Java offers, in name order. */
    static String[] hashes() {
        TreeSet<String> names = new TreeSet<>(java.security.Security.getAlgorithms("MessageDigest"));
        return names.toArray(new String[0]);
    }

    /** {@code length} characters starting at {@code from}, counted from the start; what lies outside the payload is left out. */
    static String substring(String s, int from, int length) {
        int start = Math.max(0, Math.min(from, s.length()));
        int end = Math.max(start, Math.min((long) start + Math.max(0, length), s.length()) > Integer.MAX_VALUE ? s.length()
                : (int) Math.min((long) start + Math.max(0, length), s.length()));
        return s.substring(start, end);
    }

    /** As {@link #substring}, but the end is {@code from} characters back from the payload's end, and the length runs back from there. */
    static String reverseSubstring(String s, int from, int length) {
        int end = Math.max(0, s.length() - Math.max(0, from));
        int start = (int) Math.max(0, (long) end - Math.max(0, length));
        return s.substring(start, end);
    }

    static String modifyCase(String s, String option) {
        int i = java.util.Arrays.asList(CASES).indexOf(option);
        return PayloadProcessor.applyCase(s, i + 1);
    }

    static String matchReplace(String s, String regex, String with) {
        if (regex.isEmpty()) return s;
        try { return Pattern.compile(regex).matcher(s).replaceAll(Matcher.quoteReplacement(with)); }
        catch (Exception e) { return s; }
    }

    private static final String URL_KEY = " \"#$%&+,/:;<=>?@[\\]^`{|}";

    static String encode(String s, String how) {
        StringBuilder out = new StringBuilder(s.length() * 4);
        switch (how) {
            case "URL-encode key characters" -> {
                for (char c : s.toCharArray()) {
                    if (c < 0x20 || c > 0x7E || URL_KEY.indexOf(c) >= 0) out.append(String.format("%%%02x", c & 0xFF));
                    else out.append(c);
                }
            }
            case "URL-encode all characters" -> { for (char c : s.toCharArray()) out.append(String.format("%%%02x", c & 0xFF)); }
            case "URL-encode all characters (Unicode)" -> { for (char c : s.toCharArray()) out.append(String.format("%%u%04x", (int) c)); }
            case "HTML-encode key characters" -> { for (char c : s.toCharArray()) { String n = named(c); out.append(n != null ? n : String.valueOf(c)); } }
            case "HTML-encode all characters" -> { for (char c : s.toCharArray()) { String n = named(c); out.append(n != null ? n : "&#x" + Integer.toHexString(c) + ";"); } }
            case "HTML-encode all characters (numeric entities)" -> { for (char c : s.toCharArray()) out.append("&#").append((int) c).append(';'); }
            case "HTML-encode all characters (hex entities)" -> { for (char c : s.toCharArray()) out.append("&#x").append(Integer.toHexString(c)).append(';'); }
            case "Base64-encode" -> out.append(Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.ISO_8859_1)));
            case "Encode as ASCII hex" -> { for (char c : s.toCharArray()) out.append(String.format("%02x", c & 0xFF)); }
            case "Convert to JavaScript constructed string" -> out.append("String.fromCharCode(").append(codes(s, ",")).append(')');
            case "Convert to Microsoft SQL Server constructed string" -> out.append(each(s, "CHAR(", ")", "+"));
            case "Convert to Oracle constructed string" -> out.append(each(s, "CHR(", ")", "||"));
            case "Convert to MySQL constructed string" -> out.append("CHAR(").append(codes(s, ",")).append(')');
            default -> out.append(s);
        }
        return out.toString();
    }

    private static String named(char c) {
        return switch (c) {
            case '<' -> "&lt;";
            case '>' -> "&gt;";
            case '&' -> "&amp;";
            case '"' -> "&quot;";
            case '\'' -> "&apos;";
            default -> null;
        };
    }

    private static String codes(String s, String between) {
        List<String> out = new ArrayList<>();
        for (char c : s.toCharArray()) out.add(String.valueOf((int) c));
        return String.join(between, out);
    }

    private static String each(String s, String before, String after, String between) {
        List<String> out = new ArrayList<>();
        for (char c : s.toCharArray()) out.add(before + (int) c + after);
        return String.join(between, out);
    }

    /** The decoded payload; one that is not in the encoding named comes back as it was. */
    static String decode(String s, String how) {
        try {
            switch (how) {
                case "URL-decode": return java.net.URLDecoder.decode(s, StandardCharsets.ISO_8859_1);
                case "Base64-decode": return new String(Base64.getDecoder().decode(s.strip()), StandardCharsets.ISO_8859_1);
                case "Decode as ASCII hex": {
                    String h = s.replaceAll("\\s", "");
                    if (h.length() % 2 != 0 || !h.matches("[0-9a-fA-F]*")) return s;
                    StringBuilder out = new StringBuilder(h.length() / 2);
                    for (int i = 0; i < h.length(); i += 2) out.append((char) Integer.parseInt(h.substring(i, i + 2), 16));
                    return out.toString();
                }
                case "HTML-decode": {
                    Matcher m = Pattern.compile("&(#[xX][0-9a-fA-F]+|#[0-9]+|lt|gt|amp|quot|apos|nbsp);").matcher(s);
                    StringBuilder out = new StringBuilder();
                    while (m.find()) {
                        String e = m.group(1), to = switch (e) {
                            case "lt" -> "<"; case "gt" -> ">"; case "amp" -> "&"; case "quot" -> "\""; case "apos" -> "'"; case "nbsp" -> " ";
                            default -> String.valueOf((char) (e.charAt(1) == 'x' || e.charAt(1) == 'X'
                                    ? Integer.parseInt(e.substring(2), 16) : Integer.parseInt(e.substring(1))));
                        };
                        m.appendReplacement(out, Matcher.quoteReplacement(to));
                    }
                    m.appendTail(out);
                    return out.toString();
                }
                default: return s;
            }
        } catch (Exception e) { return s; }
    }

    static String hash(String s, String algorithm) {
        try {
            byte[] d = MessageDigest.getInstance(algorithm).digest(s.getBytes(StandardCharsets.ISO_8859_1));
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { return s; }
    }

    /** Each match of the placeholder gives way to a value of its own from {@code payloads}; nothing changes when there is none to give. */
    static String replaceEach(String s, String regex, java.util.function.Supplier<String> payloads) {
        if (regex.isEmpty()) return s;
        try {
            Matcher m = Pattern.compile(regex).matcher(s);
            StringBuilder out = new StringBuilder();
            while (m.find()) {
                String v = payloads.get();
                if (v == null) return s;
                m.appendReplacement(out, Matcher.quoteReplacement(v));
            }
            m.appendTail(out);
            return out.toString();
        } catch (Exception e) { return s; }
    }
}
