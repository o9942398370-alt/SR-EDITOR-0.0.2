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
import android.view.MotionEvent;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Arrays;
import java.util.Comparator;
import androidx.documentfile.provider.DocumentFile;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int PICK_SERVER_FOLDER = 101;
    private static final int PICK_BUILD_ZIP = 102;
    private static final int PICK_PACK = 103;
    private static final int PICK_PHONE_STORAGE = 104;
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
    private File privateFileDirectory;
    private DocumentFile phoneStorageRoot;
    private DocumentFile phoneStorageDirectory;
    private boolean browsingPhoneStorage = false;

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
        privateFileDirectory = repository.home();
        String savedTree = preferences.getString("phone_storage_tree_uri", null);
        if (savedTree != null) {
            try {
                Uri treeUri = Uri.parse(savedTree);
                phoneStorageRoot = DocumentFile.fromTreeUri(this, treeUri);
                phoneStorageDirectory = phoneStorageRoot;
            } catch (Exception ignored) { }
        }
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
        String[] labels = {"Servers", "Builds", "Packs", "Files", "Settings"};
        for (int i = 0; i < labels.length; i++) {
            final int tab = i;
            Button button = button(labels[i], true, false, v -> {
                selectedTab = tab;
                render();
            });
            button.setTextSize(10);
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
        if (repository == null || scroll == null) return;
        content = (LinearLayout) scroll.getChildAt(0);
        content.removeAllViews();
        switch (selectedTab) {
            case 1: renderBuilds(); break;
            case 2: renderPacks(); break;
            case 3: renderFiles(); break;
            case 4: renderSettings(); break;
            default: renderServers(); break;
        }
        View page = scroll.getChildAt(0);
        page.setAlpha(0f);
        page.setTranslationY(dp(8));
        page.animate().alpha(1f).translationY(0f).setDuration(190).start();
    }

    private void renderServers() {
        section("Servers");
        body("Independent Bedrock server processes, live console output and a separate auto-restart switch for each server.");
        addGap(8);
        addButton("Create server", true, v -> showCreateServerChoice());
        addGap(6);
        addButton("Import Bedrock server folder", false, v -> pickServerFolder());
        addGap(12);
        List<File> servers = repository.scanServers();
        if (servers.isEmpty()) {
            cardStart();
            addText("No servers imported", 16, WHITE, true);
            addText("Choose a complete Bedrock Dedicated Server folder containing bedrock_server or a valid start.sh. It is copied into secure app-private storage.", 13, MUTED, false);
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
        Switch autoRestart = new Switch(this);
        autoRestart.setText("Restart");
        autoRestart.setTextColor(MUTED);
        autoRestart.setTextSize(10);
        autoRestart.setContentDescription("Automatically restart this server after an unexpected shutdown");
        String restartKey = ServerRepository.autoRestartPreferenceKey(server);
        autoRestart.setChecked(preferences.getBoolean(restartKey, false));
        autoRestart.setOnCheckedChangeListener((control, checked) ->
                preferences.edit().putBoolean(restartKey, checked).apply());
        heading.addView(autoRestart);
        boolean running = isMarkedRunning(server);
        TextView stateChip = chip(running ? "Running" : "Stopped", running ? GREEN : BORDER);
        stateChip.setTag("status:" + server.getAbsolutePath());
        heading.addView(stateChip);
        currentParent().addView(heading);

        File runnableRoot = ServerRepository.findRunnableRoot(server, 6);
        boolean runnable = runnableRoot != null;
        String launchType = runnable ? launchType(runnableRoot) : "Configuration only · Bedrock executable not added";
        addText(launchType + " · " + (runnable ? runnableRoot.getAbsolutePath() : server.getAbsolutePath()), 11, MUTED, false);
        addGap(8);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button start = button("Start", true, false, v -> {
            ServerRuntimeService.startServer(this, server);
            Toast.makeText(this, "Starting " + server.getName(), Toast.LENGTH_SHORT).show();
            handler.postDelayed(this::render, 500);
        });
        start.setTag("button:start:" + server.getAbsolutePath());
        start.setEnabled(!running && runnable);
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
        log.setMaxLines(14);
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

        private void showCreateServerChoice() {
        new AlertDialog.Builder(this).setTitle("Create Bedrock server")
                .setItems(new String[]{"Automatic · safe defaults and free ports", "Professional · custom settings"},
                        (dialog, choice) -> {
                            if (choice == 0) showAutomaticServerDialog();
                            else showProfessionalServerDialog();
                        }).show();
    }

    private EditText formInput(String hint, String value, boolean numeric) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setTextColor(WHITE);
        input.setHintTextColor(MUTED);
        input.setTextSize(14);
        input.setHint(hint);
        input.setText(value);
        input.setPadding(dp(10), dp(6), dp(10), dp(6));
        input.setBackground(round(0xff080808, BORDER, 8));
        if (numeric) input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        return input;
    }

    private void addFormField(LinearLayout form, String label, View field) {
        TextView title = text(label, 12, MUTED, true);
        title.setPadding(0, dp(7), 0, dp(3));
        form.addView(title);
        form.addView(field, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
    }

    private Spinner formSpinner(String[] values, int selected) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selected);
        return spinner;
    }

    private CheckBox formCheck(String label, boolean checked) {
        CheckBox box = new CheckBox(this);
        box.setText(label);
        box.setTextColor(WHITE);
        box.setTextSize(13);
        box.setChecked(checked);
        return box;
    }

    private void saveCreatedServer(String name, int port, int portV6, int maxPlayers, String levelName,
                                   String mode, String difficulty, boolean cheats, boolean online,
                                   int viewDistance, int tickDistance, String permission, boolean texturePack) {
        try {
            File created = repository.createServer(name, port, portV6, maxPlayers, levelName,
                    mode, difficulty, cheats, online, viewDistance, tickDistance, permission, texturePack);
            toast("Server configuration created in private storage: " + created.getName());
            selectedTab = 0;
            privateFileDirectory = repository.home();
            render();
        } catch (Exception error) {
            new AlertDialog.Builder(this).setTitle("Could not create server")
                    .setMessage(error.getMessage()).setPositiveButton("OK", null).show();
        }
    }

    private void showAutomaticServerDialog() {
        EditText name = formInput("Server name", "Bedrock Server", false);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.addView(text("Uses an unused IPv4/IPv6 port pair and secure private app storage.", 12, MUTED, false));
        addFormField(form, "Server name", name);
        new AlertDialog.Builder(this).setTitle("Automatic server setup").setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Create", (dialog, which) -> {
                    try {
                        int[] ports = repository.nextAvailablePortPair();
                        saveCreatedServer(name.getText().toString().trim(), ports[0], ports[1],
                                10, "world", "survival", "normal", false, true,
                                12, 4, "member", false);
                    } catch (Exception error) { toast("Port selection failed: " + error.getMessage()); }
                }).show();
    }

    private void showProfessionalServerDialog() {
        try {
            int[] free = repository.nextAvailablePortPair();
            LinearLayout form = new LinearLayout(this);
            form.setOrientation(LinearLayout.VERTICAL);
            form.setPadding(dp(12), dp(4), dp(12), dp(8));
            EditText name = formInput("Server name", "Bedrock Server", false);
            EditText port = formInput("IPv4 UDP port", String.valueOf(free[0]), true);
            EditText portV6 = formInput("IPv6 UDP port", String.valueOf(free[1]), true);
            EditText maxPlayers = formInput("Max players", "10", true);
            EditText levelName = formInput("World folder name", "world", false);
            EditText viewDistance = formInput("View distance (5–32)", "12", true);
            EditText tickDistance = formInput("Tick distance (4–12)", "4", true);
            Spinner mode = formSpinner(new String[]{"survival", "creative", "adventure"}, 0);
            Spinner difficulty = formSpinner(new String[]{"peaceful", "easy", "normal", "hard"}, 2);
            Spinner permission = formSpinner(new String[]{"visitor", "member", "operator"}, 1);
            addFormField(form, "Server name", name);
            addFormField(form, "IPv4 port", port);
            addFormField(form, "IPv6 port", portV6);
            addFormField(form, "Max players", maxPlayers);
            addFormField(form, "World name", levelName);
            addFormField(form, "Game mode", mode);
            addFormField(form, "Difficulty", difficulty);
            addFormField(form, "Default player permission", permission);
            addFormField(form, "View distance", viewDistance);
            addFormField(form, "Tick distance", tickDistance);
            CheckBox cheats = formCheck("Allow cheats", false);
            CheckBox online = formCheck("Online authentication", true);
            CheckBox texture = formCheck("Require resource pack", false);
            form.addView(cheats); form.addView(online); form.addView(texture);
            ScrollView scroller = new ScrollView(this);
            scroller.addView(form);
            new AlertDialog.Builder(this).setTitle("Professional Bedrock settings").setView(scroller)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Create", (dialog, which) -> {
                        try {
                            saveCreatedServer(name.getText().toString().trim(),
                                    Integer.parseInt(port.getText().toString().trim()),
                                    Integer.parseInt(portV6.getText().toString().trim()),
                                    Integer.parseInt(maxPlayers.getText().toString().trim()),
                                    levelName.getText().toString().trim(),
                                    String.valueOf(mode.getSelectedItem()),
                                    String.valueOf(difficulty.getSelectedItem()),
                                    cheats.isChecked(), online.isChecked(),
                                    Integer.parseInt(viewDistance.getText().toString().trim()),
                                    Integer.parseInt(tickDistance.getText().toString().trim()),
                                    String.valueOf(permission.getSelectedItem()), texture.isChecked());
                        } catch (Exception error) {
                            new AlertDialog.Builder(this).setTitle("Invalid server settings")
                                    .setMessage(error.getMessage()).setPositiveButton("OK", null).show();
                        }
                    }).show();
        } catch (Exception error) {
            toast("Could not find free ports: " + error.getMessage());
        }
    }

    private void renderBuilds() {
        section("Builds");
        body("Import a complete Linux Bedrock Dedicated Server ZIP. Existing worlds in other server folders are not overwritten.");
        addGap(8);
        addButton("Import Bedrock server ZIP", true, v -> pickArchive(PICK_BUILD_ZIP));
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

        private void renderFiles() {
        section("File manager");
        body("Private storage is the safe default for servers, worlds and runtime files. Phone storage is accessible only in folders you explicitly grant through Android's folder picker.");
        addGap(8);
        LinearLayout modes = new LinearLayout(this);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        modes.addView(button("Private app storage", !browsingPhoneStorage, false, v -> {
            browsingPhoneStorage = false;
            privateFileDirectory = repository.home();
            render();
        }), new LinearLayout.LayoutParams(0, dp(42), 1f));
        modes.addView(button("Phone storage", browsingPhoneStorage, false, v -> {
            if (phoneStorageRoot == null) pickPhoneStorage();
            else { browsingPhoneStorage = true; phoneStorageDirectory = phoneStorageRoot; render(); }
        }), new LinearLayout.LayoutParams(0, dp(42), 1f));
        currentParent().addView(modes);
        addGap(8);
        cardStart();
        if (browsingPhoneStorage) {
            addText(phoneStorageDirectory == null ? "Choose a phone folder" : String.valueOf(phoneStorageDirectory.getName()), 14, WHITE, true);
            addText("Android controls which shared folders can be granted. Other apps' private /data/data folders are not accessible without root.", 11, MUTED, false);
            addButton("Choose another phone folder", false, v -> pickPhoneStorage());
            if (phoneStorageDirectory != null && phoneStorageRoot != null && !phoneStorageDirectory.getUri().equals(phoneStorageRoot.getUri())) {
                addButton("Up", false, v -> {
                    DocumentFile parent = phoneStorageDirectory.getParentFile();
                    if (parent != null) { phoneStorageDirectory = parent; render(); }
                    else { phoneStorageDirectory = phoneStorageRoot; render(); }
                });
            }
            addButton("Create folder here", true, v -> createExternalFolder());
            cardEnd();
            renderExternalEntries();
        } else {
            addText("Private app storage", 14, WHITE, true);
            addText(privateFileDirectory.getAbsolutePath(), 11, MUTED, false);
            addText("This is inside the app's own data directory. New servers are created here automatically.", 11, MUTED, false);
            if (!privateFileDirectory.equals(repository.home())) {
                addButton("Up", false, v -> {
                    File parent = privateFileDirectory.getParentFile();
                    if (parent != null && (parent.equals(repository.home()) ||
                            parent.getAbsolutePath().startsWith(repository.home().getAbsolutePath() + File.separator))) {
                        privateFileDirectory = parent; render();
                    } else { privateFileDirectory = repository.home(); render(); }
                });
            }
            addButton("Create folder here", true, v -> createPrivateFolder());
            cardEnd();
            renderPrivateEntries();
        }
    }

    private void pickPhoneStorage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_PHONE_STORAGE);
    }

    private void renderPrivateEntries() {
        File[] entries = privateFileDirectory.listFiles();
        if (entries == null || entries.length == 0) {
            cardStart(); addText("This folder is empty", 13, MUTED, false); cardEnd(); return;
        }
        Arrays.sort(entries, Comparator.comparing((File file) -> !file.isDirectory())
                .thenComparing(file -> file.getName().toLowerCase(java.util.Locale.ROOT)));
        for (File entry : entries) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = text((entry.isDirectory() ? "▰  " : "▤  ") + entry.getName(), 12, WHITE, true);
            row.addView(label, new LinearLayout.LayoutParams(0, dp(42), 1f));
            row.addView(button("⋯", false, false, v -> showPrivateFileActions(entry)),
                    new LinearLayout.LayoutParams(dp(48), dp(38)));
            if (entry.isDirectory()) label.setOnClickListener(v -> {
                privateFileDirectory = entry;
                render();
            });
            else label.setOnClickListener(v -> showPrivateFileActions(entry));
            cardStart(); currentParent().addView(row); cardEnd();
        }
    }

    private void renderExternalEntries() {
        if (phoneStorageDirectory == null) return;
        DocumentFile[] entries = phoneStorageDirectory.listFiles();
        if (entries == null || entries.length == 0) {
            cardStart(); addText("This phone folder is empty or not readable", 13, MUTED, false); cardEnd(); return;
        }
        Arrays.sort(entries, Comparator.comparing((DocumentFile file) -> !file.isDirectory())
                .thenComparing(file -> String.valueOf(file.getName()).toLowerCase(java.util.Locale.ROOT)));
        for (DocumentFile entry : entries) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = text((entry.isDirectory() ? "▰  " : "▤  ") + entry.getName(), 12, WHITE, true);
            row.addView(label, new LinearLayout.LayoutParams(0, dp(42), 1f));
            row.addView(button("⋯", false, false, v -> showExternalFileActions(entry)),
                    new LinearLayout.LayoutParams(dp(48), dp(38)));
            label.setOnClickListener(v -> {
                if (entry.isDirectory()) { phoneStorageDirectory = entry; render(); }
                else showExternalFileActions(entry);
            });
            cardStart(); currentParent().addView(row); cardEnd();
        }
    }

    private void createPrivateFolder() {
        EditText name = formInput("Folder name", "", false);
        new AlertDialog.Builder(this).setTitle("Create private folder").setView(name)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Create", (d, w) -> {
                    String safe = ServerRepository.safeName(name.getText().toString(), "NewFolder");
                    File folder = new File(privateFileDirectory, safe);
                    if (!folder.mkdirs()) toast("Could not create folder.");
                    render();
                }).show();
    }

    private void createExternalFolder() {
        if (phoneStorageDirectory == null) return;
        EditText name = formInput("Folder name", "", false);
        new AlertDialog.Builder(this).setTitle("Create phone folder").setView(name)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Create", (d, w) -> {
                    String safe = ServerRepository.safeName(name.getText().toString(), "NewFolder");
                    if (phoneStorageDirectory.createDirectory(safe) == null) toast("Folder creation was blocked by the storage provider.");
                    render();
                }).show();
    }

    private void showPrivateFileActions(File item) {
        String[] actions = item.isDirectory() ? new String[]{"Open", "Rename", "Delete"} : new String[]{"Rename", "Delete"};
        new AlertDialog.Builder(this).setTitle(item.getName()).setItems(actions, (d, which) -> {
            String action = actions[which];
            if ("Open".equals(action)) { privateFileDirectory = item; render(); }
            else if ("Rename".equals(action)) renamePrivateFile(item);
            else if ("Delete".equals(action)) new AlertDialog.Builder(this).setTitle("Delete item?")
                    .setMessage("This permanently deletes " + item.getName() + " from the app-private folder.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Delete", (x, y) -> {
                        ServerRepository.deleteRecursively(item); render();
                    }).show();
        }).show();
    }

    private void renamePrivateFile(File item) {
        EditText name = formInput("New name", item.getName(), false);
        new AlertDialog.Builder(this).setTitle("Rename").setView(name)
                .setNegativeButton("Cancel", null).setPositiveButton("Save", (d, w) -> {
                    String safe = ServerRepository.safeName(name.getText().toString(), item.getName());
                    File target = new File(item.getParentFile(), safe);
                    if (target.exists() || !item.renameTo(target)) toast("Could not rename this item.");
                    render();
                }).show();
    }

    private void showExternalFileActions(DocumentFile item) {
        String[] actions = item.isDirectory()
                ? new String[]{"Open", "Rename", "Delete"}
                : new String[]{"Copy into private storage", "Rename", "Delete"};
        new AlertDialog.Builder(this).setTitle(item.getName()).setItems(actions, (d, which) -> {
            String action = actions[which];
            if ("Open".equals(action)) { phoneStorageDirectory = item; render(); }
            else if ("Copy into private storage".equals(action)) copyExternalFileToPrivate(item);
            else if ("Rename".equals(action)) {
                EditText name = formInput("New name", item.getName(), false);
                new AlertDialog.Builder(this).setTitle("Rename phone item").setView(name)
                        .setNegativeButton("Cancel", null).setPositiveButton("Save", (x, y) -> {
                            if (!item.renameTo(ServerRepository.safeName(name.getText().toString(), item.getName())))
                                toast("The storage provider refused the rename.");
                            render();
                        }).show();
            } else new AlertDialog.Builder(this).setTitle("Delete phone item?")
                    .setMessage("Delete " + item.getName() + "? Android may restrict deletion for some folders.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Delete", (x, y) -> {
                        if (!item.delete()) toast("The storage provider refused the delete.");
                        render();
                    }).show();
        }).show();
    }

    private void copyExternalFileToPrivate(DocumentFile source) {
        io.execute(() -> {
            try {
                File imports = new File(repository.home(), "imports");
                if (!imports.isDirectory() && !imports.mkdirs()) throw new IOException("Could not create private imports folder.");
                File target = new File(imports, ServerRepository.safeName(source.getName(), "imported-file"));
                int suffix = 2;
                while (target.exists()) target = new File(imports, ServerRepository.safeName(source.getName(), "file") + "." + suffix++);
                final File finalTarget = target;
                try (java.io.InputStream input = getContentResolver().openInputStream(source.getUri());
                     FileOutputStream output = new FileOutputStream(finalTarget)) {
                    if (input == null) throw new IOException("Could not read the selected phone file.");
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                    output.getFD().sync();
                }
                runOnUiThread(() -> toast("Copied to private storage: " + finalTarget.getName()));
            } catch (Exception error) {
                runOnUiThread(() -> toast("Copy failed: " + error.getMessage()));
            }
        });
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
        File marker = new File(repository.home(), "runtime-v0.0.4.ready");
        addText(marker.isFile() ? "Installed" : "Included in APK · installs on first Start", 15, marker.isFile() ? GREEN : ORANGE, true);
        addText("The Bedrock ARM64 runtime and Box64 are bundled inside this APK. They are extracted once into private storage and checksum-verified. First launch works offline; no runtime download is used.", 12, MUTED, false);
        addButton("Install / repair runtime", true, v -> installRuntimeNow());
        cardEnd();

        addGap(8);
        cardStart();
        addText("Startup", 14, MUTED, true);
        Switch autoStart = toggle("Start all imported servers when the app opens", "auto_start_all", false);
        currentParent().addView(autoStart);
        addText("Use the Restart switch beside each server name to enable unlimited automatic restarts for that server. Manual Stop never triggers a restart.", 12, MUTED, false);
        cardEnd();

        addGap(8);
        cardStart();
        addText("About", 14, MUTED, true);
        addText("◯ " + BuildConfig.VERSION_NAME + " · ARM64", 16, WHITE, true);
        addText("Bedrock Dedicated Server · Box64 x86_64 support · Private files · Independent consoles", 12, MUTED, false);
        cardEnd();
    }

    private void installRuntimeNow() {
        ProgressDialog dialog = new ProgressDialog(this);
        dialog.setTitle("Linux runtime");
        dialog.setMessage("Preparing bundled offline runtime…");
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
                    new AlertDialog.Builder(this).setTitle("Runtime installation failed")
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
        if (requestCode == PICK_PHONE_STORAGE) {
            try {
                getContentResolver().takePersistableUriPermission(uri, data.getFlags()
                        & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
                phoneStorageRoot = DocumentFile.fromTreeUri(this, uri);
                phoneStorageDirectory = phoneStorageRoot;
                browsingPhoneStorage = true;
                preferences.edit().putString("phone_storage_tree_uri", uri.toString()).apply();
                render();
            } catch (Exception error) { toast("Could not open this phone folder: " + error.getMessage()); }
            return;
        }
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
        return "Bedrock server files missing";
    }

    private boolean isMarkedRunning(File server) {
        File marker = new File(repository.logsDirectory(), ServerRepository.logKey(server) + ".running");
        return marker.isFile();
    }

    private String readLog(File server) {
        File log = new File(repository.logsDirectory(), ServerRepository.logKey(server) + ".log");
        if (!log.isFile()) return "Waiting for server output…";
        try (FileInputStream in = new FileInputStream(log)) {
            long skip = Math.max(0, log.length() - 24_000);
            in.skip(skip);
            byte[] bytes = new byte[(int) Math.min(24_000, log.length())];
            int count = in.read(bytes);
            if (count <= 0) return "Waiting for server output…";
            String[] lines = new String(bytes, 0, count, StandardCharsets.UTF_8).split("\\R");
            int first = Math.max(0, lines.length - 14);
            StringBuilder latest = new StringBuilder();
            for (int i = first; i < lines.length; i++) {
                if (latest.length() > 0) latest.append('\n');
                latest.append(lines[i]);
            }
            return latest.toString();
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
        button.setOnTouchListener((view, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(0.965f).scaleY(0.965f).setDuration(75).start();
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1f).scaleY(1f).setDuration(115).start();
            }
            return false;
        });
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
