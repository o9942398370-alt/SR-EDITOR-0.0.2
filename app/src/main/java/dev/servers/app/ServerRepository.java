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
import java.util.HashSet;
import java.util.Set;
import java.util.Properties;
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
            if (findRunnableRoot(child, 5) != null || new File(child, "server.properties").isFile()) result.add(child);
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
            File serverRoot = findRunnableRoot(staging, 5);
            if (serverRoot == null) {
                throw new IOException("No start.sh or bedrock_server was found in the selected folder");
            }
            String launchIssue = getLaunchIssue(serverRoot);
            if (launchIssue != null) throw new IOException(launchIssue);
            if (!staging.renameTo(target)) throw new IOException("Could not finish copying the server folder");
            return target;
        } catch (Exception error) {
            deleteRecursively(staging);
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Server folder import failed", error);
        }
    }

    /**
     * Adds a complete Linux Bedrock server folder to an existing configuration-only server.
     * Existing server.properties is preserved and conflicting files are never overwritten.
     */
    public File attachServerFiles(Uri uri, File targetServerFolder) throws IOException {
        if (targetServerFolder == null || !targetServerFolder.isDirectory()
                || !new File(targetServerFolder, "server.properties").isFile()) {
            throw new IOException("The target must be an existing server configuration folder.");
        }
        DocumentFile source = DocumentFile.fromTreeUri(context, uri);
        if (source == null || !source.isDirectory()) throw new IOException("The selected folder could not be opened.");
        File staging = new File(serversDir, ".attach-" + System.nanoTime());
        ensureDirectory(staging);
        try {
            copyDocumentDirectory(source, staging, context.getContentResolver());
            File sourceRoot = findRunnableRoot(staging, 6);
            if (sourceRoot == null) {
                throw new IOException("The selected folder has no bedrock_server or start.sh.");
            }
            String launchIssue = getLaunchIssue(sourceRoot);
            if (launchIssue != null) throw new IOException(launchIssue);
            validateMergeConflicts(sourceRoot, targetServerFolder, sourceRoot);
            mergeNewServerFiles(sourceRoot, targetServerFolder, sourceRoot);
            File note = new File(targetServerFolder, "ADD_BEDROCK_SERVER_FILES.txt");
            if (note.isFile()) note.delete();
            return targetServerFolder;
        } catch (Exception error) {
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Could not attach the selected Bedrock server files", error);
        } finally {
            deleteRecursively(staging);
        }
    }

    private static void validateMergeConflicts(File source, File target, File sourceRoot) throws IOException {
        File[] children = source.listFiles();
        if (children == null) throw new IOException("Could not inspect the selected server folder.");
        for (File child : children) {
            if (source.equals(sourceRoot) && "server.properties".equals(child.getName())) continue;
            File destination = new File(target, child.getName());
            if (!destination.exists()) continue;
            if (child.isDirectory() && destination.isDirectory()) {
                validateMergeConflicts(child, destination, sourceRoot);
            } else {
                throw new IOException("Cannot attach server files because this file already exists: "
                        + destination.getName() + ". Existing files were not overwritten.");
            }
        }
    }

    private static void mergeNewServerFiles(File source, File target, File sourceRoot) throws IOException {
        File[] children = source.listFiles();
        if (children == null) throw new IOException("Could not read the selected server folder.");
        for (File child : children) {
            if (source.equals(sourceRoot) && "server.properties".equals(child.getName())) continue;
            File destination = new File(target, child.getName());
            if (child.isDirectory()) {
                if (!destination.isDirectory() && !destination.mkdirs()) {
                    throw new IOException("Could not create server subfolder: " + destination.getName());
                }
                mergeNewServerFiles(child, destination, sourceRoot);
            } else {
                try (InputStream input = new java.io.FileInputStream(child);
                     FileOutputStream output = new FileOutputStream(destination)) {
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                    output.getFD().sync();
                }
            }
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
            if (serverRoot == null) throw new IOException("The ZIP does not contain start.sh or bedrock_server");
            String launchIssue = getLaunchIssue(serverRoot);
            if (launchIssue != null) throw new IOException(launchIssue);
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

    /**
     * A start.sh file alone is not proof that the server is runnable. Some world
     * overlay ZIPs carry a tiny wrapper which expects the Bedrock server binary
     * from an existing installation but do not include that binary themselves.
     */
    public static String getLaunchIssue(File serverRoot) {
        if (serverRoot == null) return "The selected server folder is missing.";
        File start = new File(serverRoot, "start.sh");
        if (!start.isFile()) return null;
        File metadata = new File(serverRoot, "CIRCLE-PACKAGE.json");
        try (InputStream input = new java.io.FileInputStream(start);
             java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int total = 0;
            int count;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > 256 * 1024) return "start.sh is unusually large; inspect it before importing this server.";
                bytes.write(buffer, 0, count);
            }
            String script = bytes.toString("UTF-8");
            if (script.contains("bedrock_server") && !new File(serverRoot, "bedrock_server").isFile()) {
                if (metadata.isFile()) {
                    return "This ZIP is a world/packs overlay, not a complete Bedrock server. Its start.sh requires ./bedrock_server, but the executable is missing. Import the folder of an installed Bedrock Dedicated Server (including bedrock_server), then merge this ZIP's worlds, behavior_packs, resource_packs and server.properties into that installation.";
                }
                return "start.sh requires ./bedrock_server, but that executable is missing from this server folder. Import the complete Bedrock Dedicated Server folder, including its bedrock_server executable.";
            }
        } catch (IOException error) {
            return "Could not inspect start.sh: " + (error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
        }
        return null;
    }

        /** Shared preference key for the independent auto-restart switch on one server card. */
    public static String autoRestartPreferenceKey(File folder) {
        return "auto_restart_server:" + (folder == null ? "" : folder.getAbsolutePath());
    }

    /** Returns the first unused adjacent UDP port pair for Bedrock IPv4/IPv6 defaults. */
    public int[] nextAvailablePortPair() throws IOException {
        Set<Integer> used = collectUsedPorts();
        for (int port = 19132; port < 65535; port++) {
            if (!used.contains(port) && !used.contains(port + 1)) return new int[]{port, port + 1};
        }
        throw new IOException("No free Bedrock port pair remains.");
    }

    private Set<Integer> collectUsedPorts() throws IOException {
        Set<Integer> used = new HashSet<>();
        collectPorts(serversDir, 5, used);
        return used;
    }

    private static void collectPorts(File folder, int depth, Set<Integer> used) throws IOException {
        if (folder == null || depth < 0 || !folder.isDirectory()) return;
        File propertiesFile = new File(folder, "server.properties");
        if (propertiesFile.isFile()) {
            Properties properties = new Properties();
            try (InputStream input = new java.io.FileInputStream(propertiesFile)) {
                properties.load(input);
            }
            addPort(used, properties.getProperty("server-port"));
            addPort(used, properties.getProperty("server-portv6"));
        }
        File[] children = folder.listFiles(File::isDirectory);
        if (children != null) for (File child : children) collectPorts(child, depth - 1, used);
    }

    private static void addPort(Set<Integer> used, String text) {
        if (text == null) return;
        try {
            int port = Integer.parseInt(text.trim());
            if (port > 0 && port <= 65535) used.add(port);
        } catch (NumberFormatException ignored) { }
    }

    /** Creates a Bedrock configuration in private storage; executable files are not downloaded. */
    public File createServer(String displayName, int port, int portV6, int maxPlayers,
                             String levelName, String gameMode, String difficulty,
                             boolean allowCheats, boolean onlineMode, int viewDistance,
                             int tickDistance, String permissionLevel, boolean texturepackRequired)
            throws IOException {
        String safe = safeName(displayName, "BedrockServer");
        if (port < 1 || port > 65535 || portV6 < 1 || portV6 > 65535)
            throw new IOException("Ports must be between 1 and 65535.");
        if (port == portV6) throw new IOException("IPv4 and IPv6 ports must be different.");
        if (maxPlayers < 1 || maxPlayers > 1000) throw new IOException("Max players must be between 1 and 1000.");
        if (viewDistance < 5 || viewDistance > 32) throw new IOException("View distance must be between 5 and 32.");
        if (tickDistance < 4 || tickDistance > 12) throw new IOException("Tick distance must be between 4 and 12.");
        if (!Arrays.asList("survival", "creative", "adventure").contains(gameMode))
            throw new IOException("Invalid game mode.");
        if (!Arrays.asList("peaceful", "easy", "normal", "hard").contains(difficulty))
            throw new IOException("Invalid difficulty.");
        if (!Arrays.asList("visitor", "member", "operator").contains(permissionLevel))
            throw new IOException("Invalid player permission level.");
        Set<Integer> used = collectUsedPorts();
        if (used.contains(port) || used.contains(portV6))
            throw new IOException("One of these ports is already used by another server. Choose a free pair.");

        File target = uniqueDirectory(serversDir, safe);
        ensureDirectory(target);
        Properties properties = new Properties();
        properties.setProperty("server-name", safe);
        properties.setProperty("server-port", String.valueOf(port));
        properties.setProperty("server-portv6", String.valueOf(portV6));
        properties.setProperty("max-players", String.valueOf(maxPlayers));
        properties.setProperty("level-name", safeName(levelName, "world"));
        properties.setProperty("gamemode", gameMode);
        properties.setProperty("difficulty", difficulty);
        properties.setProperty("allow-cheats", String.valueOf(allowCheats));
        properties.setProperty("online-mode", String.valueOf(onlineMode));
        properties.setProperty("view-distance", String.valueOf(viewDistance));
        properties.setProperty("tick-distance", String.valueOf(tickDistance));
        properties.setProperty("default-player-permission-level", permissionLevel);
        properties.setProperty("texturepack-required", String.valueOf(texturepackRequired));
        properties.setProperty("server-authoritative-movement", "server-auth");
        properties.setProperty("compression-threshold", "1");
        properties.setProperty("content-log-file-enabled", "false");
        try (FileOutputStream output = new FileOutputStream(new File(target, "server.properties"))) {
            properties.store(output, "Bedrock Dedicated Server settings created by ◯");
            output.getFD().sync();
        } catch (Exception error) {
            deleteRecursively(target);
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Could not write server.properties", error);
        }
        String note = "This folder contains a Bedrock server configuration only.\n"
                + "To run it, add/import the matching Linux Bedrock Dedicated Server files, including bedrock_server.\n"
                + "No executable is downloaded by this app.\n";
        try (FileOutputStream output = new FileOutputStream(new File(target, "ADD_BEDROCK_SERVER_FILES.txt"))) {
            output.write(note.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            output.getFD().sync();
        }
        return target;
    }

    public static File findRunnableRoot(File folder, int depth) {
        if (depth < 0 || folder == null || !folder.isDirectory()) return null;
        if (new File(folder, "start.sh").isFile() || new File(folder, "bedrock_server").isFile()) return folder;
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
