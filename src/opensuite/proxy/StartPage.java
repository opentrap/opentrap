package opensuite.proxy;

/**
 * The page the proxy serves at {@code http://opensuite/}: what the built-in
 * browser opens on, and where any other browser fetches the CA certificate.
 * One self-contained page: no script, image or font is fetched from anywhere,
 * so opening it puts nothing in the proxy history.
 */
final class StartPage {
    private StartPage() {}

    /** The two-tone cloud of the application icon, drawn for a dark ground. */
    private static final String LOGO =
            "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 400 400' role='img' aria-label='Open Suite'>"
            + "<defs><g id='c' transform='translate(0 2.5)'><circle cx='92' cy='248' r='62'/><circle cx='142' cy='190' r='58'/>"
            + "<circle cx='211' cy='180' r='95'/><circle cx='300' cy='241' r='69'/><rect x='92' y='200' width='208' height='110'/></g>"
            + "<clipPath id='l'><rect x='0' y='0' width='140' height='400'/></clipPath>"
            + "<clipPath id='r'><rect x='152' y='0' width='248' height='400'/></clipPath></defs>"
            + "<use href='#c' fill='#E4E4E7' clip-path='url(#l)'/><use href='#c' fill='#EC673A' clip-path='url(#r)'/></svg>";

    static String html(int port, String caPem) {
        StringBuilder b = new StringBuilder(8192);
        b.append("<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\"><title>Open Suite</title>")
         .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><style>")
         .append("*{box-sizing:border-box}html,body{margin:0}")
         .append("body{font:15px/1.5 system-ui,-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#1c2733;background:#F3F5F8}")
         .append(".hero{background:#17171B;color:#fff;padding:72px 24px 80px;")
         .append("background-image:radial-gradient(60% 90% at 78% 0%,rgba(236,103,58,.22),transparent 70%),radial-gradient(50% 80% at 8% 100%,rgba(236,103,58,.10),transparent 70%)}")
         .append(".in{max-width:1040px;margin:0 auto}")
         .append(".brand{display:flex;align-items:center;gap:22px}.brand svg{width:104px;height:104px;flex:none}")
         .append("h1{font-size:64px;line-height:1.05;margin:0;font-weight:800;letter-spacing:-1.5px}h1 span{color:#EC673A}")
         .append(".lead{font-size:22px;line-height:1.45;color:#D6D6DB;max-width:720px;margin:28px 0 0}")
         .append(".status{display:inline-flex;align-items:center;gap:9px;margin-top:26px;font:13px ui-monospace,SFMono-Regular,Menlo,Consolas,monospace;color:#B9B9C0}")
         .append(".dot{width:9px;height:9px;border-radius:50%;background:#3FB950;box-shadow:0 0 0 4px rgba(63,185,80,.18)}")
         .append("form{display:flex;gap:10px;margin-top:34px;max-width:720px}")
         .append("input[type=text]{flex:1;min-width:0;font:inherit;font-size:16px;padding:14px 16px;border-radius:6px;border:1px solid #3A3A42;background:#222228;color:#fff;outline:none}")
         .append("input[type=text]:focus{border-color:#EC673A}input::placeholder{color:#8B8B94}")
         .append("button,.btn{font:inherit;font-weight:600;font-size:16px;padding:14px 24px;border:0;border-radius:6px;background:#DB612F;color:#fff;cursor:pointer;text-decoration:none;display:inline-block}")
         .append("button:hover,.btn:hover{background:#EC673A}")
         .append(".cards{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:34px;padding:52px 0 30px}")
         .append(".cards h2{font-size:19px;margin:0 0 8px}.cards p{margin:0;color:#4A5563}")
         .append("code{font:13px ui-monospace,SFMono-Regular,Menlo,Consolas,monospace;background:#E6EAF0;padding:1px 5px;border-radius:3px}")
         .append(".cert{padding:6px 0 60px}.pad{padding:0 24px}.cert .box{background:#fff;border:1px solid #DDE3EA;border-radius:8px;padding:22px 24px}")
         .append(".cert h2{font-size:17px;margin:0 0 6px}.cert p{margin:0 0 14px;color:#4A5563}")
         .append(".cert .btn{font-size:14px;padding:10px 18px}")
         .append("details{margin-top:16px}summary{cursor:pointer;color:#4A5563;font-size:13px}")
         .append("pre{white-space:pre-wrap;word-break:break-all;font:11px ui-monospace,Menlo,Consolas,monospace;color:#667;margin:10px 0 0}")
         .append("@media(max-width:640px){h1{font-size:40px}.brand svg{width:64px;height:64px}.lead{font-size:18px}form{flex-direction:column}}")
         .append("</style></head><body>");
        b.append("<div class=\"hero\"><div class=\"in\">")
         .append("<div class=\"brand\">").append(LOGO).append("<h1>Open <span>Suite.</span></h1></div>")
         .append("<p class=\"lead\">This browser is ready for testing. Everything it loads passes through the Open Suite proxy, ")
         .append("and HTTPS works without installing a certificate.</p>")
         .append("<div class=\"status\"><span class=\"dot\"></span>Proxy listening on 127.0.0.1:").append(port).append("</div>")
         // A plain form: the address typed is opened by the script below, with http:// put before a bare host.
         .append("<form id=\"go\" autocomplete=\"off\"><input type=\"text\" id=\"u\" placeholder=\"Enter the address of the application to test\" autofocus>")
         .append("<button type=\"submit\">Open</button></form>")
         .append("</div></div>");
        b.append("<div class=\"pad\"><div class=\"in\"><div class=\"cards\">")
         .append("<div><h2>Browse</h2><p>Use the application as a user would. Each request and response is recorded under <code>Proxy</code> &gt; <code>HTTP history</code> and builds the site map under <code>Target</code>.</p></div>")
         .append("<div><h2>Intercept</h2><p>Switch on <code>Intercept</code> in the Proxy tool to hold a request before it is sent, change it, and forward or drop it.</p></div>")
         .append("<div><h2>Repeat and attack</h2><p>Right-click any request to send it to <code>Repeater</code> or <code>Intruder</code> and work on it by hand.</p></div>")
         .append("<div><h2>Scan</h2><p>Log in here first, then start a scan from the <code>Dashboard</code>. The scan can use this browser's session to stay logged in.</p></div>")
         .append("</div>");
        b.append("<div class=\"cert\"><div class=\"box\"><h2>Using another browser?</h2>")
         .append("<p>Set its HTTP and HTTPS proxy to <code>127.0.0.1</code> port <code>").append(port).append("</code>, ")
         .append("then install this certificate authority and trust it for identifying websites. This browser does not need it.</p>")
         .append("<a class=\"btn\" href=\"/cert/download\">Download CA certificate</a>")
         .append("<details><summary>Show the certificate</summary><pre>").append(esc(caPem)).append("</pre></details>")
         .append("</div></div></div></div>");
        b.append("<script>document.getElementById('go').addEventListener('submit',function(e){e.preventDefault();")
         .append("var v=document.getElementById('u').value.trim();if(!v)return;")
         .append("if(!/^[a-z][a-z0-9+.-]*:\\/\\//i.test(v))v='http://'+v;location.href=v;});</script>");
        b.append("</body></html>");
        return b.toString();
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
