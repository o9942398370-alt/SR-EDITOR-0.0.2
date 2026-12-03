package dev.servers.app;

import android.system.Os;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Downloads and integrity-checks the ARM64 Linux runtime before the first server launch. */
public final class RuntimeInstaller {
    private static final String ARCHIVE_NAME = "runtime-arm64-v0.0.2.tar.xz";
    private static final long MAX_DOWNLOAD_BYTES = 2L * 1024L * 1024L * 1024L;
    private static final long MAX_EXPANDED_BYTES = 6L * 1024L * 1024L * 1024L;
    private static final int MAX_ENTRIES = 350_000;

    public interface Progress { void onProgress(String stage); }

    private RuntimeInstaller() {}

    public static synchronized File ensureInstalled(android.content.Context context, Progress progress) throws IOException {
        File home = new File(context.getDataDir(), "home");
        File rootfs = new File(home, "rootfs");
        File marker = new File(home, "runtime-v0.0.2.ready");
        if (marker.isFile() && isRegularFileInRootfs(rootfs, "/usr/bin/java") && isRegularFileInRootfs(rootfs, "/usr/local/bin/box64")) {
            return rootfs;
        }
        if (BuildConfig.RUNTIME_ASSET_URL == null || BuildConfig.RUNTIME_ASSET_URL.trim().isEmpty()) {
            throw new IOException("Runtime release URL is missing. Build this APK from your public GitHub repository's Actions workflow.");
        }
        ensureDirectory(home);
        File cache = new File(context.getCacheDir(), "runtime-downloads");
        ensureDirectory(cache);
        File archive = new File(cache, ARCHIVE_NAME);
        File checksum = new File(cache, ARCHIVE_NAME + ".sha256");
        if (progress != null) progress.onProgress("Downloading Linux runtime (first launch only)…");
        download(BuildConfig.RUNTIME_ASSET_URL, archive, MAX_DOWNLOAD_BYTES);
        download(BuildConfig.RUNTIME_ASSET_URL + ".sha256", checksum, 64 * 1024);
        String expected = readFirstToken(checksum);
        if (expected.length() != 64) throw new IOException("The runtime checksum file is invalid");
        if (progress != null) progress.onProgress("Verifying runtime checksum…");
        String actual = sha256(archive);
        if (!expected.equalsIgnoreCase(actual)) {
            //noinspection ResultOfMethodCallIgnored
            archive.delete();
            throw new IOException("Runtime checksum mismatch. Download the APK and runtime from the same latest release.");
        }

        if (progress != null) progress.onProgress("Extracting Linux environment…");
        File staging = new File(home, "rootfs.partial");
        deleteTree(staging);
        ensureDirectory(staging);
        try (InputStream file = new BufferedInputStream(new java.io.FileInputStream(archive), 128 * 1024);
             XZCompressorInputStream xz = new XZCompressorInputStream(file, true);
             TarArchiveInputStream tar = new TarArchiveInputStream(xz)) {
            extractTarSafely(tar, staging);
        } catch (Exception error) {
            deleteTree(staging);
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Could not extract the Linux runtime", error);
        }
        if (!isRegularFileInRootfs(staging, "/usr/bin/java")
                || !isRegularFileInRootfs(staging, "/usr/local/bin/box64")) {
            deleteTree(staging);
            throw new IOException("The runtime archive is incomplete (Java or Box64 is missing)");
        }
        deleteTree(rootfs);
        if (!staging.renameTo(rootfs)) throw new IOException("Could not move the runtime into app storage");
        try (FileOutputStream out = new FileOutputStream(marker)) {
            out.write(("runtime-v0.0.2\nsha256=" + actual + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        //noinspection ResultOfMethodCallIgnored
        archive.delete();
        //noinspection ResultOfMethodCallIgnored
        checksum.delete();
        return rootfs;
    }

    private static void extractTarSafely(TarArchiveInputStream tar, File root) throws IOException {
        String base = root.getCanonicalPath();
        List<TarArchiveEntry> symlinks = new ArrayList<>();
        List<TarArchiveEntry> hardlinks = new ArrayList<>();
        long expanded = 0;
        int count = 0;
        TarArchiveEntry entry;
        byte[] buffer = new byte[64 * 1024];
        while ((entry = tar.getNextTarEntry()) != null) {
            if (++count > MAX_ENTRIES) throw new IOException("Runtime archive contains too many entries");
            String name = entry.getName().replace('\\', '/');
            if (name.startsWith("/") || name.matches("^[A-Za-z]:.*")) throw new IOException("Unsafe path in runtime archive");
            String[] pieces = name.split("/");
            for (String piece : pieces) if ("..".equals(piece)) throw new IOException("Unsafe parent path in runtime archive");
            while (name.startsWith("./")) name = name.substring(2);
            if (name.isEmpty() || ".".equals(name)) continue;
            File output = new File(root, name);
            String canonical = output.getCanonicalPath();
            if (!canonical.equals(base) && !canonical.startsWith(base + File.separator)) throw new IOException("Runtime archive tried to write outside its folder");
            if (entry.isSymbolicLink()) { symlinks.add(entry); continue; }
            if (entry.isLink()) { hardlinks.add(entry); continue; }
            if (entry.isDirectory()) {
                ensureDirectory(output);
                chmod(output, entry.getMode());
            } else if (entry.isFile()) {
                File parent = output.getParentFile();
                if (parent != null) ensureDirectory(parent);
                try (FileOutputStream out = new FileOutputStream(output)) {
                    int n;
                    while ((n = tar.read(buffer)) != -1) {
                        expanded += n;
                        if (expanded > MAX_EXPANDED_BYTES) throw new IOException("Runtime expands beyond the 6 GB safety limit");
                        out.write(buffer, 0, n);
                    }
                    out.getFD().sync();
                }
                chmod(output, entry.getMode());
            }
        }
        // Links are created after regular files so an archive symlink cannot redirect extraction.
        for (TarArchiveEntry link : hardlinks) {
            String targetName = link.getLinkName().replace('\\', '/');
            if (targetName.startsWith("/")) targetName = targetName.substring(1);
            for (String piece : targetName.split("/")) if ("..".equals(piece)) throw new IOException("Unsafe hard link in runtime archive");
            File target = new File(root, targetName);
            File output = new File(root, link.getName().replace('\\', '/'));
            if (!target.isFile()) throw new IOException("Runtime archive contains an unresolved hard link");
            File parent = output.getParentFile();
            if (parent != null) ensureDirectory(parent);
            try (InputStream in = new java.io.FileInputStream(target); FileOutputStream out = new FileOutputStream(output)) {
                byte[] buf = new byte[64 * 1024]; int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            }
        }
        for (TarArchiveEntry link : symlinks) {
            String name = link.getName().replace('\\', '/');
            while (name.startsWith("./")) name = name.substring(2);
            File output = new File(root, name);
            File parent = output.getParentFile();
            if (parent != null) ensureDirectory(parent);
            deleteTree(output);
            try { Os.symlink(link.getLinkName(), output.getAbsolutePath()); }
            catch (android.system.ErrnoException error) { throw new IOException("Could not create runtime symbolic link " + name, error); }
        }
    }

    /**
     * Resolve Linux guest paths without letting Android interpret absolute guest symlinks
     * from the device filesystem root. Ubuntu commonly makes /usr/bin/java a symlink chain.
     */
    private static boolean isRegularFileInRootfs(File rootfs, String guestPath) {
        try {
            File resolved = resolveRootfsPath(rootfs, guestPath);
            return java.nio.file.Files.isRegularFile(
                    resolved.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS);
        } catch (IOException error) {
            return false;
        }
    }

    private static File resolveRootfsPath(File rootfs, String guestPath) throws IOException {
        java.nio.file.Path root = rootfs.getCanonicalFile().toPath();
        String normalized = guestPath.replace('\\\\', '/');
        while (normalized.startsWith("/")) normalized = normalized.substring(1);

        java.nio.file.Path requested = root.resolve(normalized).normalize();
        if (!requested.startsWith(root)) throw new IOException("Guest path escaped the runtime root");

        java.util.ArrayDeque<java.nio.file.Path> pending = new java.util.ArrayDeque<>();
        for (java.nio.file.Path component : root.relativize(requested)) pending.addLast(component);

        java.nio.file.Path resolved = root;
        int followedLinks = 0;
        while (!pending.isEmpty()) {
            java.nio.file.Path component = pending.removeFirst();
            String part = component.toString();
            if (part.isEmpty() || ".".equals(part)) continue;
            if ("..".equals(part)) {
                if (resolved.equals(root)) throw new IOException("Runtime symlink escaped the root");
                resolved = resolved.getParent();
                continue;
            }

            java.nio.file.Path next = resolved.resolve(component);
            if (java.nio.file.Files.isSymbolicLink(next)) {
                if (++followedLinks > 40) throw new IOException("Runtime contains a symbolic-link loop");
                java.nio.file.Path target = java.nio.file.Files.readSymbolicLink(next);
                if (target.isAbsolute()) resolved = root;
                else resolved = next.getParent();

                java.util.List<java.nio.file.Path> targetParts = new java.util.ArrayList<>();
                for (java.nio.file.Path targetPart : target) targetParts.add(targetPart);
                for (int i = targetParts.size() - 1; i >= 0; i--) {
                    pending.addFirst(targetParts.get(i));
                }
            } else {
                resolved = next;
            }

            if (!resolved.normalize().startsWith(root)) {
                throw new IOException("Runtime symlink escaped the root");
            }
        }
        return resolved.toFile();
    }

    private static void download(String urlText, File destination, long maxBytes) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(urlText).openConnection();
        connection.setConnectTimeout(20_000);
        connection.setReadTimeout(90_000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "SR-EDITOR/0.0.2 Android");
        File part = new File(destination.getAbsolutePath() + ".part");
        try {
            int code = connection.getResponseCode();
            if (code != 200) throw new IOException("Runtime download returned HTTP " + code + ". Check that the GitHub repository is public and its latest release has the runtime asset.");
            long declared = connection.getContentLengthLong();
            if (declared > maxBytes) throw new IOException("Download is larger than the allowed size");
            try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(part)) {
                byte[] buffer = new byte[128 * 1024];
                long total = 0;
                int n;
                while ((n = in.read(buffer)) != -1) {
                    total += n;
                    if (total > maxBytes) throw new IOException("Download exceeded the size limit");
                    out.write(buffer, 0, n);
                }
                out.getFD().sync();
            }
            if (destination.exists() && !destination.delete()) throw new IOException("Could not replace old runtime download");
            if (!part.renameTo(destination)) throw new IOException("Could not finalize runtime download");
        } finally {
            connection.disconnect();
            //noinspection ResultOfMethodCallIgnored
            part.delete();
        }
    }

    private static String readFirstToken(File file) throws IOException {
        try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.FileReader(file))) {
            String line = reader.readLine();
            if (line == null) return "";
            String[] parts = line.trim().split("\\s+");
            return parts.length == 0 ? "" : parts[0].toLowerCase(Locale.ROOT);
        }
    }

    private static String sha256(File file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new java.io.FileInputStream(file)) {
                byte[] buffer = new byte[128 * 1024];
                int n;
                while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n);
            }
            StringBuilder result = new StringBuilder();
            for (byte b : digest.digest()) result.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            return result.toString();
        } catch (java.security.NoSuchAlgorithmException error) {
            throw new IOException("SHA-256 is not available", error);
        }
    }

    private static void chmod(File file, int mode) {
        int safeMode = mode & 0777;
        if (file.isDirectory()) safeMode |= 0700;
        try { Os.chmod(file.getAbsolutePath(), safeMode); }
        catch (android.system.ErrnoException ignored) {
            // PRoot reads files as the owning app; keep extraction non-fatal for filesystems with restricted mode bits.
        }
    }

    private static void ensureDirectory(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Could not create " + dir.getAbsolutePath());
    }

    private static void deleteTree(File root) {
        if (root == null) return;
        java.nio.file.Path path = root.toPath();
        if (!java.nio.file.Files.exists(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;
        // A Linux rootfs contains absolute and relative symlinks. Never follow
        // them while cleaning up: some point outside the app's Android path.
        if (java.nio.file.Files.isDirectory(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                && !java.nio.file.Files.isSymbolicLink(path)) {
            File[] children = root.listFiles();
            if (children != null) for (File child : children) deleteTree(child);
        }
        try { java.nio.file.Files.deleteIfExists(path); }
        catch (IOException ignored) { /* caller will detect a failed rename or extraction */ }
    }
}
