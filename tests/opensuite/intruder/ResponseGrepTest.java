package opensuite.intruder;

import opensuite.core.Bytes;
import opensuite.core.HttpMessage;
import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import java.util.List;

/**
 * Tests the Intruder response analysis: grep-match, grep-extract and
 * grep-payloads, and the result columns they produce.
 */
public final class ResponseGrepTest {

    private static final HttpMessage RESP = new HttpMessage(Bytes.bytes(
            "HTTP/1.1 200 OK\r\nServer: Demo\r\nSet-Cookie: sid=abc123; Path=/\r\n\r\n"
            + "<html><input name=\"csrf\" value=\"TOK99\"> Welcome admin, SQL Error near admin\nnext</html>"));

    private static ResponseGrep.Extract delim(String start, String end, boolean cs, boolean noHeaders, int max) {
        return new ResponseGrep.Extract("", start, end, "", cs, noHeaders, max);
    }

    public void run() {
        Harness.suite("intruder response grep");

        Harness.test("simple grep-match is case insensitive by default and literal", () -> {
            ResponseGrep g = new ResponseGrep(ResponseGrep.Match.simple(List.of("sql error", "missing", "a.c")), null, null);
            Object[] v = g.evaluate(RESP, null);
            Expect.equal(v[0], true, "matches ignoring case");
            Expect.equal(v[1], false, "absent expression");
            Expect.equal(v[2], false, "a dot is literal in a simple match");
        });

        Harness.test("grep-match honours case, regex and header exclusion", () -> {
            ResponseGrep cs = new ResponseGrep(new ResponseGrep.Match(List.of("sql error"), false, true, false), null, null);
            Expect.equal(cs.evaluate(RESP, null)[0], false, "case sensitive miss");
            ResponseGrep re = new ResponseGrep(new ResponseGrep.Match(List.of("sid=[a-z]+\\d+", "("), true, false, false), null, null);
            Expect.equal(re.evaluate(RESP, null)[0], true, "regex match");
            Expect.equal(re.evaluate(RESP, null)[1], false, "a bad regex never matches");
            ResponseGrep body = new ResponseGrep(new ResponseGrep.Match(List.of("Server: Demo"), false, false, true), null, null);
            Expect.equal(body.evaluate(RESP, null)[0], false, "headers excluded");
        });

        Harness.test("grep-extract takes the text between two delimiters", () -> {
            ResponseGrep g = new ResponseGrep(null, List.of(
                    delim("value=\"", "\"", false, false, 100),
                    delim("WELCOME ", "", false, false, 5),
                    delim("WELCOME ", "", true, false, 100),
                    delim("Set-Cookie: ", ";", false, true, 100)), null);
            Object[] v = g.evaluate(RESP, null);
            Expect.equal(v[0], "TOK99", "between start and end");
            Expect.equal(v[1], "admin", "to end of line, capped at the maximum length");
            Expect.equal(v[2], "", "case sensitive start not found");
            Expect.equal(v[3], "", "header value not visible when headers are excluded");
        });

        Harness.test("grep-extract by regex takes the first group", () -> {
            ResponseGrep g = new ResponseGrep(null, List.of(
                    new ResponseGrep.Extract("session", "", "", "sid=(\\w+)", false, false, 0),
                    new ResponseGrep.Extract("", "", "", "TOK\\d+", false, false, 0)), null);
            Object[] v = g.evaluate(RESP, null);
            Expect.equal(v[0], "abc123", "first capture group");
            Expect.equal(v[1], "TOK99", "whole match when the pattern has no group");
            Expect.equal(g.columnNames(), List.of("session", "TOK\\d+"), "captions fall back to the expression");
        });

        Harness.test("grep-payloads counts reflections of the submitted payloads", () -> {
            ResponseGrep g = new ResponseGrep(null, null, new ResponseGrep.Payloads(true, false, false, false));
            Expect.equal(g.evaluate(RESP, new String[]{"ADMIN", null})[0], 2, "counted ignoring case");
            Expect.equal(g.evaluate(RESP, new String[]{"admin", "admin"})[0], 2, "a repeated payload is counted once");
            ResponseGrep cs = new ResponseGrep(null, null, new ResponseGrep.Payloads(true, true, false, false));
            Expect.equal(cs.evaluate(RESP, new String[]{"ADMIN"})[0], 0, "case sensitive");
            // The payload a&b went out as a%26b; the response echoes it once in each form and once more plain.
            HttpMessage r = new HttpMessage(Bytes.bytes("HTTP/1.1 200 OK\r\n\r\nq=a%26b and a&b, a&b"));
            ResponseGrep pre = new ResponseGrep(null, null, new ResponseGrep.Payloads(true, false, false, true));
            pre.setOriginals(java.util.Map.of("a%26b", "a&b"));
            Expect.equal(pre.evaluate(r, new String[]{"a%26b"})[0], 2, "pre-encoded: the payload as it was before encoding");
            ResponseGrep sent = new ResponseGrep(null, null, new ResponseGrep.Payloads(true, false, false, false));
            sent.setOriginals(java.util.Map.of("a%26b", "a&b"));
            Expect.equal(sent.evaluate(r, new String[]{"a%26b"})[0], 1, "otherwise: the payload exactly as sent");
            Expect.equal(pre.evaluate(r, new String[]{"plain"})[0], 0, "a payload that was not encoded is looked for as it is");
        });

        Harness.test("columns line up with the values and survive a missing response", () -> {
            ResponseGrep g = new ResponseGrep(ResponseGrep.Match.simple(List.of("x")),
                    List.of(delim("a", "b", false, false, 10)),
                    new ResponseGrep.Payloads(true, false, false, false));
            Expect.equal(g.columnNames(), List.of("x", "a", ResponseGrep.PAYLOAD_COLUMN), "column order");
            Class<?>[] c = g.columnClasses();
            Expect.isTrue(c[0] == Boolean.class && c[1] == String.class && c[2] == Integer.class, "column types");
            Object[] v = g.evaluate(null, new String[]{"p"});
            Expect.equal(v[0], false, "no response, no match");
            Expect.equal(v[1], "", "no response, nothing extracted");
            Expect.equal(v[2], 0, "no response, no reflections");
            Expect.equal(ResponseGrep.none().columnCount(), 0, "no analysis, no columns");
        });
    }
}
