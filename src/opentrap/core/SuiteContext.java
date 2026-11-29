package opentrap.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Shared services every tool reaches for: history, scope, alerts, settings,
 * and the routes that move a message from one tool to another.
 */
public class SuiteContext {

    public interface MessageSink {
        /** Receive a message sent from another tool. */
        void receive(HttpService service, HttpMessage request, HttpMessage response, String caption);

        /**
         * True when the tool stores one blob per send rather than a
         * request/response pair, so the sender must pick exactly one of the two
         * and leave the other null. The comparer is the only such tool: it
         * compares two items the user chose, so handing it both halves of one
         * exchange loads two items from a single click and makes a pair the user
         * never asked for.
         */
        default boolean singleItem() { return false; }
    }

    public interface AlertListener { void alertRaised(Alert a); }

    public interface ScopeListener { void scopeChanged(); }

    public interface SiteMapListener {
        void siteMapChanged(LogEntry e);
        /** The whole history was replaced (a project was restored): rebuild once from {@code all}. */
        default void siteMapReloaded(List<LogEntry> all) {}
    }

    public interface IssueListener {
        void issueAdded(Issue i);
        /** An existing finding gained another affected location (de-dup hit). */
        default void issueUpdated(Issue i) {}
        /** All issues were replaced at once (a project was restored): refresh once. */
        default void issuesReloaded() {}
    }

    public interface TaskListener { void taskChanged(ScanTask t); }

    private final MessageStore store = new MessageStore();

    // Bumped on every change worth saving, so the autosave can skip a write
    // when nothing has happened since the last one.
    private final java.util.concurrent.atomic.AtomicLong changes = new java.util.concurrent.atomic.AtomicLong();
    { store.addListener(new MessageStore.Listener() {
        @Override public void entryAdded(LogEntry e)   { changes.incrementAndGet(); }
        @Override public void entryUpdated(LogEntry e) { changes.incrementAndGet(); }
    }); }

    /** A counter that moves whenever the session changes in a way a project file records. */
    public long changeStamp() { return changes.get(); }
    public void touch() { changes.incrementAndGet(); }
    private final WebSocketStore wsStore = new WebSocketStore();
    private final Scope scope = new Scope();
    private final Settings settings = new Settings();
    // The out-of-band collaborator session, shared by the scanner's blind checks
    // and the collaborator tab so one registration and one poll loop serve both.
    private final opentrap.oast.Collaborator collaborator = new opentrap.oast.Collaborator(settings);
    // Session handling: the cookie jar, macros and rules, shared by every tool
    // that sends through the HttpClient session hook.
    private final opentrap.session.SessionManager sessions = new opentrap.session.SessionManager(this);
    // Upstream proxy chaining: installed as the HttpClient's proxy provider so
    // every tool's outbound traffic can be routed through an HTTP or SOCKS proxy.
    private final UpstreamProxyManager upstreamProxies = new UpstreamProxyManager(settings);
    { HttpClient.setProxyProvider(upstreamProxies); }

    // Settings > Project > Scope, "Drop all out-of-scope requests": no tool sends
    // a request outside the scope chosen there, the suite's or a custom one.
    public static final String DROP_OUT_OF_SCOPE = "scope.dropOutOfScope", DROP_MODE = "scope.outOfScope.mode",
            DROP_CUSTOM = "scope.outOfScope.custom";
    private final Scope dropScope = new Scope();
    private volatile String dropScopeSaved = "";

    /** The custom scope of "Drop all out-of-scope requests". */
    public Scope dropScope() { return dropScope; }

    /** Why a request to this place is dropped, or null when it may be sent. */
    public String dropReason(HttpService svc, HttpMessage request) {
        if (!settings.getBool(DROP_OUT_OF_SCOPE, false)) return null;
        Scope sc = "custom".equals(settings.get(DROP_MODE, "suite")) ? dropScope : scope;
        String path = "/";
        try { if (request != null && request.path() != null) path = request.path(); } catch (RuntimeException ignored) { }
        boolean in;
        try { in = sc.isInScope(svc, path); } catch (RuntimeException e) { in = true; }
        return in ? null : "dropped: out of scope (Settings > Project > Scope)";
    }

    /** Keep the custom drop scope in the settings, so it travels with the project. */
    public void saveDropScope() {
        try {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            try (java.io.ObjectOutputStream out = new java.io.ObjectOutputStream(bytes)) { out.writeObject(dropScope); }
            String text = dropScope.include().isEmpty() && dropScope.exclude().isEmpty() ? "" : java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
            if (text.equals(dropScopeSaved)) return;
            dropScopeSaved = text;
            if (text.isEmpty()) settings.remove(DROP_CUSTOM); else settings.set(DROP_CUSTOM, text);
        } catch (java.io.IOException e) {
            Debug.error("could not save the custom drop scope", e);
        }
    }

    private void loadDropScope() {
        String text = settings.get(DROP_CUSTOM, "");
        if (text.equals(dropScopeSaved)) return;
        dropScopeSaved = text;
        dropScope.include().clear();
        dropScope.exclude().clear();
        if (text.isEmpty()) return;
        // Only the scope classes are read back, whatever the setting holds.
        try (java.io.ObjectInputStream in = new java.io.ObjectInputStream(new java.io.ByteArrayInputStream(java.util.Base64.getDecoder().decode(text)))) {
            in.setObjectInputFilter(info -> {
                Class<?> c = info.serialClass();
                if (c == null) return java.io.ObjectInputFilter.Status.UNDECIDED;
                while (c.isArray()) c = c.getComponentType();
                return c == Scope.class || c == Scope.Rule.class || c.isPrimitive() || c == String.class || c == Object.class
                        || java.util.List.class.isAssignableFrom(c) || c == Boolean.class || c == Integer.class || c == Number.class
                        ? java.io.ObjectInputFilter.Status.ALLOWED : java.io.ObjectInputFilter.Status.REJECTED;
            });
            Scope saved = (Scope) in.readObject();
            dropScope.include().addAll(saved.include());
            dropScope.exclude().addAll(saved.exclude());
        } catch (Exception e) {
            Debug.error("could not read the custom drop scope", e);
        }
    }

    {
        loadDropScope();
        settings.addListener(key -> { if (key == null || DROP_CUSTOM.equals(key)) loadDropScope(); });
        HttpClient.setGate(this::dropReason);
    }
    // The Organizer's shelf of saved items, persisted with the project.
    private final opentrap.organizer.OrganizerStore organizer = new opentrap.organizer.OrganizerStore();
    private final List<Alert> alerts = new ArrayList<>();
    private final List<Issue> issues = new ArrayList<>();
    private final java.util.concurrent.ConcurrentHashMap<String, Issue> issueByKey =
            new java.util.concurrent.ConcurrentHashMap<>();
    private final List<ScanTask> tasks = new ArrayList<>();

    private final Map<String, MessageSink> sinks = new LinkedHashMap<>();
    private final List<AlertListener> alertListeners = new CopyOnWriteArrayList<>();
    private final List<ScopeListener> scopeListeners = new CopyOnWriteArrayList<>();
    private final List<SiteMapListener> siteMapListeners = new CopyOnWriteArrayList<>();
    private final List<IssueListener> issueListeners = new CopyOnWriteArrayList<>();
    private final List<TaskListener> taskListeners = new CopyOnWriteArrayList<>();
    private final List<ToolModule> tools = new ArrayList<>();

    // Live passive scanning: the proxy consults this to route in-scope traffic
    // through the scan engine. Null = no live scanning.
    private volatile java.util.function.Function<HttpService, UpstreamProxy> liveScanRouter;

    private java.awt.Frame frame;
    // The project file this session is bound to, chosen at startup. Null for a
    // temporary in-memory project; used as the default target for "save state".
    private volatile java.io.File projectFile;
    private volatile int proxyPort = -1;
    private volatile String caSpki = "";
    private volatile String browserBinary = "";

    public MessageStore store()   { return store; }
    public WebSocketStore wsStore() { return wsStore; }
    public Scope scope()          { return scope; }
    public Settings settings()    { return settings; }

    private final TrafficLog trafficLog = new TrafficLog(settings);
    { store.addListener(trafficLog); }
    private final RestApi restApi = new RestApi(this);
    /** The service of Settings > Suite > REST API. */
    public RestApi restApi() { return restApi; }

    /** The log files of Settings > Project > Logging. */
    public TrafficLog trafficLog() { return trafficLog; }
    public opentrap.oast.Collaborator collaborator() { return collaborator; }
    public opentrap.session.SessionManager sessions() { return sessions; }
    public UpstreamProxyManager upstreamProxies() { return upstreamProxies; }
    public opentrap.organizer.OrganizerStore organizer() { return organizer; }
    public List<ToolModule> tools(){ return tools; }

    public java.awt.Frame frame() { return frame; }
    public void setFrame(java.awt.Frame f) { this.frame = f; }

    public java.io.File projectFile() { return projectFile; }
    public void setProjectFile(java.io.File f) { this.projectFile = f; }

    // True while a project is being opened, so a listener can tell a scope
    // that arrived from the file apart from one the user just added.
    private volatile boolean restoring;
    public boolean restoring() { return restoring; }
    public void setRestoring(boolean b) { this.restoring = b; }

    /** Proxy routing info, set by the proxy tool, used by the browser crawler. */
    public java.util.function.Function<HttpService, UpstreamProxy> liveScanRouter() { return liveScanRouter; }
    public void setLiveScanRouter(java.util.function.Function<HttpService, UpstreamProxy> r) { this.liveScanRouter = r; }

    public int proxyPort()            { return proxyPort; }
    public void setProxyPort(int p)   { this.proxyPort = p; }
    public String caSpki()            { return caSpki; }
    public void setCaSpki(String s)   { this.caSpki = s == null ? "" : s; }
    public String browserBinary()     { return browserBinary; }
    public void setBrowserBinary(String b) { this.browserBinary = b == null ? "" : b; }

    public void registerTool(ToolModule t) { tools.add(t); }

    // ---- routing between tools ----

    /** Register a destination for "send to <name>". */
    public void registerSink(String toolName, MessageSink sink) { sinks.put(toolName, sink); }

    public boolean hasSink(String toolName) { return sinks.containsKey(toolName); }

    /** See {@link MessageSink#singleItem()}. False for an unknown tool. */
    public boolean sinkTakesSingleItem(String toolName) {
        MessageSink s = sinks.get(toolName);
        return s != null && s.singleItem();
    }

    public List<String> sinkNames() { return new ArrayList<>(sinks.keySet()); }

    public void sendTo(String toolName, HttpService svc, HttpMessage req, HttpMessage resp, String caption) {
        MessageSink s = sinks.get(toolName);
        if (s != null) s.receive(svc, req, resp, caption);
        for (java.util.function.Consumer<String> l : sendListeners) l.accept(toolName);
    }

    private final List<java.util.function.Consumer<String>> sendListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Be told the tool name whenever something is sent to a tool, so the shell can badge its tab. */
    public void addSendListener(java.util.function.Consumer<String> l) { sendListeners.add(l); }

    // ---- scan launcher ----
    // Starting a scan lives in the dashboard; a right-click in the site map or
    // history starts one through here without those tools depending on each other.

    /** Starts a crawl (and, when {@code audit}, an audit) of a URL. */
    public interface ScanLauncher { void launch(String url, boolean audit); }

    private volatile ScanLauncher scanLauncher;

    public void setScanLauncher(ScanLauncher l) { this.scanLauncher = l; }

    private volatile Runnable pauseAll;
    /** The task owner (the dashboard) says how every running task is paused. */
    public void setPauseAll(Runnable r) { this.pauseAll = r; }

    /** Pause every running task; returns false when nothing owns the tasks yet. */
    public boolean pauseAllTasks() {
        Runnable r = pauseAll;
        if (r == null) return false;
        r.run();
        return true;
    }

    /** True once a scan engine owner (the dashboard) has registered a launcher. */
    public boolean canScan() { return scanLauncher != null; }

    /** Start a scan of {@code url}; crawl and audit when {@code audit}, crawl only otherwise. */
    public void launchScan(String url, boolean audit) {
        ScanLauncher l = scanLauncher;
        if (l != null && url != null && !url.isBlank()) l.launch(url, audit);
    }

    // ---- history ----

    public LogEntry record(String tool, HttpService svc, HttpMessage req) {
        LogEntry e = new LogEntry(tool, svc, req);
        store.add(e);
        return e;
    }

    public void siteMapChanged(LogEntry e) {
        for (SiteMapListener l : siteMapListeners) l.siteMapChanged(e);
    }

    /** Tell the site map listeners the history was replaced wholesale. */
    public void siteMapReloaded(List<LogEntry> all) {
        for (SiteMapListener l : siteMapListeners) l.siteMapReloaded(all);
    }

    public void addSiteMapListener(SiteMapListener l) { siteMapListeners.add(l); }

    // ---- issues ----

    /**
     * Add a scanner issue, de-duplicated. Returns true if newly added. When the
     * same finding is seen again (a de-dup hit), its new location is recorded on
     * the existing issue rather than dropped, so a site-wide finding keeps every
     * affected path without being stored once per URL.
     */
    public boolean addIssue(Issue i) {
        if (i == null) return false;
        Issue existing = issueByKey.putIfAbsent(i.dedupeKey(), i);
        if (existing != null) {
            // Same finding seen again: record this scan as a finder and the new
            // location, so each task's view shows the issues it found even though
            // the issue itself is stored once.
            boolean changed = existing.addLocation(i.path(), i.param());
            changed |= existing.addFoundBy(i.source());
            if (changed) {
                touch();
                for (IssueListener l : issueListeners) l.issueUpdated(existing);
            }
            return false;
        }
        synchronized (issues) { issues.add(i); }
        touch();
        for (IssueListener l : issueListeners) l.issueAdded(i);
        return true;
    }

    /** The issue already held for the same finding as {@code i}, or null. */
    public Issue existingIssue(Issue i) {
        return i == null ? null : issueByKey.get(i.dedupeKey());
    }

    /** Remove the issues matching {@code p}; returns how many were removed. */
    public int removeIssuesWhere(java.util.function.Predicate<Issue> p) {
        java.util.List<Issue> removed = new ArrayList<>();
        synchronized (issues) {
            issues.removeIf(i -> {
                if (p.test(i)) { issueByKey.remove(i.dedupeKey()); removed.add(i); return true; }
                return false;
            });
        }
        if (!removed.isEmpty()) {
            touch();
            for (IssueListener l : issueListeners) l.issuesReloaded();
        }
        return removed.size();
    }

    /** Issues were edited in place (not added): refresh the views once. */
    public void issuesChanged() {
        for (IssueListener l : issueListeners) l.issuesReloaded();
    }

    public List<Issue> issues() {
        synchronized (issues) { return new ArrayList<>(issues); }
    }

    /**
     * Replace all issues (used when restoring a saved project). Listeners get
     * one {@code issuesReloaded} rather than an event per issue.
     */
    public void restoreIssues(List<Issue> saved) {
        synchronized (issues) {
            issues.clear();
            issueByKey.clear();
            if (saved != null) {
                for (Issue i : saved) {
                    if (i != null && issueByKey.putIfAbsent(i.dedupeKey(), i) == null) issues.add(i);
                }
            }
        }
        for (IssueListener l : issueListeners) l.issuesReloaded();
    }

    public void addIssueListener(IssueListener l) { issueListeners.add(l); }

    // ---- scan tasks ----

    public void addTask(ScanTask t) {
        synchronized (tasks) { tasks.add(t); }
        taskChanged(t);
    }

    public void removeTask(ScanTask t) {
        synchronized (tasks) { tasks.remove(t); }
        taskChanged(t);
    }

    public List<ScanTask> tasks() {
        synchronized (tasks) { return new ArrayList<>(tasks); }
    }

    /** The scans worth saving: everything but the always-present live passive audit. */
    public List<ScanTask.Snapshot> taskSnapshots() {
        List<ScanTask.Snapshot> out = new ArrayList<>();
        for (ScanTask t : tasks()) {
            if (t.type() != ScanTask.Type.LIVE_PASSIVE) out.add(t.snapshot());
        }
        return out;
    }

    /**
     * Put a project's saved scans back on the dashboard, replacing any scans of
     * this session; the live passive audit stays. Each comes back finished.
     */
    public void restoreTasks(List<ScanTask.Snapshot> saved) {
        List<ScanTask> restored = new ArrayList<>();
        if (saved != null) for (ScanTask.Snapshot s : saved) if (s != null) restored.add(ScanTask.fromSnapshot(s));
        synchronized (tasks) {
            tasks.removeIf(t -> t.type() != ScanTask.Type.LIVE_PASSIVE);
            tasks.addAll(restored);
        }
        for (ScanTask t : restored) taskChanged(t);
    }

    public void taskChanged(ScanTask t) {
        touch();
        for (TaskListener l : taskListeners) l.taskChanged(t);
    }

    public void addTaskListener(TaskListener l) { taskListeners.add(l); }

    // ---- alerts ----

    public synchronized void alert(String tool, String message) {
        if (!alerts.isEmpty()) {
            Alert last = alerts.get(alerts.size() - 1);
            if (last.tool.equals(tool == null ? "suite" : tool) && last.message.equals(message)) {
                last.repeats++;
                for (AlertListener l : alertListeners) l.alertRaised(last);
                return;
            }
        }
        Alert a = new Alert(tool, message);
        alerts.add(a);
        for (AlertListener l : alertListeners) l.alertRaised(a);
    }

    public synchronized List<Alert> alerts() { return new ArrayList<>(alerts); }
    public synchronized void clearAlerts()   { alerts.clear(); }
    public void addAlertListener(AlertListener l) { alertListeners.add(l); }

    // ---- scope ----

    public void scopeChanged() { touch(); for (ScopeListener l : scopeListeners) l.scopeChanged(); }
    public void addScopeListener(ScopeListener l) { scopeListeners.add(l); }
}
