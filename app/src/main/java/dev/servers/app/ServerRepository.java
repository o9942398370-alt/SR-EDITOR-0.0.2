package dev.servers.app;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;

import androidx.documentfile.provider.DocumentFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** App-private storage for imported server folders and build archives. */
public final class ServerRepository {
    private static final long MAX_EXPANDED_BYTES = 3L * 1024L * 1024L * 1024L;
    private static final int MAX_ZIP_ENTRIES = 100_000;
    private final Context context;
    private final File home;
    private final File serversDir;
    private final File buildsDir;
    private final File packsDir;
    private final File logsDir;

    public ServerRepository(Context context) throws IOException {
        this.context = context.getApplicationContext();
        this.home = new File(context.getDataDir(), "home");
        this.serversDir = new File(home, "servers");
        this.buildsDir = new File(home, "builds");
        this.packsDir = new File(home, "packs");
        this.logsDir = new File(home, "logs");
        ensureDirectory(home);
        ensureDirectory(serversDir);
        ensureDirectory(buildsDir);
        ensureDirectory(packsDir);
        ensureDirectory(logsDir);
    }

    public File home() { return home; }
    public File serversDirectory() { return serversDir; }
    public File buildsDirectory() { return buildsDir; }
    public File packsDirectory() { return packsDir; }
    public File logsDirectory() { return logsDir; }
    public File rootfsDirectory() { return new File(home, "rootfs"); }

    public List<File> scanServers() {
        File[] children = serversDir.listFiles(File::isDirectory);
        if (children == null) return Collections.emptyList();
        List<File> result = new ArrayList<>();
        for (File child : children) {
            if (findRunnableRoot(child, 5) != null) result.add(child);
        }
        result.sort(Comparator.comparing(f -> f.getName().toLowerCase(Locale.ROOT)));
        return result;
    }

    public File importServerFolder(Uri uri) throws IOException {
        DocumentFile source = DocumentFile.fromTreeUri(context, uri);
        if (source == null || !source.isDirectory()) throw new IOException("The selected folder could not be opened");
        String displayName = safeName(source.getName(), "Server");
        File target = uniqueDirectory(serversDir, displayName);
        File staging = new File(serversDir, ".import-" + System.nanoTime());
        ensureDirectory(staging);
        try {
            copyDocumentDirectory(source, staging, context.getContentResolver());
            if (findRunnableRoot(staging, 5) == null) {
                throw new IOException("No start.sh, bedrock_server or .jar server was found in the selected folder");
            }
            if (!staging.renameTo(target)) throw new IOException("Could not finish copying the server folder");
            return target;
        } catch (Exception error) {
            deleteRecursively(staging);
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Server folder import failed", error);
        }
    }

    public File importBuildZip(Uri uri, String displayName) throws IOException {
        String safe = safeName(displayName, "Build");
        File staging = new File(serversDir, ".build-" + System.nanoTime());
        ensureDirectory(staging);
        try (InputStream raw = context.getContentResolver().openInputStream(uri)) {
            if (raw == null) throw new IOException("Could not read the selected ZIP file");
            unzipSafely(raw, staging);
            File serverRoot = findRunnableRoot(staging, 6);
            if (serverRoot == null) throw new IOException("The ZIP does not contain start.sh, bedrock_server or a .jar server");
            File target = uniqueDirectory(serversDir, safe);
            if (serverRoot.equals(staging)) {
                if (!staging.renameTo(target)) throw new IOException("Could not move the imported build");
            } else {
                if (!serverRoot.renameTo(target)) throw new IOException("Could not move the server folder out of the ZIP");
                deleteRecursively(staging);
            }
            return target;
        } catch (Exception error) {
            deleteRecursively(staging);
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Build ZIP import failed", error);
        }
    }

    public File importPack(Uri uri, String displayName) throws IOException {
        File staging = new File(packsDir, ".pack-" + System.nanoTime());
        ensureDirectory(staging);
        try (InputStream raw = context.getContentResolver().openInputStream(uri)) {
            if (raw == null) throw new IOException("Could not read the selected pack");
            unzipSafely(raw, staging);
            File manifest = findFile(staging, "manifest.json", 5);
            if (manifest == null) throw new IOException("manifest.json was not found in this pack");
            File packRoot = manifest.getParentFile();
            PackInstaller.readManifest(packRoot);
            File target = uniqueDirectory(packsDir, safeName(displayName, "Pack"));
            if (!packRoot.renameTo(target)) throw new IOException("Could not save the pack");
            deleteRecursively(staging);
            return target;
        } catch (Exception error) {
            deleteRecursively(staging);
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Pack import failed", error);
        }
    }

    public static File findRunnableRoot(File folder, int depth) {
        if (depth < 0 || folder == null || !folder.isDirectory()) return null;
        if (new File(folder, "start.sh").isFile() || new File(folder, "bedrock_server").isFile()) return folder;
        File[] jars = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (jars != null && jars.length > 0) return folder;
        File[] children = folder.listFiles(File::isDirectory);
        if (children != null) {
            Arrays.sort(children, Comparator.comparing(File::getName));
            for (File child : children) {
                File found = findRunnableRoot(child, depth - 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static File findFile(File folder, String name, int depth) {
        if (folder == null || depth < 0 || !folder.isDirectory()) return null;
        File direct = new File(folder, name);
        if (direct.isFile()) return direct;
        File[] children = folder.listFiles(File::isDirectory);
        if (children != null) for (File child : children) {
            File found = findFile(child, name, depth - 1);
            if (found != null) return found;
        }
        return null;
    }

    private static void copyDocumentDirectory(DocumentFile source, File target, ContentResolver resolver) throws IOException {
        DocumentFile[] children = source.listFiles();
        if (children == null) throw new IOException("Could not list the selected server folder");
        for (DocumentFile child : children) {
            String name = safeName(child.getName(), "item");
            File destination = new File(target, name);
            if (child.isDirectory()) {
                ensureDirectory(destination);
                copyDocumentDirectory(child, destination, resolver);
            } else if (child.isFile()) {
                try (InputStream input = resolver.openInputStream(child.getUri());
                     FileOutputStream output = new FileOutputStream(destination)) {
                    if (input == null) throw new IOException("Could not read " + name);
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                    output.getFD().sync();
                }
            }
        }
    }

    private static void unzipSafely(InputStream input, File destination) throws IOException {
        String root = destination.getCanonicalPath() + File.separator;
        long expanded = 0;
        int entries = 0;
        try (ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            byte[] buffer = new byte[64 * 1024];
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > MAX_ZIP_ENTRIES) throw new IOException("ZIP contains too many files");
                String entryName = entry.getName().replace('\\', '/');
                if (entryName.startsWith("/") || entryName.matches("^[A-Za-z]:.*")) throw new IOException("Unsafe ZIP path blocked");
                File output = new File(destination, entryName);
                String canonical = output.getCanonicalPath();
                if (!canonical.startsWith(root) && !canonical.equals(destination.getCanonicalPath())) throw new IOException("Unsafe ZIP path blocked");
                if (entry.isDirectory()) {
                    ensureDirectory(output);
                } else {
                    File parent = output.getParentFile();
                    if (parent != null) ensureDirectory(parent);
                    try (FileOutputStream stream = new FileOutputStream(output)) {
                        int count;
                        while ((count = zip.read(buffer)) != -1) {
                            expanded += count;
                            if (expanded > MAX_EXPANDED_BYTES) throw new IOException("ZIP expands beyond the 3 GB safety limit");
                            stream.write(buffer, 0, count);
                        }
                        stream.getFD().sync();
                    }
                }
                zip.closeEntry();
            }
        }
    }

    private static File uniqueDirectory(File parent, String base) {
        File candidate = new File(parent, base);
        int index = 2;
        while (candidate.exists()) candidate = new File(parent, base + " " + index++);
        return candidate;
    }

    public static String safeName(String raw, String fallback) {
        if (raw == null || raw.trim().isEmpty()) return fallback;
        String safe = raw.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        if (safe.equals(".") || safe.equals("..")) return fallback;
        return safe.length() > 64 ? safe.substring(0, 64) : safe;
    }

    /** Stable per-folder key; prevents two servers with the same display name sharing logs or PRoot temp files. */
    public static String logKey(File folder) {
        String name = safeName(folder == null ? null : folder.getName(), "server");
        String path = folder == null ? "server" : folder.getAbsolutePath();
        return name + "-" + String.format(Locale.ROOT, "%08x", path.hashCode());
    }

    private static void ensureDirectory(File directory) throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Could not create " + directory.getAbsolutePath());
    }

    public static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
