package dev.servers.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int PICK_SERVER_FOLDER = 101;
    private static final int PICK_BUILD_ZIP = 102;
    private static final int PICK_PACK = 103;
    private static final int BLACK = Color.BLACK;
    private static final int WHITE = Color.WHITE;
    private static final int CARD = 0xff121212;
    private static final int BORDER = 0xff2c2c2c;
    private static final int MUTED = 0xff9a9a9a;
    private static final int GREEN = 0xff2e7d32;
    private static final int ORANGE = 0xffb26a00;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Runnable logRefresh = new Runnable() {
        @Override public void run() {
            refreshVisibleLogs();
            handler.postDelayed(this, 1200);
        }
    };

    private LinearLayout root;
    private LinearLayout content;
    private ScrollView scroll;
    private ServerRepository repository;
    private SharedPreferences preferences;
    private int selectedTab = 0;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BLACK);
        getWindow().setNavigationBarColor(BLACK);
        getWindow().getDecorView().setSystemUiVisibility(0);
        try {
            repository = new ServerRepository(this);
        } catch (IOException error) {
            Toast.makeText(this, "Storage could not be initialized: " + error.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        preferences = getSharedPreferences("sr_editor", MODE_PRIVATE);
        buildFrame();
        render();
        requestNotificationPermissionIfNeeded();
        if (preferences.getBoolean("auto_start_all", false)) {
            handler.postDelayed(() -> {
                for (File server : repository.scanServers()) ServerRuntimeService.startServer(this, server);
            }, 800);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        render();
        refreshVisibleLogs();
        handler.removeCallbacks(logRefresh);
        handler.post(logRefresh);
    }

    @Override protected void onPause() {
        handler.removeCallbacks(logRefresh);
        super.onPause();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(logRefresh);
        io.shutdown();
        super.onDestroy();
    }


    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 240);
        }
    }

    private void buildFrame() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BLACK);
        root.setPadding(dp(15), dp(12), dp(15), dp(10));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("◯", 22, WHITE, true);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(chip("Bedrock", BORDER));
        root.addView(header);

        TextView subtitle = text("Minecraft server manager", 12, MUTED, false);
        subtitle.setPadding(0, dp(4), 0, dp(13));
        root.addView(subtitle);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = {"Servers", "Builds", "Packs", "Settings"};
        for (int i = 0; i < labels.length; i++) {
            final int tab = i;
            Button button = button(labels[i], true, false, v -> {
                selectedTab = tab;
                render();
            });
            button.setTextSize(12);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            lp.setMargins(0, 0, dp(5), 0);
            tabs.addView(button, lp);
        }
        root.addView(tabs);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(14), 0, dp(8));
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private void render() {
        if (repository == null || content == null) return;
        content.removeAllViews();
        switch (selectedTab) {
            case 1: renderBuilds(); break;
            case 2: renderPacks(); break;
            case 3: renderSettings(); break;
            default: renderServers(); break;
        }
    }

    private void renderServers() {
        section("Servers");
        body("Each server gets its own process, Start/Stop controls and a separate live console. Supported entry points: start.sh, Bedrock bedrock_server and Java .jar.");
        addGap(8);
        addButton("Import server folder", true, v -> pickServerFolder());
        addGap(12);
        List<File> servers = repository.scanServers();
        if (servers.isEmpty()) {
            cardStart();
            addText("No servers imported", 16, WHITE, true);
            addText("Choose a folder that contains start.sh, bedrock_server or a server .jar. The app copies it into its private servers folder.", 13, MUTED, false);
            cardEnd();
            return;
        }
        for (File server : servers) serverCard(server);
    }

    private void serverCard(File server) {
        cardStart();
        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(server.getName(), 16, WHITE, true);
        heading.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        boolean running = isMarkedRunning(server);
        TextView stateChip = chip(running ? "Running" : "Stopped", running ? GREEN : BORDER);
        stateChip.setTag("status:" + server.getAbsolutePath());
        heading.addView(stateChip);
        currentParent().addView(heading);

        File runnableRoot = ServerRepository.findRunnableRoot(server, 6);
        String launchType = runnableRoot == null ? "Unknown" : launchType(runnableRoot);
        addText(launchType + " · " + (runnableRoot == null ? "No launch file" : runnableRoot.getAbsolutePath()), 11, MUTED, false);
        addGap(8);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button start = button("Start", true, false, v -> {
            ServerRuntimeService.startServer(this, server);
            Toast.makeText(this, "Starting " + server.getName(), Toast.LENGTH_SHORT).show();
            handler.postDelayed(this::render, 500);
        });
        start.setTag("button:start:" + server.getAbsolutePath());
        start.setEnabled(!running);
        Button stop = button("Stop", true, false, v -> {
            ServerRuntimeService.stopServer(this, server);
            handler.postDelayed(this::render, 400);
        });
        stop.setTag("button:stop:" + server.getAbsolutePath());
        stop.setEnabled(running);
        Button restart = button("Restart", true, false, v -> {
            ServerRuntimeService.restartServer(this, server);
            handler.postDelayed(this::render, 600);
        });
        restart.setTag("button:restart:" + server.getAbsolutePath());
        restart.setEnabled(running);
        Button remove = button("Remove", false, false, v -> confirmRemove(server));
        LinearLayout.LayoutParams quarter = new LinearLayout.LayoutParams(0, dp(40), 1f);
        quarter.setMargins(0, 0, dp(5), 0);
        actions.addView(start, quarter);
        LinearLayout.LayoutParams quarter2 = new LinearLayout.LayoutParams(0, dp(40), 1f);
        quarter2.setMargins(0, 0, dp(5), 0);
        actions.addView(stop, quarter2);
        LinearLayout.LayoutParams quarter3 = new LinearLayout.LayoutParams(0, dp(40), 1f);
        quarter3.setMargins(0, 0, dp(5), 0);
        actions.addView(restart, quarter3);
        actions.addView(remove, new LinearLayout.LayoutParams(0, dp(40), 0.9f));
        currentParent().addView(actions);

        addGap(8);
        addText("Server console · submitted commands appear below", 12, MUTED, true);
        TextView log = new TextView(this);
        log.setTag("log:" + server.getAbsolutePath());
        log.setTextColor(0xffd5d5d5);
        log.setTextSize(10);
        log.setTypeface(Typeface.MONOSPACE);
        log.setPadding(dp(10), dp(8), dp(10), dp(8));
        log.setBackground(round(0xff080808, BORDER, 10));
        log.setText(readLog(server));
        log.setMaxLines(9);
        log.setVerticalScrollBarEnabled(true);
        currentParent().addView(log, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(155)));

        LinearLayout terminal = new LinearLayout(this);
        terminal.setOrientation(LinearLayout.HORIZONTAL);
        terminal.setGravity(Gravity.CENTER_VERTICAL);
        EditText command = new EditText(this);
        command.setSingleLine(true);
        command.setTextColor(WHITE);
        command.setHintTextColor(MUTED);
        command.setTextSize(12);
        command.setHint("Enter server console command…");
        command.setImeOptions(EditorInfo.IME_ACTION_SEND);
        command.setBackground(round(0xff080808, BORDER, 9));
        command.setPadding(dp(10), 0, dp(10), 0);
        terminal.addView(command, new LinearLayout.LayoutParams(0, dp(42), 1f));
        Button send = button("Send", true, false, v -> sendConsoleCommand(server, command));
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(dp(78), dp(42));
        sendLp.setMargins(dp(6), 0, 0, 0);
        terminal.addView(send, sendLp);
        command.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) { sendConsoleCommand(server, command); return true; }
            return false;
        });
        currentParent().addView(terminal);
        cardEnd();
    }

    private void sendConsoleCommand(File server, EditText input) {
        String line = input.getText().toString().trim();
        if (line.isEmpty()) return;
        ServerRuntimeService.sendCommand(this, server, line);
        input.setText("");
        hideKeyboard(input);
    }

    private void renderBuilds() {
        section("Builds");
        body("Import a Linux Bedrock server ZIP. It is extracted safely and added to Servers without overwriting your existing worlds.");
        addGap(8);
        addButton("Import server build ZIP", true, v -> pickArchive(PICK_BUILD_ZIP));
        addGap(10);
        for (File server : repository.scanServers()) {
            cardStart();
            addText(server.getName(), 15, WHITE, true);
            addText(launchType(ServerRepository.findRunnableRoot(server, 6)), 12, MUTED, false);
            cardEnd();
        }
    }

    private void renderPacks() {
        section("Bedrock packs");
        body("Import .mcpack archives, then install them into a selected Bedrock server. Resource and behavior pack lists are updated for the world's configured level-name.");
        addGap(8);
        addButton("Import .mcpack", true, v -> pickArchive(PICK_PACK));
        addGap(10);
        File[] packs = repository.packsDirectory().listFiles(File::isDirectory);
        if (packs == null || packs.length == 0) {
            cardStart();
            addText("No packs imported", 15, WHITE, true);
            addText("Only packs containing a valid manifest.json are accepted.", 12, MUTED, false);
            cardEnd();
            return;
        }
        for (File pack : packs) {
            cardStart();
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView packName = text(pack.getName(), 14, WHITE, true);
            row.addView(packName, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(button("Install", true, false, v -> chooseServerForPack(pack)), new LinearLayout.LayoutParams(dp(86), dp(40)));
            currentParent().addView(row);
            cardEnd();
        }
    }

    private void renderSettings() {
        section("Settings");
        cardStart();
        addText("Private app storage", 14, MUTED, true);
        addText(repository.home().getAbsolutePath(), 12, WHITE, false);
        addText("Server folders, logs and the Linux runtime stay inside this app. No Termux package, permission or intent is used when the server starts.", 12, MUTED, false);
        cardEnd();

        addGap(8);
        cardStart();
        addText("Linux runtime", 14, MUTED, true);
        File marker = new File(repository.home(), "runtime-v0.0.2.ready");
        addText(marker.isFile() ? "Installed" : "Included in APK · installs on first Start", 15, marker.isFile() ? GREEN : ORANGE, true);
        addText("Ubuntu ARM64, Java 21 and Box64 are included inside this APK. The app extracts them into private storage on first Start and verifies the built-in SHA-256 checksum. No public runtime download is used.", 12, MUTED, false);
        addButton("Install / repair runtime", true, v -> installRuntimeNow());
        cardEnd();

        addGap(8);
        cardStart();
        addText("Startup", 14, MUTED, true);
        Switch autoStart = toggle("Start all imported servers when the app opens", "auto_start_all", false);
        currentParent().addView(autoStart);
        Switch autoRestart = toggle("Restart a server if it exits unexpectedly", "auto_restart", false);
        currentParent().addView(autoRestart);
        addText("Auto-restart is limited to five consecutive attempts for each server. A manual Stop does not trigger a restart.", 12, MUTED, false);
        cardEnd();

        addGap(8);
        cardStart();
        addText("About", 14, MUTED, true);
        addText("◯ " + BuildConfig.VERSION_NAME + " · ARM64", 16, WHITE, true);
        addText("Bedrock and Java Linux servers · Box64 x86_64 support · Independent server consoles", 12, MUTED, false);
        cardEnd();
    }

    private void installRuntimeNow() {
        ProgressDialog dialog = new ProgressDialog(this);
        dialog.setTitle("Linux runtime");
        dialog.setMessage("Preparing download…");
        dialog.setCancelable(false);
        dialog.show();
        io.execute(() -> {
            try {
                RuntimeInstaller.ensureInstalled(this, stage -> runOnUiThread(() -> dialog.setMessage(stage)));
                runOnUiThread(() -> {
                    dialog.dismiss();
                    Toast.makeText(this, "Linux runtime is ready.", Toast.LENGTH_LONG).show();
                    render();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    dialog.dismiss();
                    new AlertDialog.Builder(this).setTitle("Runtime download failed")
                            .setMessage(error.getMessage()).setPositiveButton("OK", null).show();
                });
            }
        });
    }

    private Switch toggle(String label, String key, boolean fallback) {
        Switch control = new Switch(this);
        control.setText(label);
        control.setTextColor(WHITE);
        control.setTextSize(13);
        control.setPadding(0, dp(8), 0, dp(8));
        control.setChecked(preferences.getBoolean(key, fallback));
        control.setOnCheckedChangeListener((button, checked) -> preferences.edit().putBoolean(key, checked).apply());
        return control;
    }

    private void chooseServerForPack(File pack) {
        List<File> servers = repository.scanServers();
        if (servers.isEmpty()) { toast("Import a Bedrock server first."); return; }
        String[] names = new String[servers.size()];
        for (int i = 0; i < servers.size(); i++) names[i] = servers.get(i).getName();
        new AlertDialog.Builder(this).setTitle("Install pack into which server?")
                .setItems(names, (dialog, index) -> io.execute(() -> {
                    try {
                        String message = PackInstaller.install(pack, servers.get(index));
                        runOnUiThread(() -> toast(message));
                    } catch (Exception error) {
                        runOnUiThread(() -> toast("Pack install failed: " + error.getMessage()));
                    }
                })).show();
    }

    private void confirmRemove(File server) {
        if (isMarkedRunning(server)) {
            toast("Stop this server before removing it.");
            return;
        }
        new AlertDialog.Builder(this).setTitle("Remove server?")
                .setMessage("This deletes the app's imported copy of " + server.getName() + ". It does not delete any original folder you imported from.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove", (dialog, which) -> {
                    if (isMarkedRunning(server)) {
                        toast("Stop this server before removing it.");
                        return;
                    }
                    io.execute(() -> {
                        ServerRepository.deleteRecursively(server);
                        runOnUiThread(() -> { toast("Server removed"); render(); });
                    });
                }).show();
    }

    private void pickServerFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_SERVER_FOLDER);
    }

    private void pickArchive(int requestCode) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, requestCode);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(uri, data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
        } catch (SecurityException ignored) { }
        ProgressDialog dialog = new ProgressDialog(this);
        dialog.setMessage("Importing files…");
        dialog.setCancelable(false);
        dialog.show();
        io.execute(() -> {
            try {
                File imported;
                if (requestCode == PICK_SERVER_FOLDER) {
                    imported = repository.importServerFolder(uri);
                } else {
                    String name = documentName(uri, requestCode == PICK_BUILD_ZIP ? "BedrockBuild" : "BedrockPack");
                    if (requestCode == PICK_BUILD_ZIP) {
                        if (!name.toLowerCase().endsWith(".zip")) throw new IOException("Choose a .zip server build");
                        imported = repository.importBuildZip(uri, name.substring(0, name.length() - 4));
                    } else if (requestCode == PICK_PACK) {
                        int dot = name.lastIndexOf('.');
                        if (dot > 0) name = name.substring(0, dot);
                        imported = repository.importPack(uri, name);
                    } else return;
                }
                File result = imported;
                runOnUiThread(() -> {
                    dialog.dismiss();
                    Toast.makeText(this, "Imported " + result.getName(), Toast.LENGTH_SHORT).show();
                    selectedTab = requestCode == PICK_PACK ? 2 : 0;
                    render();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    dialog.dismiss();
                    new AlertDialog.Builder(this).setTitle("Import failed").setMessage(error.getMessage()).setPositiveButton("OK", null).show();
                });
            }
        });
    }

    private String documentName(Uri uri, String fallback) {
        String result = fallback;
        android.database.Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, null, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (index >= 0) result = cursor.getString(index);
            }
        } catch (Exception ignored) { }
        finally { if (cursor != null) cursor.close(); }
        return result == null ? fallback : result;
    }

    private String launchType(File root) {
        if (root == null) return "Unknown";
        if (new File(root, "start.sh").isFile()) return "Custom Linux start.sh";
        File bedrock = new File(root, "bedrock_server");
        if (bedrock.isFile()) return "Bedrock Dedicated Server · Box64 / ARM64";
        File[] jars = root.listFiles((dir, name) -> name.toLowerCase().endsWith(".jar"));
        if (jars != null && jars.length > 0) return "Java server · OpenJDK 21";
        return "Unknown";
    }

    private boolean isMarkedRunning(File server) {
        File marker = new File(repository.logsDirectory(), ServerRepository.logKey(server) + ".running");
        return marker.isFile();
    }

    private String readLog(File server) {
        File log = new File(repository.logsDirectory(), ServerRepository.logKey(server) + ".log");
        if (!log.isFile()) return "Waiting for server output…";
        try (FileInputStream in = new FileInputStream(log)) {
            long skip = Math.max(0, log.length() - 12_000);
            in.skip(skip);
            byte[] bytes = new byte[(int) Math.min(12_000, log.length())];
            int count = in.read(bytes);
            return count <= 0 ? "Waiting for server output…" : new String(bytes, 0, count, StandardCharsets.UTF_8);
        } catch (Exception ignored) { return "Could not read console log."; }
    }

    private void refreshVisibleLogs() {
        if (content == null || selectedTab != 0) return;
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            if (child instanceof ScrollView) continue;
            if (child instanceof LinearLayout) refreshLogsInside((ViewGroup) child);
        }
    }

    private void refreshLogsInside(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof TextView && child.getTag() instanceof String) {
                String tag = (String) child.getTag();
                if (tag.startsWith("log:")) {
                    String path = tag.substring(4);
                    ((TextView) child).setText(readLog(new File(path)));
                } else if (tag.startsWith("status:")) {
                    File server = new File(tag.substring(7));
                    boolean running = isMarkedRunning(server);
                    TextView state = (TextView) child;
                    state.setText(running ? "Running" : "Stopped");
                    state.setBackground(round(running ? GREEN : BORDER, running ? GREEN : BORDER, 20));
                } else if (tag.startsWith("button:")) {
                    String[] parts = tag.split(":", 3);
                    if (parts.length == 3) {
                        boolean running = isMarkedRunning(new File(parts[2]));
                        if ("start".equals(parts[1])) child.setEnabled(!running);
                        else if ("stop".equals(parts[1]) || "restart".equals(parts[1])) child.setEnabled(running);
                    }
                }
            } else if (child instanceof ViewGroup) refreshLogsInside((ViewGroup) child);
        }
    }

    private LinearLayout currentParent() { return content; }
    private void section(String title) { addText(title, 18, WHITE, true); addGap(3); }
    private void body(String value) { addText(value, 12, MUTED, false); }
    private void addText(String value, int size, int color, boolean bold) { TextView v = text(value, size, color, bold); v.setPadding(0, dp(3), 0, dp(3)); currentParent().addView(v); }
    private void addGap(int height) { View gap = new View(this); currentParent().addView(gap, new LinearLayout.LayoutParams(1, dp(height))); }
    private void cardStart() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(round(CARD, BORDER, 13));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        currentParent().addView(card, lp);
        content = card;
    }
    private void cardEnd() { content = (LinearLayout) scroll.getChildAt(0); }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private TextView chip(String value, int color) {
        TextView view = text(value, 11, WHITE, true);
        view.setPadding(dp(10), dp(5), dp(10), dp(5));
        view.setBackground(round(color, color, 20));
        return view;
    }

    private Button button(String label, boolean filled, boolean unused, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(13);
        button.setTextColor(WHITE);
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setBackground(round(filled ? 0xff292929 : 0xff111111, filled ? 0xff353535 : BORDER, 10));
        button.setOnClickListener(listener);
        return button;
    }

    private void addButton(String label, boolean filled, View.OnClickListener listener) {
        Button button = button(label, filled, false, listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        currentParent().addView(button, lp);
    }

    private GradientDrawable round(int color, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private int dp(float value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
    private void hideKeyboard(View view) {
        Object service = getSystemService(INPUT_METHOD_SERVICE);
        if (service instanceof android.view.inputmethod.InputMethodManager) {
            ((android.view.inputmethod.InputMethodManager) service).hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }
}
