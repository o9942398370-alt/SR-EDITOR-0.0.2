package dev.servers.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import java.net.InetAddress;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Owns each server process independently and keeps a separate console log for every server. */
public final class ServerRuntimeService extends Service {
    private static final String CHANNEL_ID = "sr_editor_servers";
    private static final int NOTIFICATION_ID = 7201;
    private static final String ACTION_START = "dev.servers.app.START";
    private static final String ACTION_STOP = "dev.servers.app.STOP";
    private static final String ACTION_INPUT = "dev.servers.app.INPUT";
    private static final String ACTION_RESTART = "dev.servers.app.RESTART";
    private static final String EXTRA_SERVER = "server_directory";
    private static final String EXTRA_COMMAND = "console_command";
    private final Map<String, Running> running = new ConcurrentHashMap<>();
    private final Map<String, Integer> restartAttempts = new ConcurrentHashMap<>();
    private final java.util.Set<String> intentionalStops = ConcurrentHashMap.newKeySet();
    private final java.util.Set<String> startingServers = ConcurrentHashMap.newKeySet();
    private final java.util.concurrent.atomic.AtomicInteger pendingWork = new java.util.concurrent.atomic.AtomicInteger();
    private java.util.concurrent.ExecutorService workers;
    private PowerManager.WakeLock wakeLock;

    private static final class Running {
        final File serverFolder;
        final Process process;
        final long startedAtMs;
        Running(File serverFolder, Process process) {
            this.serverFolder = serverFolder;
            this.process = process;
            this.startedAtMs = System.currentTimeMillis();
        }
    }

    private static final class DirectLaunch {
        final File cachedExecutable;
        final File wrapper;
        final String guestBinaryPath;
        final boolean box64;
        DirectLaunch(File cachedExecutable, File wrapper, String guestBinaryPath, boolean box64) {
            this.cachedExecutable = cachedExecutable;
            this.wrapper = wrapper;
            this.guestBinaryPath = guestBinaryPath;
            this.box64 = box64;
        }
    }

    public static void startServer(Context context, File directory) { send(context, ACTION_START, directory.getAbsolutePath(), null); }
    public static void stopServer(Context context, File directory) { send(context, ACTION_STOP, directory.getAbsolutePath(), null); }
    public static void sendCommand(Context context, File directory, String command) { send(context, ACTION_INPUT, directory.getAbsolutePath(), command); }
    public static void restartServer(Context context, File directory) { send(context, ACTION_RESTART, directory.getAbsolutePath(), null); }

    private static void send(Context context, String action, String directory, String command) {
        Intent intent = new Intent(context, ServerRuntimeService.class);
        intent.setAction(action);
        intent.putExtra(EXTRA_SERVER, directory);
        if (command != null) intent.putExtra(EXTRA_COMMAND, command);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent);
        else context.startService(intent);
    }

    @Override public void onCreate() {
        super.onCreate();
        workers = java.util.concurrent.Executors.newCachedThreadPool();
        createNotificationChannel();
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "◯:ServerRuntime");
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIFICATION_ID, buildNotification());
        if (intent == null) {
            // Android may recreate a sticky foreground service after reclaiming its process.
            // Reconcile the server list saved before the process was reclaimed.
            java.util.Set<String> savedServers = getPersistedServers();
            for (String path : savedServers) {
                File folder = new File(path);
                submitWork(() -> startInternal(folder));
            }
            if (savedServers.isEmpty()) maybeStopService();
            return START_STICKY;
        }
        String action = intent.getAction();
        String path = intent.getStringExtra(EXTRA_SERVER);
        if (path != null) {
            File folder = new File(path);
            if (ACTION_START.equals(action)) submitWork(() -> startInternal(folder));
            else if (ACTION_STOP.equals(action)) submitWork(() -> stopInternal(folder));
            else if (ACTION_RESTART.equals(action)) submitWork(() -> restartInternal(folder));
            else if (ACTION_INPUT.equals(action)) submitWork(() -> inputInternal(folder, intent.getStringExtra(EXTRA_COMMAND)));
        }
        return START_STICKY;
    }

    private synchronized void startInternal(File serverFolder) {
        String key = serverFolder.getAbsolutePath();
        Running existing = running.get(key);
        if (existing != null && existing.process.isAlive()) {
            appendLog(serverFolder, "[◯] This server is already running.");
            return;
        }
        startingServers.add(key);
        try {
            acquireWakeLock();
            if (!serverFolder.isDirectory()) throw new java.io.IOException("The selected server folder no longer exists.");
            boolean directFolder = new ServerRepository(this).isDirectServerFolder(serverFolder);
            File serverRoot = ServerRepository.findRunnableRoot(serverFolder, 6);
            if (serverRoot == null) throw new java.io.IOException(
                    "This server folder contains configuration only. Attach a complete Linux Bedrock server folder with bedrock_server or start.sh before starting.");
            String launchIssue = ServerRepository.getLaunchIssue(serverRoot);
            if (launchIssue != null) throw new java.io.IOException(launchIssue);
            File rootfs = RuntimeInstaller.ensureInstalled(this, stage -> appendLog(serverFolder, "[Runtime] " + stage));
            updateGuestDns(rootfs);
            File serverMount = new File(rootfs, "servers/current");
            if (!serverMount.isDirectory() && !serverMount.mkdirs()) throw new java.io.IOException("Could not create Linux server mount folder");
            File proot = new File(getApplicationInfo().nativeLibraryDir, "libproot.so");
            File loader = new File(getApplicationInfo().nativeLibraryDir, "libproot-loader.so");
            if (!proot.isFile() || !loader.isFile()) throw new java.io.IOException("The APK is missing its bundled Android PRoot runtime. Rebuild it from the GitHub Actions workflow.");

            String instance = safeLogKey(serverFolder);
            DirectLaunch directLaunch = directFolder ? prepareDirectLaunch(rootfs, serverRoot, instance) : null;
            String guestCommand = makeGuestCommand(serverRoot, directLaunch);
            List<String> args = new ArrayList<>();
            args.add(proot.getAbsolutePath());
            args.addAll(Arrays.asList("--kill-on-exit", "--link2symlink", "--sysvipc", "-L", "-0"));
            args.add("--rootfs=" + rootfs.getCanonicalPath());
            args.add("--cwd=/servers/current");
            args.add("--bind=/dev");
            args.add("--bind=/proc");
            args.add("--bind=/sys");
            args.add("--bind=" + serverRoot.getCanonicalPath() + ":/servers/current");
            if (directLaunch != null) {
                if (directLaunch.box64) {
                    args.add("--bind=" + directLaunch.cachedExecutable.getCanonicalPath() + ":" + directLaunch.guestBinaryPath);
                    args.add("--bind=" + directLaunch.wrapper.getCanonicalPath() + ":/servers/current/bedrock_server");
                } else {
                    args.add("--bind=" + directLaunch.cachedExecutable.getCanonicalPath() + ":/servers/current/bedrock_server");
                }
            }
            args.add("/usr/bin/env");
            args.add("-i");
            args.add("HOME=/root");
            args.add("USER=root");
            args.add("LOGNAME=root");
            args.add("SHELL=/bin/bash");
            args.add("LANG=C.UTF-8");
            args.add("TERM=xterm-256color");
            args.add("PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin");
            args.add("TMPDIR=/tmp");
            args.add("BOX64_LD_LIBRARY_PATH=/usr/lib/box64-x86_64-linux-gnu:/servers/current");
            args.add("BOX64_PATH=/usr/local/bin");
            args.add("/bin/bash");
            args.add("-lc");
            args.add(guestCommand);

            File tmp = new File(getCacheDir(), "proot/" + instance);
            File l2s = new File(new File(new File(getDataDir(), "home"), "run"), instance + "/.l2s");
            if (!tmp.isDirectory() && !tmp.mkdirs()) throw new java.io.IOException("Could not create PRoot temporary folder");
            if (!l2s.isDirectory() && !l2s.mkdirs()) throw new java.io.IOException("Could not create PRoot link folder");

            ProcessBuilder builder = new ProcessBuilder(args).redirectErrorStream(true);
            Map<String, String> env = builder.environment();
            env.clear();
            env.put("PATH", "/system/bin");
            env.put("ANDROID_ROOT", "/system");
            env.put("ANDROID_DATA", "/data");
            env.put("PROOT_LOADER", loader.getAbsolutePath());
            env.put("PROOT_TMP_DIR", tmp.getAbsolutePath());
            env.put("PROOT_L2S_DIR", l2s.getAbsolutePath());
            env.put("PROOT_NO_SECCOMP", "1");

            appendLog(serverFolder, "[◯] Starting " + serverRoot.getName() + "…");
            Process process = builder.start();
            Running runningServer = new Running(serverFolder, process);
            running.put(key, runningServer);
            persistServer(key, true);
            intentionalStops.remove(key);
            updateRunningMarker(serverFolder, true);
            updateNotification();
            Thread reader = new Thread(() -> readOutput(runningServer), "server-console-" + safeLogKey(serverFolder));
            reader.setDaemon(true);
            reader.start();
        } catch (Exception error) {
            appendLog(serverFolder, "[ERROR] " + safeMessage(error));
            updateRunningMarker(serverFolder, false);
            persistServer(key, false);
        } finally {
            startingServers.remove(key);
            if (running.isEmpty()) maybeStopService();
        }
    }

    private synchronized void restartInternal(File folder) {
        String key = folder.getAbsolutePath();
        intentionalStops.add(key);
        Running current = running.get(key);
        if (current != null) {
            try {
                // Ask Bedrock to stop cleanly before forcing the process to exit.
                current.process.getOutputStream().write("stop\n".getBytes(StandardCharsets.UTF_8));
                current.process.getOutputStream().flush();
                if (!current.process.waitFor(5, TimeUnit.SECONDS)) {
                    current.process.destroy();
                    if (!current.process.waitFor(2, TimeUnit.SECONDS)) {
                        current.process.destroyForcibly();
                        current.process.waitFor(2, TimeUnit.SECONDS);
                    }
                }
            } catch (Exception ignored) {
                current.process.destroyForcibly();
            }
            running.remove(key, current);
            updateRunningMarker(folder, false);
        }
        persistServer(key, false);
        intentionalStops.remove(key);
        restartAttempts.remove(key);
        updateNotification();
        startInternal(folder);
    }

    private void updateGuestDns(File rootfs) {
        StringBuilder contents = new StringBuilder();
        try {
            ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            Network active = manager == null ? null : manager.getActiveNetwork();
            LinkProperties links = manager == null || active == null ? null : manager.getLinkProperties(active);
            if (links != null) for (InetAddress dns : links.getDnsServers()) {
                if (dns != null && !dns.isAnyLocalAddress()) contents.append("nameserver ").append(dns.getHostAddress()).append('\n');
            }
        } catch (Exception ignored) { }
        if (contents.length() == 0) contents.append("nameserver 1.1.1.1\nnameserver 8.8.8.8\n");
        try {
            File etc = new File(rootfs, "etc");
            if (!etc.isDirectory()) etc.mkdirs();
            File resolver = new File(etc, "resolv.conf");
            // Replace an archive symlink itself instead of following it outside the guest root.
            if (java.nio.file.Files.isSymbolicLink(resolver.toPath())) java.nio.file.Files.delete(resolver.toPath());
            try (FileOutputStream out = new FileOutputStream(resolver, false)) {
                out.write(contents.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) { }
    }

    private String makeGuestCommand(File serverRoot, DirectLaunch directLaunch) throws java.io.IOException {
        File bedrock = new File(serverRoot, "bedrock_server");
        File start = new File(serverRoot, "start.sh");
        if (directLaunch == null) {
            if (bedrock.isFile()) prepareBedrockExecutable(serverRoot, bedrock);
            prepareShellScripts(serverRoot, 4);
        }
        if (start.isFile()) return "exec /bin/bash ./start.sh";
        if (directLaunch != null) {
            if (directLaunch.box64) return "exec /usr/local/bin/box64 " + shellQuote(directLaunch.guestBinaryPath);
            return "exec ./bedrock_server";
        }
        if (bedrock.isFile()) {
            String marker = readPrefix(bedrock);
            if (marker.contains("◯ BOX64 WRAPPER")) return "exec ./bedrock_server";
            int machine = readElfMachine(bedrock);
            if (machine == 62) return "exec /usr/local/bin/box64 ./bedrock_server";
            if (machine == 183) return "exec ./bedrock_server";
            throw new java.io.IOException("bedrock_server is not an x86_64 or ARM64 Linux ELF binary (ELF machine " + machine + ")");
        }
        throw new java.io.IOException("No Bedrock executable or start.sh was found in this server folder.");
    }

    private DirectLaunch prepareDirectLaunch(File rootfs, File serverRoot, String instance)
            throws java.io.IOException {
        File source = new File(serverRoot, "bedrock_server");
        if (!source.isFile()) throw new java.io.IOException("Direct mode needs a bedrock_server executable in the selected server folder.");
        int machine = readElfMachine(source);
        if (machine != 62 && machine != 183) throw new java.io.IOException("Direct mode supports x86_64 Box64 or ARM64 Bedrock executables only.");
        File cacheDir = new File(getFilesDir(), "direct-server-bin/" + instance);
        if (!cacheDir.isDirectory() && !cacheDir.mkdirs()) throw new java.io.IOException("Could not create the private executable cache for this direct server.");
        String cachedName = machine == 62 ? "bedrock_server.x86_64" : "bedrock_server.arm64";
        File cached = copyDirectExecutable(source, new File(cacheDir, cachedName), machine == 183);
        if (machine == 183) return new DirectLaunch(cached, null, null, false);
        String guestBinaryPath = "/opt/sr-editor/" + instance + "/bedrock_server.x86_64";
        File guestDirectory = new File(rootfs, "opt/sr-editor/" + instance);
        if (!guestDirectory.isDirectory() && !guestDirectory.mkdirs()) throw new java.io.IOException("Could not create the PRoot executable mount folder.");
        File guestPlaceholder = new File(guestDirectory, "bedrock_server.x86_64");
        if (!guestPlaceholder.isFile() && !guestPlaceholder.createNewFile()) throw new java.io.IOException("Could not prepare the PRoot executable mount point.");
        File wrapper = new File(cacheDir, "bedrock_server-wrapper.sh");
        String wrapperText = "#!/bin/sh\n# SR-EDITOR direct-folder launcher\nexec /usr/local/bin/box64 "
                + shellQuote(guestBinaryPath) + " \"$@\"\n";
        try (FileOutputStream output = new FileOutputStream(wrapper, false)) {
            output.write(wrapperText.getBytes(StandardCharsets.UTF_8));
            output.getFD().sync();
        }
        if (!wrapper.setExecutable(true, false)) throw new java.io.IOException("Could not make the private Box64 launcher executable.");
        return new DirectLaunch(cached, wrapper, guestBinaryPath, true);
    }

    private File copyDirectExecutable(File source, File target, boolean executable) throws java.io.IOException {
        if (!source.isFile() || source.length() <= 0) throw new java.io.IOException("The Bedrock executable is empty or missing.");
        boolean copy = !target.isFile() || target.length() != source.length() || target.lastModified() != source.lastModified();
        if (copy) {
            File temporary = new File(target.getParentFile(), target.getName() + ".tmp");
            try (FileInputStream input = new FileInputStream(source); FileOutputStream output = new FileOutputStream(temporary, false)) {
                byte[] buffer = new byte[128 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                output.getFD().sync();
            }
            try {
                java.nio.file.Files.move(temporary.toPath(), target.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                java.nio.file.Files.move(temporary.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            target.setLastModified(source.lastModified());
        }
        if (executable && !target.setExecutable(true, false)) throw new java.io.IOException("Could not mark the cached ARM64 Bedrock executable as executable.");
        return target;
    }

    private static void prepareBedrockExecutable(File serverRoot, File bedrock) throws java.io.IOException {
        String firstLine = readPrefix(bedrock);
        if (firstLine.contains("◯ BOX64 WRAPPER")) {
            bedrock.setExecutable(true, false);
            return;
        }
        int machine = readElfMachine(bedrock);
        bedrock.setExecutable(true, false);
        if (machine == 183) return;
        if (machine != 62) {
            throw new java.io.IOException("bedrock_server is not an x86_64 or ARM64 Linux ELF binary (ELF machine " + machine + ")");
        }

        File original = new File(serverRoot, "bedrock_server.box64");
        if (original.exists()) {
            int suffix = 2;
            do { original = new File(serverRoot, "bedrock_server.box64." + suffix++); }
            while (original.exists());
        }
        if (!bedrock.renameTo(original)) throw new java.io.IOException("Could not prepare the x86_64 Bedrock executable for Box64");
        String wrapper = "#!/bin/sh\n# ◯ BOX64 WRAPPER\nexec /usr/local/bin/box64 " + shellQuote("./" + original.getName()) + " \"$@\"\n";
        try (FileOutputStream out = new FileOutputStream(bedrock)) {
            out.write(wrapper.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        if (!bedrock.setExecutable(true, false)) throw new java.io.IOException("Could not mark the Box64 launcher executable");
        original.setExecutable(true, false);
    }

    private static void prepareShellScripts(File folder, int depth) {
        if (folder == null || depth < 0 || !folder.isDirectory()) return;
        File[] children = folder.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory() && depth > 0) prepareShellScripts(child, depth - 1);
            else if (child.isFile() && (child.getName().toLowerCase(Locale.ROOT).endsWith(".sh")
                    || child.getName().equals("bedrock_server"))) child.setExecutable(true, false);
        }
    }

    private static String readPrefix(File file) {
        // Bound the read: the first bytes of an ELF executable are binary data;
        // never use BufferedReader.readLine() on a potentially multi-GB server file.
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] bytes = new byte[256];
            int count = in.read(bytes);
            return count <= 0 ? "" : new String(bytes, 0, count, StandardCharsets.US_ASCII);
        } catch (Exception ignored) { return ""; }
    }

    private static int readElfMachine(File file) throws java.io.IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] h = new byte[20];
            int offset = 0;
            while (offset < h.length) {
                int n = in.read(h, offset, h.length - offset);
                if (n < 0) break;
                offset += n;
            }
            if (offset < 20 || h[0] != 0x7f || h[1] != 'E' || h[2] != 'L' || h[3] != 'F') throw new java.io.IOException("bedrock_server is not an ELF executable");
            if (h[5] != 1) throw new java.io.IOException("Big-endian ELF is not supported");
            return (h[18] & 0xff) | ((h[19] & 0xff) << 8);
        }
    }

    private static String shellQuote(String value) { return "'" + value.replace("'", "'\\''") + "'"; }

    private void readOutput(Running server) {
        try (InputStreamReader reader = new InputStreamReader(server.process.getInputStream(), StandardCharsets.UTF_8)) {
            char[] buffer = new char[4096];
            StringBuilder line = new StringBuilder();
            boolean escape = false;
            boolean csi = false;
            boolean osc = false;
            boolean oscEscape = false;
            int count;
            while ((count = reader.read(buffer)) != -1) {
                for (int i = 0; i < count; i++) {
                    char ch = buffer[i];
                    // Remove ANSI escape sequences instead of showing escape-code fragments.
                    if (csi) {
                        if (ch >= '@' && ch <= '~') csi = false;
                        continue;
                    }
                    if (osc) {
                        if (ch == 7 || (oscEscape && ch == 92)) osc = false;
                        oscEscape = ch == 27;
                        continue;
                    }
                    if (escape) {
                        escape = false;
                        if (ch == '[') csi = true;
                        else if (ch == ']') osc = true;
                        continue;
                    }
                    if (ch == 27) {
                        escape = true;
                        continue;
                    }
                    if (ch == '\n' || ch == '\r') {
                        if (line.length() > 0) {
                            appendLog(server.serverFolder, line.toString());
                            line.setLength(0);
                        }
                    } else if (ch == '\t' || ch >= 0x20) {
                        line.append(ch);
                        if (line.length() > 16384) {
                            appendLog(server.serverFolder, line.toString());
                            line.setLength(0);
                        }
                    }
                }
            }
            if (line.length() > 0) appendLog(server.serverFolder, line.toString());
        } catch (Exception error) {
            appendLog(server.serverFolder, "[Console reader] " + safeMessage(error));
        } finally {
            int code = -1;
            try {
                code = server.process.waitFor();
                appendLog(server.serverFolder, "[◯] Server process exited with code " + code + ".");
            } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            String key = server.serverFolder.getAbsolutePath();
            boolean removed = running.remove(key, server);
            boolean intentional = intentionalStops.remove(key);
            if (removed) {
                updateRunningMarker(server.serverFolder, false);
                if (intentional) {
                    persistServer(key, false);
                    restartAttempts.remove(key);
                } else if (shouldAutoRestart(server)) {
                    scheduleRestart(server, code);
                } else {
                    persistServer(key, false);
                }
                updateNotification();
                releaseWakeLockIfIdle();
                if (!hasScheduledRestart(key)) maybeStopService();
            }
        }
    }

    private synchronized void stopInternal(File folder) {
        String key = folder.getAbsolutePath();
        intentionalStops.add(key);
        Running server = running.get(key);
        if (server == null) {
            appendLog(folder, "[◯] This server is not running.");
            updateRunningMarker(folder, false);
            persistServer(key, false);
            intentionalStops.remove(key);
            updateNotification();
            releaseWakeLockIfIdle();
            maybeStopService();
            return;
        }
        try {
            server.process.getOutputStream().write("stop\n".getBytes(StandardCharsets.UTF_8));
            server.process.getOutputStream().flush();
            if (!server.process.waitFor(5, TimeUnit.SECONDS)) server.process.destroy();
            if (!server.process.waitFor(2, TimeUnit.SECONDS)) server.process.destroyForcibly();
        } catch (Exception error) {
            server.process.destroyForcibly();
        }
        appendLog(folder, "[◯] Stop requested.");
        if (!server.process.isAlive() && running.remove(key, server)) {
            // The reader thread will also observe process exit. Removing the exact
            // instance here makes that second cleanup a no-op; consume the stop flag.
            updateRunningMarker(folder, false);
            persistServer(key, false);
            intentionalStops.remove(key);
            updateNotification();
            releaseWakeLockIfIdle();
        }
    }

    private synchronized void inputInternal(File folder, String command) {
        if (command == null || command.trim().isEmpty()) return;
        String submitted = command.trim();
        appendLog(folder, "> " + submitted);
        Running server = running.get(folder.getAbsolutePath());
        if (server == null || !server.process.isAlive()) {
            appendLog(folder, "[◯] Command recorded, but this server is not running. Start it before sending commands.");
            maybeStopService();
            return;
        }
        try {
            server.process.getOutputStream().write((submitted + "\n").getBytes(StandardCharsets.UTF_8));
            server.process.getOutputStream().flush();
        } catch (Exception error) {
            appendLog(folder, "[Console input error] " + safeMessage(error));
        }
    }

    private boolean shouldAutoRestart(Running server) {
        return getSharedPreferences("sr_editor", MODE_PRIVATE)
                .getBoolean(ServerRepository.autoRestartPreferenceKey(server.serverFolder), false);
    }

    private void scheduleRestart(Running server, int exitCode) {
        String key = server.serverFolder.getAbsolutePath();
        if (!shouldAutoRestart(server)) {
            persistServer(key, false);
            restartAttempts.remove(key);
            return;
        }
        if (System.currentTimeMillis() - server.startedAtMs > 10L * 60L * 1000L) {
            restartAttempts.remove(key);
        }
        int attempt = restartAttempts.merge(key, 1, Integer::sum);
        appendLog(server.serverFolder, "[◯] Unexpected exit (" + exitCode + "). Auto-restart attempt " + attempt + " in 4 seconds…");
        submitWork(() -> {
            try { Thread.sleep(4000); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); return; }
            if (intentionalStops.contains(key) || running.containsKey(key)) return;
            if (!getPersistedServers().contains(key)) return;
            if (!shouldAutoRestart(server)) {
                persistServer(key, false);
                restartAttempts.remove(key);
                updateNotification();
                return;
            }
            if (!server.serverFolder.isDirectory()) {
                persistServer(key, false);
                restartAttempts.remove(key);
                appendLog(server.serverFolder, "[◯] Auto-restart stopped because the server folder no longer exists.");
                updateNotification();
                return;
            }
            startInternal(server.serverFolder);
        });
    }

    private boolean hasScheduledRestart(String key) {
        // A scheduled retry is represented by a persisted active-server entry while
        // no process is currently in the map.
        return getPersistedServers().contains(key) && restartAttempts.containsKey(key);
    }

    private void persistServer(String path, boolean active) {
        android.content.SharedPreferences prefs = getSharedPreferences("sr_editor_runtime", MODE_PRIVATE);
        java.util.Set<String> saved = new java.util.HashSet<>(prefs.getStringSet("active_servers", java.util.Collections.emptySet()));
        if (active) saved.add(path); else saved.remove(path);
        prefs.edit().putStringSet("active_servers", saved).apply();
    }

    private java.util.Set<String> getPersistedServers() {
        return new java.util.HashSet<>(getSharedPreferences("sr_editor_runtime", MODE_PRIVATE)
                .getStringSet("active_servers", java.util.Collections.emptySet()));
    }

    public static boolean clearConsoleLog(Context context, File serverFolder) {
        if (context == null || serverFolder == null) return false;
        File logs = new File(new File(context.getDataDir(), "home"), "logs");
        File log = new File(logs, ServerRepository.logKey(serverFolder) + ".log");
        try {
            if (!logs.isDirectory() && !logs.mkdirs()) return false;
            synchronized (log.getAbsolutePath().intern()) {
                try (FileOutputStream output = new FileOutputStream(log, false)) { output.getFD().sync(); }
            }
            return true;
        } catch (Exception error) { return false; }
    }

    private void appendLog(File serverFolder, String line) {
        try {
            File logs = new File(new File(getDataDir(), "home"), "logs");
            if (!logs.isDirectory()) logs.mkdirs();
            File log = new File(logs, safeLogKey(serverFolder) + ".log");
            synchronized (log.getAbsolutePath().intern()) {
                if (log.isFile() && log.length() > 2_000_000) {
                    byte[] bytes = new byte[1_000_000];
                    try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(log, "r")) {
                        raf.seek(Math.max(0, raf.length() - bytes.length));
                        int read = raf.read(bytes);
                        try (FileOutputStream out = new FileOutputStream(log, false)) {
                            if (read > 0) out.write(bytes, 0, read);
                        }
                    }
                }
                try (FileOutputStream out = new FileOutputStream(log, true)) {
                    out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                }
            }
        } catch (Exception ignored) { }
    }

    private void updateRunningMarker(File folder, boolean value) {
        File marker = new File(new File(new File(getDataDir(), "home"), "logs"), safeLogKey(folder) + ".running");
        if (value) {
            try { marker.getParentFile().mkdirs(); marker.createNewFile(); } catch (Exception ignored) { }
        } else {
            //noinspection ResultOfMethodCallIgnored
            marker.delete();
        }
    }

    private String safeLogKey(File folder) { return ServerRepository.logKey(folder); }
    private static String safeMessage(Throwable error) { return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage(); }

    private void acquireWakeLock() {
        try { if (wakeLock != null && !wakeLock.isHeld()) wakeLock.acquire(); }
        catch (Exception ignored) { }
    }

    private void releaseWakeLockIfIdle() {
        if (running.isEmpty() && startingServers.isEmpty()) {
            try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); }
            catch (Exception ignored) { }
        }
    }

    private void submitWork(Runnable work) {
        pendingWork.incrementAndGet();
        workers.execute(() -> {
            try { work.run(); }
            finally {
                pendingWork.decrementAndGet();
                maybeStopService();
            }
        });
    }

    private void maybeStopService() {
        boolean retryPending = false;
        for (String path : getPersistedServers()) {
            if (restartAttempts.containsKey(path)) { retryPending = true; break; }
        }
        if (running.isEmpty() && startingServers.isEmpty() && pendingWork.get() == 0 && !retryPending) {
            releaseWakeLockIfIdle();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }

    private void updateNotification() {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification());
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pending = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        String title = running.size() + " Minecraft server(s) running";
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return builder.setSmallIcon(R.drawable.ic_stat_server)
                .setContentTitle("◯")
                .setContentText(title)
                .setContentIntent(pending)
                .setOngoing(!running.isEmpty())
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, getString(R.string.runtime_channel), NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        for (Running server : running.values()) {
            try { server.process.destroy(); } catch (Exception ignored) { }
        }
        running.clear();
        releaseWakeLockIfIdle();
        if (workers != null) workers.shutdownNow();
        super.onDestroy();
    }
}
