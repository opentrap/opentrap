package opensuite.proxy;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.function.BooleanSupplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Fetches Open Suite's own browser the first time it is wanted, so a machine with
 * no browser installed needs nothing done by hand. The same pinned Chromium
 * snapshot and checksums as fetch-browser.sh (tools/versions): the download is
 * verified before anything is unpacked, and only a complete, verified tree is
 * moved into place.
 */
public final class BrowserInstaller {

    /** Pinned in step with tools/versions; a test holds the two together. */
    static final String REVISION = "1725220";
    static final String CHROME_SHA256 = "b33932ab6f6cfbc6b8c666cb6812ebd3090f3a39776d9444e3164ae7e0e07c17";
    static final String DRIVER_SHA256 = "7cd2d78d706d76fb62de981d0d8d7590bc039fdbac46847520cf4d41427aaec3";
    private static final String BASE = "https://commondatastorage.googleapis.com/chromium-browser-snapshots/Linux_x64/";

    private BrowserInstaller() {}

    /** Told how far the work has got: what is being done, bytes so far and bytes in all (-1 when not known). */
    public interface Progress { void at(String step, long done, long total); }

    /** True where the pinned build runs: 64-bit Intel or AMD Linux. */
    public static boolean supported() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(java.util.Locale.ROOT);
        return os.contains("linux") && (arch.equals("amd64") || arch.equals("x86_64"));
    }

    /** Download, verify and unpack the browser and its driver into {@code browserDir}. */
    public static void install(File browserDir, Progress progress, BooleanSupplier cancelled) throws IOException {
        if (!supported()) throw new IOException("The bundled browser supports 64-bit Linux only.");
        Files.createDirectories(browserDir.toPath());
        Path tmp = Files.createTempDirectory(browserDir.toPath(), ".fetch");
        try {
            Path chromeZip = tmp.resolve("chrome.zip"), driverZip = tmp.resolve("driver.zip");
            download(BASE + REVISION + "/chrome-linux.zip", chromeZip, "Downloading browser", progress, cancelled);
            verify(chromeZip, CHROME_SHA256);
            download(BASE + REVISION + "/chromedriver_linux64.zip", driverZip, "Downloading driver", progress, cancelled);
            verify(driverZip, DRIVER_SHA256);
            progress.at("Unpacking", -1, -1);
            Path out = tmp.resolve("out");
            unzip(chromeZip, out, cancelled);
            unzip(driverZip, out, cancelled);
            Path chrome = out.resolve("chrome-linux");
            if (!Files.isRegularFile(chrome.resolve("chrome"))) throw new IOException("The download did not contain the browser.");
            Files.writeString(chrome.resolve("REVISION"), REVISION + "\n");
            Path dest = browserDir.toPath().resolve("chrome-linux");
            deleteTree(dest);
            Files.move(chrome, dest, StandardCopyOption.ATOMIC_MOVE);
            Path driver = out.resolve("chromedriver_linux64").resolve("chromedriver");
            if (Files.isRegularFile(driver)) Files.move(driver, browserDir.toPath().resolve("chromedriver"), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            deleteTree(tmp);
        }
    }

    private static void download(String url, Path to, String step, Progress progress, BooleanSupplier cancelled) throws IOException {
        try {
            HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(java.time.Duration.ofSeconds(20)).build();
            HttpResponse<InputStream> r = http.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() != 200) throw new IOException("The download server returned HTTP " + r.statusCode() + ".");
            long total = r.headers().firstValueAsLong("content-length").orElse(-1);
            try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(to)) {
                byte[] buf = new byte[1 << 16];
                long done = 0;
                for (int n; (n = in.read(buf)) > 0; ) {
                    if (cancelled.getAsBoolean()) throw new IOException("Cancelled.");
                    out.write(buf, 0, n);
                    progress.at(step, done += n, total);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Cancelled.");
        }
    }

    /** Refuse a file whose SHA-256 is not the pinned one. */
    static void verify(Path file, String sha256) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[1 << 16];
            for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
            String got = HexFormat.of().formatHex(md.digest());
            if (!got.equalsIgnoreCase(sha256)) throw new IOException("The download failed checksum verification and was discarded.");
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    /**
     * Unpack an archive under {@code dir}. An entry that would land outside it
     * is refused, and a program or script is made executable, since the archive
     * format read here does not carry file modes.
     */
    static void unzip(Path zip, Path dir, BooleanSupplier cancelled) throws IOException {
        Path root = dir.toAbsolutePath().normalize();
        Files.createDirectories(root);
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (cancelled.getAsBoolean()) throw new IOException("Cancelled.");
                Path to = root.resolve(e.getName()).normalize();
                if (!to.startsWith(root)) throw new IOException("The archive contains a path outside the extraction directory: " + e.getName());
                if (e.isDirectory()) { Files.createDirectories(to); continue; }
                Files.createDirectories(to.getParent());
                Files.copy(in, to, StandardCopyOption.REPLACE_EXISTING);
                if (runnable(to)) to.toFile().setExecutable(true, false);
            }
        }
    }

    /** A native program (ELF) or a script with an interpreter line. */
    static boolean runnable(Path file) throws IOException {
        byte[] head = new byte[4];
        int n;
        try (InputStream in = Files.newInputStream(file)) { n = in.readNBytes(head, 0, 4); }
        return (n == 4 && head[0] == 0x7F && head[1] == 'E' && head[2] == 'L' && head[3] == 'F') || (n >= 2 && head[0] == '#' && head[1] == '!');
    }

    private static void deleteTree(Path p) throws IOException {
        if (!Files.exists(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;
        try (java.util.stream.Stream<Path> walk = Files.walk(p)) {
            for (Path x : (Iterable<Path>) walk.sorted(java.util.Comparator.reverseOrder())::iterator) Files.deleteIfExists(x);
        }
    }
}
