package opensuite.dashboard;

import opensuite.ui.Glyphs;
import opensuite.ui.Theme;
import opensuite.ui.Ui;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Live crawl view: an empty state while nothing is crawling, and while a
 * crawl runs a live tree of the paths it has discovered, drawn as a radial
 * graph from the host at the centre. Fed with URLs as they are seen.
 */
public final class CrawlGraph extends JPanel {

    private final CardLayout cards = new CardLayout();
    private final Graph graph = new Graph();
    private final JLabel caption = Ui.label("");
    private final PageView page = new PageView();
    private final JLabel pageTitle = Ui.bold(" ");
    private final StateChip chip = new StateChip();
    private final JTextField address = new JTextField();
    private final JLabel aside = Ui.label(" ");
    private final JPanel head = new JPanel();
    private boolean pageShown;
    private Object liveKey;          // the task whose browser is being shown live
    private long liveAt;             // when its last picture came
    private long textAt;             // when the words above the picture last changed
    private Object lastToken;        // the kept page on show, when not live
    private String fallback = "empty";

    public CrawlGraph() {
        setLayout(cards);
        setOpaque(false);
        JPanel empty = new JPanel(new GridBagLayout());
        empty.setOpaque(false);
        JPanel col = new JPanel();
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
        col.setOpaque(false);
        JLabel icon = new JLabel(Glyphs.search(56, Theme.BORDER));
        JLabel h = Ui.heading("Not currently crawling");
        JLabel t = Ui.label("Display shows when live crawl is active.");
        t.setForeground(Theme.MUTED);
        for (JComponent c : new JComponent[]{icon, h, t}) { c.setAlignmentX(Component.CENTER_ALIGNMENT); col.add(c); col.add(Box.createVerticalStrut(8)); }
        empty.add(col, new GridBagConstraints());
        add(empty, "empty");

        JPanel live = new JPanel(new BorderLayout());
        live.setOpaque(false);
        caption.setForeground(Theme.MUTED);
        caption.setBorder(Ui.pad(6, 8, 4, 8));
        live.add(caption, BorderLayout.NORTH);
        live.add(graph, BorderLayout.CENTER);
        add(live, "live");

        // The page view: two lines that never change height or place, then the picture.
        // The first line is the page's title, the second its state, its address and a short note.
        JPanel shown = new JPanel(new BorderLayout());
        shown.setOpaque(false);
        pageTitle.setMinimumSize(new Dimension(0, pageTitle.getPreferredSize().height));
        address.setEditable(false);
        address.setFont(Ui.PLAIN);
        address.setForeground(Theme.TEXT);
        address.setBackground(Theme.CONTENT);
        address.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Theme.BORDER), Ui.pad(3, 8, 3, 8)));
        aside.setForeground(Theme.MUTED);
        aside.setHorizontalAlignment(SwingConstants.RIGHT);
        FontMetrics fm = aside.getFontMetrics(aside.getFont());
        aside.setPreferredSize(new Dimension(Math.max(fm.stringWidth("Last seen 00:00:00"), fm.stringWidth("00 browsers open")) + 4,
                aside.getPreferredSize().height));
        // The title on the left with the state and its note on the right, then the address
        // the full width, then the picture: all three share the same left and right edges.
        JPanel state = new JPanel(new BorderLayout(10, 0));
        state.setOpaque(false);
        state.add(aside, BorderLayout.CENTER);
        state.add(chip, BorderLayout.EAST);
        JPanel top = new JPanel(new BorderLayout(12, 0));
        top.setOpaque(false);
        top.add(pageTitle, BorderLayout.CENTER);
        top.add(state, BorderLayout.EAST);
        head.setLayout(new BorderLayout(0, 6));
        head.setOpaque(false);
        head.setBorder(Ui.pad(10, PageView.PAD, 8, PageView.PAD));
        head.add(top, BorderLayout.NORTH);
        head.add(address, BorderLayout.CENTER);
        shown.add(head, BorderLayout.NORTH);
        // A page taller than the tab runs on below and is scrolled to.
        JScrollPane scroller = new JScrollPane(page, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroller.setBorder(BorderFactory.createEmptyBorder());
        scroller.setOpaque(false);
        scroller.getViewport().setOpaque(false);
        scroller.getVerticalScrollBar().setUnitIncrement(Ui.em(28));
        page.onWidth = w -> {
            // The header is kept exactly as wide as the picture under it.
            int right = Math.max(PageView.PAD, shown.getWidth() - PageView.PAD - w);
            java.awt.Insets now = head.getInsets();
            if (now.right != right) { head.setBorder(Ui.pad(10, PageView.PAD, 8, right)); head.revalidate(); }
        };
        shown.add(scroller, BorderLayout.CENTER);
        add(shown, "page");
        cards.show(this, "empty");
    }

    /**
     * How long a page stays on show before the view moves to the next one. A
     * crawl opens pages faster than they can be read, so the view shows fewer
     * of them, each for long enough; the picture and the words above it always
     * belong to the same page. While the browser stays on one page, the
     * picture keeps up with it.
     */
    static final long HOLD_MS = 1500;
    private String shownUrl;

    /**
     * Show the page a scan's browser has open now, as that browser drew it.
     * {@code fitted} is the picture already brought to the size on show, when
     * the caller did that off the window's thread; it may be null.
     */
    public void setPage(Object key, java.awt.image.BufferedImage image, java.awt.image.BufferedImage fitted, int cssWidth,
                        String url, String title, int pages) {
        long now = System.currentTimeMillis();
        boolean fresh = !pageShown || liveKey != key || lastToken != null;
        liveKey = key;
        liveAt = now;
        if (!fresh && !held(shownUrl, url, textAt, now)) return;   // the page on show has not had its time yet
        lastToken = null;
        if (fresh || !java.util.Objects.equals(url, shownUrl)) { shownUrl = url; textAt = now; }
        page.set(image, fitted, cssWidth);
        words(title, url, StateChip.LIVE, "Live", pages == 1 ? "1 browser open" : pages + " browsers open");
        if (!pageShown) { pageShown = true; cards.show(this, "page"); }
    }

    /** Whether a picture of {@code next} may be shown now: it is the page on show, or that page has had its time. */
    static boolean held(String shown, String next, long shownAt, long now) {
        return java.util.Objects.equals(shown, next) || now - shownAt >= HOLD_MS;
    }

    /** The browser being shown has gone: whatever is shown next is no longer live. */
    public void liveEnded() { liveAt = 0; }

    /**
     * Show the last page a scan's browser had open, for a scan that is not
     * crawling now: paused, finished, or busy with something that needs no
     * browser. {@code token} names that page, so showing it again costs
     * nothing. With no page kept, the map of locations is shown.
     */
    public void showLast(Object key, Object token, java.util.function.Supplier<java.awt.image.BufferedImage> image, int cssWidth,
                         String url, String title, String state, long seenAt) {
        // A live picture came a moment ago: this is only the dashboard refreshing, not the crawl ending.
        if (key == liveKey && System.currentTimeMillis() - liveAt < 1500) return;
        liveKey = null;
        if (token == null) {
            lastToken = null;
            if (pageShown) { pageShown = false; page.set(null, null, 0); }
            cards.show(this, fallback);
            return;
        }
        if (token != lastToken) {
            java.awt.image.BufferedImage img = image.get();
            if (img == null) { showLast(key, null, null, 0, null, null, state, 0); return; }
            lastToken = token;
            page.set(img, null, cssWidth);
        }
        words(title, url, "Paused".equals(state) ? StateChip.PAUSED : StateChip.IDLE, state,
                "Last seen " + java.time.LocalTime.ofInstant(java.time.Instant.ofEpochMilli(seenAt), java.time.ZoneId.systemDefault())
                        .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")));
        if (!pageShown) { pageShown = true; cards.show(this, "page"); }
    }

    private void words(String title, String url, int kind, String state, String note) {
        String t = title == null || title.isBlank() ? "(page without a title)" : title.strip();
        if (!t.equals(pageTitle.getText())) pageTitle.setText(t);
        String u = url == null ? "" : url;
        if (!u.equals(address.getText())) { address.setText(u); address.setCaretPosition(0); }
        chip.set(kind, state);
        if (!note.equals(aside.getText())) aside.setText(note);
    }

    /** The picture at the size it would be shown at now. Safe to call from any thread. */
    public java.awt.image.BufferedImage prepare(java.awt.image.BufferedImage image, int cssWidth) {
        int w = page.roomW;
        if (image == null || w <= 0) return null;
        Dimension d = PageImage.fitSize(image.getWidth(), image.getHeight(), cssWidth, w, page.uiScale);
        return d.width <= 0 ? null : PageImage.scaled(image, d.width, d.height);
    }

    /** The state of the view in a word, with a dot in its colour. Always the same width, so nothing beside it moves. */
    private static final class StateChip extends JComponent {
        static final int LIVE = 0, PAUSED = 1, IDLE = 2;
        private static final String[] WORDS = {"Live", "Paused", "Finished", "Not crawling"};
        private int kind = IDLE;
        private String word = "";
        void set(int k, String w) { if (k != kind || !w.equals(word)) { kind = k; word = w; revalidate(); repaint(); } }
        @Override public Dimension getPreferredSize() {
            FontMetrics fm = getFontMetrics(Ui.PLAIN);
            return new Dimension(fm.stringWidth(word) + Ui.em(34), fm.getHeight() + Ui.em(8));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(Ui.PLAIN);
            FontMetrics fm = g2.getFontMetrics();
            int w = getWidth() - 1, h = getHeight() - 1;
            g2.setColor(Theme.SURFACE);
            g2.fillRoundRect(0, 0, w, h, h, h);
            double d = Ui.em(8);
            g2.setColor(kind == LIVE ? Theme.OK : kind == PAUSED ? new Color(0xD9, 0x8E, 0x04) : Theme.MUTED);
            g2.fill(new Ellipse2D.Double(Ui.em(10), (getHeight() - d) / 2.0, d, d));
            g2.setColor(Theme.TEXT);
            g2.drawString(word, Ui.em(10) + (int) Math.round(d) + Ui.em(6), (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }

    /**
     * The picture of a page: the full width of the view, its left edge under
     * the header's, keeping its shape. It is drawn dot for dot on the screen,
     * so nothing softens it on the way.
     */
    private static final class PageView extends JComponent implements Scrollable {
        static final int PAD = 12;
        private java.awt.image.BufferedImage image, fitted;
        private int cssWidth;
        private int toldWidth = -1;
        volatile int roomW;                 // the width there is for the picture, in screen dots
        volatile double uiScale = 1;
        java.util.function.IntConsumer onWidth = w -> { };

        void set(java.awt.image.BufferedImage img, java.awt.image.BufferedImage ready, int css) {
            image = img; fitted = ready; cssWidth = css;
            revalidate();
            repaint();
        }

        /** The size the picture is shown at, in screen dots, for the width the view has now. */
        private Dimension shownSize() {
            java.awt.GraphicsConfiguration gc = getGraphicsConfiguration();
            double sx = gc == null ? 1 : Math.max(1, gc.getDefaultTransform().getScaleX());
            uiScale = sx;
            Container view = getParent();
            Container pane = view == null ? null : view.getParent();
            int across = pane != null ? pane.getWidth() : getWidth();
            // Room is always left for the scroll bar, shown or not, so the picture does not change size when it comes and goes.
            int bar = pane instanceof JScrollPane sp ? sp.getVerticalScrollBar().getPreferredSize().width : 0;
            roomW = (int) Math.floor((across - PAD - Math.max(PAD, bar)) * sx);
            if (image == null || roomW <= 0) return new Dimension(0, 0);
            return PageImage.fitSize(image.getWidth(), image.getHeight(), cssWidth, roomW, sx);
        }

        @Override public Dimension getPreferredSize() {
            Dimension d = shownSize();
            int w = (int) Math.ceil(d.width / uiScale);
            if (image != null && w != toldWidth) { toldWidth = w; SwingUtilities.invokeLater(() -> onWidth.accept(w)); }
            return new Dimension(w + 2 * PAD, (int) Math.ceil(d.height / uiScale) + 2 * PAD);
        }

        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) { return Ui.em(28); }
        @Override public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) { return Math.max(Ui.em(28), r.height - Ui.em(28)); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Dimension d = shownSize();
            if (image == null || d.width <= 0) { g2.dispose(); return; }
            if (fitted == null || fitted.getWidth() != d.width || fitted.getHeight() != d.height)
                fitted = PageImage.scaled(image, d.width, d.height);
            // Screen dots from here on: the picture is already the size it is shown at.
            java.awt.geom.AffineTransform at = g2.getTransform();
            double sx = at.getScaleX() <= 0 ? 1 : at.getScaleX();
            int x = (int) Math.round(at.getTranslateX() + PAD * sx);
            int y = (int) Math.round(at.getTranslateY() + 2 * sx);
            java.awt.Shape clip = g2.getClip();
            g2.setTransform(new java.awt.geom.AffineTransform());
            if (clip != null) g2.setClip(at.createTransformedShape(clip));
            g2.drawImage(fitted, x, y, null);
            g2.setColor(Theme.BORDER);
            g2.drawRect(x, y, d.width - 1, d.height - 1);
            g2.dispose();
        }
    }

    /** Replace the graph's contents with these URLs (any order). */
    public void setUrls(List<String> urls, boolean crawling) {
        graph.set(urls);
        caption.setText(urls.size() + " location(s) discovered" + (crawling ? ", crawling..." : ""));
        fallback = urls.isEmpty() && !crawling ? "empty" : "live";
        if (!pageShown) cards.show(this, fallback);
    }

    public void clear() {
        graph.set(List.of());
        fallback = "empty";
        if (!pageShown) cards.show(this, "empty");
    }

    /** A radial tree of path segments. */
    private static final class Graph extends JComponent {
        private final Node root = new Node("");
        private int count;

        private static final class Node {
            final String name;
            final Map<String, Node> kids = new LinkedHashMap<>();
            Node(String n) { name = n; }
            int leaves() { if (kids.isEmpty()) return 1; int s = 0; for (Node k : kids.values()) s += k.leaves(); return s; }
        }

        void set(List<String> urls) {
            root.kids.clear();
            count = 0;
            for (String u : urls) {
                try {
                    java.net.URI uri = java.net.URI.create(u);
                    String host = uri.getHost() == null ? u : uri.getHost();
                    Node h = root.kids.computeIfAbsent(host, Node::new);
                    String path = uri.getRawPath() == null ? "" : uri.getRawPath();
                    Node cur = h;
                    for (String seg : path.split("/")) {
                        if (seg.isEmpty()) continue;
                        cur = cur.kids.computeIfAbsent(seg, Node::new);
                    }
                    count++;
                } catch (Exception ignore) { }
            }
            repaint();
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(Theme.BG);
            g2.fillRect(0, 0, getWidth(), getHeight());
            if (root.kids.isEmpty()) { g2.dispose(); return; }
            double cx = getWidth() / 2.0, cy = getHeight() / 2.0;
            int depth = depth(root, 0);
            double ring = Math.max(40, Math.min(cx, cy) / Math.max(1, depth + 0.5));
            g2.setFont(Ui.PLAIN.deriveFont(10f));
            layout(g2, root, cx, cy, 0, 0, Math.PI * 2, ring, cx, cy);
            g2.dispose();
        }

        private int depth(Node n, int d) {
            int m = d;
            for (Node k : n.kids.values()) m = Math.max(m, depth(k, d + 1));
            return m;
        }

        private void layout(Graphics2D g, Node n, double x, double y, int level, double a0, double a1, double ring, double cx, double cy) {
            int total = Math.max(1, n.leaves());
            double a = a0;
            for (Node k : n.kids.values()) {
                double span = (a1 - a0) * k.leaves() / total;
                double mid = a + span / 2;
                double kx = cx + Math.cos(mid) * ring * (level + 1);
                double ky = cy + Math.sin(mid) * ring * (level + 1);
                g.setColor(Theme.BORDER);
                g.draw(new Line2D.Double(x, y, kx, ky));
                layout(g, k, kx, ky, level + 1, a, a + span, ring, cx, cy);
                a += span;
            }
            // Draw this node on top of its edges.
            double r = level == 0 ? 7 : 4.5;
            g.setColor(level == 0 ? Ui.ACCENT : n.kids.isEmpty() ? Theme.MUTED : Theme.CONTROL);
            g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
            if (level <= 2 && !n.name.isEmpty()) {
                g.setColor(Theme.TEXT);
                String label = n.name.length() > 18 ? n.name.substring(0, 16) + ".." : n.name;
                g.drawString(label, (float) (x + r + 2), (float) (y + 4));
            }
        }
    }
}
