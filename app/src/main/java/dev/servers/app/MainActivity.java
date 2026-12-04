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
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.os.Build;
import android.os.Environment;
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
import java.util.Locale;
import androidx.documentfile.provider.DocumentFile;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int PICK_SERVER_FOLDER = 101;
    private static final int PICK_BUILD_ZIP = 102;
    private static final int PICK_PACK = 103;
    private static final int PICK_PHONE_STORAGE = 104;
    private static final int PICK_SERVER_ATTACH = 105;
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
    private File attachTargetServerFolder;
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
        applyLanguageDirection();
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
        applyLanguageDirection();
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


    private Locale getPhoneLocale() {
        android.os.LocaleList locales = getResources().getConfiguration().getLocales();
        if (locales != null && !locales.isEmpty()) return locales.get(0);
        return Locale.getDefault();
    }

    private String getDeviceLanguage() {
        if (preferences != null) {
            String selected = preferences.getString("language", "");
            if (AppLocalizer.isSupported(selected)) return selected.toLowerCase(Locale.ROOT);
        }
        String language = getPhoneLocale().getLanguage().toLowerCase(Locale.ROOT);
        return AppLocalizer.isSupported(language) ? language : "en";
    }

    private boolean isPersian() {
        return "fa".equals(getDeviceLanguage());
    }

    private boolean isRightToLeftLanguage() {
        String language = getDeviceLanguage();
        return "fa".equals(language) || "ar".equals(language) || "ur".equals(language);
    }

    private String getPhoneLanguageLabel() {
        Locale locale = getPhoneLocale();
        String name = locale.getDisplayLanguage(locale);
        if (name == null || name.trim().isEmpty()) name = locale.getLanguage();
        return name + " (" + locale.getLanguage().toUpperCase(Locale.ROOT) + ")";
    }

    private String getAppLanguageLabel() {
        String code = getDeviceLanguage();
        Locale locale = new Locale(code);
        String name = locale.getDisplayLanguage(locale);
        if (name == null || name.trim().isEmpty()) name = code;
        return name + " (" + code.toUpperCase(Locale.ROOT) + ")";
    }

    private void showLanguagePicker() {
        String[] codes = AppLocalizer.supportedLanguages();
        String[] labels = new String[codes.length + 1];
        labels[0] = tr("Use system language") + " · " + getPhoneLanguageLabel();
        for (int i = 0; i < codes.length; i++) {
            Locale locale = new Locale(codes[i]);
            String nativeName = locale.getDisplayLanguage(locale);
            labels[i + 1] = (nativeName == null || nativeName.trim().isEmpty() ? codes[i] : nativeName)
                    + " (" + codes[i].toUpperCase(Locale.ROOT) + ")";
        }
        new AlertDialog.Builder(this).setTitle(tr("Language"))
                .setItems(labels, (dialog, selected) -> {
                    if (selected == 0) setLanguage(null);
                    else setLanguage(codes[selected - 1]);
                }).show();
    }

    private String tr(String value) {
        if (value == null) return null;
        String language = getDeviceLanguage();
        if ("fa".equals(language)) return trPersian(value);
        return AppLocalizer.translate(language, value);
    }

    private String trPersian(String value) {
        if (value == null) return value;
        if (value.startsWith("Starting ")) return "در حال شروع " + value.substring("Starting ".length());
        if (value.startsWith("Server configuration created in private storage: ")) {
            return "تنظیمات سرور در حافظه خصوصی ساخته شد: " + value.substring("Server configuration created in private storage: ".length());
        }
        if (value.startsWith("Port selection failed: ")) return "انتخاب پورت ناموفق بود: " + value.substring("Port selection failed: ".length());
        if (value.startsWith("Could not find free ports: ")) return "پورت آزاد پیدا نشد: " + value.substring("Could not find free ports: ".length());
        if (value.startsWith("Copied to private storage: ")) return "در حافظه خصوصی کپی شد: " + value.substring("Copied to private storage: ".length());
        if (value.startsWith("Pack install failed: ")) return "نصب بسته ناموفق بود: " + value.substring("Pack install failed: ".length());
        switch (value) {
            case "Language": return "زبان";
            case "Use system language": return "استفاده از زبان سیستم";
            case "App language": return "زبان برنامه";
            case "Choose app language": return "انتخاب زبان برنامه";
            case "Use the original server folder directly (no full folder copy)": return "استفاده مستقیم از پوشه اصلی سرور (بدون کپی کامل پوشه)";
            case "Original folder · direct": return "پوشه اصلی · مستقیم";
            case "Clear": return "پاک کردن";
            case "Console cleared.": return "کنسول پاک شد.";
            case "The app automatically follows your phone's language. Unsupported languages use English.": return "برنامه به‌صورت خودکار از زبان گوشی استفاده می‌کند. اگر زبان گوشی پشتیبانی نشود، انگلیسی نمایش داده می‌شود.";
            case "Current phone language": return "زبان فعلی گوشی";
            case "Supported languages: 17": return "۱۷ زبان پشتیبانی می‌شود";
            case "Attach Bedrock server files": return "افزودن فایل‌های سرور بدراک";
            case "Copy output": return "کپی خروجی";
            case "Console output copied.": return "خروجی کنسول کپی شد.";
            case "This server has only settings. Attach a complete Linux Bedrock server folder before starting.": return "این سرور فقط تنظیمات دارد. قبل از شروع، پوشه کامل سرور لینوکس بدراک را اضافه کنید.";
            case "Server files attached.": return "فایل‌های سرور اضافه شدند.";
            case "Choose the app language. English is used by default.": return "زبان برنامه را انتخاب کنید. زبان پیش‌فرض انگلیسی است.";
            case "Minecraft server manager": return "مدیریت سرور ماینکرفت";
            case "Servers": return "سرورها";
            case "Builds": return "بیلدها";
            case "Packs": return "بسته‌ها";
            case "Files": return "فایل‌ها";
            case "Settings": return "تنظیمات";
            case "Independent Bedrock server processes, live console output and a separate auto-restart switch for each server.": return "فرایندهای مستقل سرور بدراک، خروجی زنده کنسول و کلید راه‌اندازی مجدد خودکار جداگانه برای هر سرور.";
            case "Create server": return "ایجاد سرور";
            case "Import Bedrock server folder": return "وارد کردن پوشه سرور بدراک";
            case "No servers imported": return "هنوز سروری وارد نشده است";
            case "Choose a complete Bedrock Dedicated Server folder containing bedrock_server or a valid start.sh. It is copied into secure app-private storage.": return "یک پوشه کامل Bedrock Dedicated Server انتخاب کنید که فایل bedrock_server یا start.sh معتبر داشته باشد. پوشه در حافظه خصوصی و امن برنامه کپی می‌شود.";
            case "Restart": return "راه‌اندازی مجدد";
            case "Automatically restart this server after an unexpected shutdown": return "پس از توقف غیرمنتظره، این سرور به‌صورت خودکار دوباره اجرا شود";
            case "Running": return "در حال اجرا";
            case "Stopped": return "متوقف‌شده";
            case "Configuration only · Bedrock executable not added": return "فقط فایل‌های تنظیمات · فایل اجرایی بدراک اضافه نشده است";
            case "Start": return "شروع";
            case "Stop": return "توقف";
            case "Remove": return "حذف";
            case "Server console · submitted commands appear below": return "کنسول سرور · دستورهای ارسال‌شده در پایین نمایش داده می‌شوند";
            case "Server console": return "کنسول سرور";
            case "Open terminal": return "باز کردن ترمینال";
            case "Close terminal": return "بستن ترمینال";
            case "Enter server console command…": return "دستور کنسول سرور را وارد کنید…";
            case "Send": return "ارسال";
            case "Create Bedrock server": return "ایجاد سرور بدراک";
            case "Automatic · safe defaults and free ports": return "خودکار · تنظیمات امن و پورت آزاد";
            case "Professional · custom settings": return "حرفه‌ای · تنظیمات دلخواه";
            case "Server name": return "نام سرور";
            case "Uses an unused IPv4/IPv6 port pair and secure private app storage.": return "از یک جفت پورت آزاد IPv4/IPv6 و حافظه خصوصی امن برنامه استفاده می‌کند.";
            case "Automatic server setup": return "راه‌اندازی خودکار سرور";
            case "Cancel": return "لغو";
            case "Create": return "ایجاد";
            case "Could not create server": return "ایجاد سرور انجام نشد";
            case "OK": return "تأیید";
            case "IPv4 UDP port": return "پورت UDP نسخه IPv4";
            case "IPv6 UDP port": return "پورت UDP نسخه IPv6";
            case "Max players": return "حداکثر بازیکنان";
            case "World folder name": return "نام پوشه دنیا";
            case "View distance (5–32)": return "فاصله دید (۵ تا ۳۲)";
            case "Tick distance (4–12)": return "فاصله تیک (۴ تا ۱۲)";
            case "IPv4 port": return "پورت IPv4";
            case "IPv6 port": return "پورت IPv6";
            case "World name": return "نام دنیا";
            case "Game mode": return "حالت بازی";
            case "Difficulty": return "سختی بازی";
            case "Default player permission": return "دسترسی پیش‌فرض بازیکن";
            case "View distance": return "فاصله دید";
            case "Tick distance": return "فاصله تیک";
            case "Allow cheats": return "اجازه تقلب";
            case "Online authentication": return "احراز هویت آنلاین";
            case "Require resource pack": return "الزام بسته منابع";
            case "survival": return "بقا";
            case "creative": return "خلاقانه";
            case "adventure": return "ماجراجویی";
            case "peaceful": return "صلح‌آمیز";
            case "easy": return "آسان";
            case "normal": return "عادی";
            case "hard": return "سخت";
            case "visitor": return "بازدیدکننده";
            case "member": return "عضو";
            case "operator": return "اپراتور";
            case "Professional Bedrock settings": return "تنظیمات حرفه‌ای بدراک";
            case "Invalid server settings": return "تنظیمات سرور نامعتبر است";
            case "Import Bedrock server ZIP": return "وارد کردن فایل ZIP سرور بدراک";
            case "Import a complete Linux Bedrock Dedicated Server ZIP. Existing worlds in other server folders are not overwritten.": return "یک فایل ZIP کامل از Linux Bedrock Dedicated Server وارد کنید. دنیاهای موجود در پوشه‌های سرور دیگر بازنویسی نمی‌شوند.";
            case "Bedrock packs": return "بسته‌های بدراک";
            case "Import .mcpack archives, then install them into a selected Bedrock server. Resource and behavior pack lists are updated for the world's configured level-name.": return "فایل‌های .mcpack را وارد کنید و سپس آن‌ها را در سرور بدراک انتخاب‌شده نصب کنید. فهرست بسته‌های منابع و رفتاری برای نام دنیای تنظیم‌شده به‌روزرسانی می‌شود.";
            case "Import .mcpack": return "وارد کردن .mcpack";
            case "No packs imported": return "هنوز بسته‌ای وارد نشده است";
            case "Only packs containing a valid manifest.json are accepted.": return "فقط بسته‌هایی پذیرفته می‌شوند که فایل manifest.json معتبر داشته باشند.";
            case "Install": return "نصب";
            case "File manager": return "مدیریت فایل";
            case "Private storage is the safe default for servers, worlds and runtime files. Phone storage is accessible only in folders you explicitly grant through Android's folder picker.": return "حافظه خصوصی، محل امن پیش‌فرض برای سرورها، دنیاها و فایل‌های اجرایی است. حافظه گوشی فقط در پوشه‌هایی در دسترس است که با انتخاب‌گر پوشه اندروید اجازه می‌دهید.";
            case "Private app storage": return "حافظه خصوصی برنامه";
            case "Phone storage": return "حافظه گوشی";
            case "Choose a phone folder": return "انتخاب پوشه‌ای از گوشی";
            case "Android controls which shared folders can be granted. Other apps' private /data/data folders are not accessible without root.": return "اندروید مشخص می‌کند کدام پوشه‌های اشتراکی قابل دسترسی باشند. پوشه خصوصی برنامه‌های دیگر در مسیر /data/data بدون دسترسی روت قابل دسترسی نیست.";
            case "Choose another phone folder": return "انتخاب پوشه دیگری از گوشی";
            case "Up": return "بازگشت";
            case "Create folder here": return "ایجاد پوشه در اینجا";
            case "This is inside the app's own data directory. New servers are created here automatically.": return "این مسیر داخل داده‌های خود برنامه است. سرورهای جدید به‌طور خودکار اینجا ساخته می‌شوند.";
            case "This folder is empty": return "این پوشه خالی است";
            case "This phone folder is empty or not readable": return "این پوشه گوشی خالی است یا قابل خواندن نیست";
            case "Folder name": return "نام پوشه";
            case "Create private folder": return "ایجاد پوشه خصوصی";
            case "Open": return "باز کردن";
            case "Rename": return "تغییر نام";
            case "Delete": return "حذف";
            case "Delete item?": return "این مورد حذف شود؟";
            case "New name": return "نام جدید";
            case "Save": return "ذخیره";
            case "Could not rename this item.": return "تغییر نام این مورد انجام نشد.";
            case "Copy into private storage": return "کپی در حافظه خصوصی";
            case "Rename phone item": return "تغییر نام مورد در گوشی";
            case "Delete phone item?": return "این مورد از گوشی حذف شود؟";
            case "Linux runtime": return "محیط اجرای لینوکس";
            case "Installed": return "نصب‌شده";
            case "Included in APK · installs on first Start": return "داخل APK قرار دارد · هنگام اولین شروع نصب می‌شود";
            case "The Bedrock ARM64 runtime and Box64 are bundled inside this APK. They are extracted once into private storage and checksum-verified. First launch works offline; no runtime download is used.": return "محیط اجرای Bedrock ARM64 و Box64 داخل همین APK قرار دارند. فایل‌ها یک‌بار در حافظه خصوصی استخراج و صحت آن‌ها بررسی می‌شود. اجرای اول بدون اینترنت انجام می‌شود و نیازی به دانلود محیط اجرا نیست.";
            case "Install / repair runtime": return "نصب / تعمیر محیط اجرا";
            case "Startup": return "راه‌اندازی";
            case "Start all imported servers when the app opens": return "با باز شدن برنامه، همه سرورهای واردشده شروع شوند";
            case "Use the Restart switch beside each server name to enable unlimited automatic restarts for that server. Manual Stop never triggers a restart.": return "برای فعال‌کردن راه‌اندازی مجدد خودکار هر سرور، کلید کنار نام آن را روشن کنید. توقف دستی باعث راه‌اندازی مجدد نمی‌شود.";
            case "About": return "درباره";
            case "Bedrock Dedicated Server · Box64 x86_64 support · Private files · Independent consoles": return "Bedrock Dedicated Server · پشتیبانی Box64 x86_64 · فایل‌های خصوصی · کنسول‌های مستقل";
            case "Preparing bundled offline runtime…": return "در حال آماده‌سازی محیط اجرای آفلاین…";
            case "Linux runtime is ready.": return "محیط اجرای لینوکس آماده است.";
            case "Runtime installation failed": return "نصب محیط اجرا ناموفق بود";
            case "Import a Bedrock server first.": return "ابتدا یک سرور بدراک وارد کنید.";
            case "Install pack into which server?": return "بسته در کدام سرور نصب شود؟";
            case "Stop this server before removing it.": return "پیش از حذف، این سرور را متوقف کنید.";
            case "Remove server?": return "سرور حذف شود؟";
            case "This permanently deletes ": return "این مورد برای همیشه حذف می‌کند: ";
            case " from the app-private folder.": return " از حافظه خصوصی برنامه.";
            case "Delete ": return "حذف ";
            case "? Android may restrict deletion for some folders.": return "؟ ممکن است اندروید حذف برخی پوشه‌ها را محدود کند.";
            case "Server removed": return "سرور حذف شد";
            case "Could not create folder.": return "ایجاد پوشه انجام نشد.";
            case "Folder creation was blocked by the storage provider.": return "ایجاد پوشه توسط ارائه‌دهنده حافظه مسدود شد.";
            case "The storage provider refused the rename.": return "ارائه‌دهنده حافظه اجازه تغییر نام نداد.";
            case "The storage provider refused the delete.": return "ارائه‌دهنده حافظه اجازه حذف نداد.";
            case "Copy failed: ": return "کپی ناموفق بود: ";
            case "Could not open this phone folder: ": return "باز کردن این پوشه گوشی ممکن نبود: ";
            case "Importing files…": return "در حال وارد کردن فایل‌ها…";
            case "Import failed": return "وارد کردن ناموفق بود";
            case "Unknown": return "نامشخص";
            case "Custom Linux start.sh": return "فایل start.sh سفارشی لینوکس";
            case "Bedrock Dedicated Server · Box64 / ARM64": return "Bedrock Dedicated Server · Box64 / ARM64";
            case "Bedrock server files missing": return "فایل‌های سرور بدراک پیدا نشد";
            case "Waiting for server output…": return "در انتظار خروجی سرور…";
            case "Could not read console log.": return "خواندن گزارش کنسول ممکن نیست.";
            case "Starting ": return "در حال شروع ";
            default: return value;
        }
    }

    private String[] localizedArray(String[] values) {
        String[] result = new String[values.length];
        for (int i = 0; i < values.length; i++) result[i] = tr(values[i]);
        return result;
    }

    private void applyLanguageDirection() {
        int direction = isRightToLeftLanguage() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR;
        if (root != null) root.setLayoutDirection(direction);
    }

    private void setLanguage(String language) {
        SharedPreferences.Editor editor = preferences.edit();
        if (language == null || language.trim().isEmpty()) editor.remove("language");
        else editor.putString("language", language.toLowerCase(Locale.ROOT));
        editor.apply();
        applyLanguageDirection();
        render();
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
        addButton("Import Bedrock server folder", true, v -> pickServerFolder());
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
        autoRestart.setText(tr("Restart"));
        autoRestart.setTextColor(MUTED);
        autoRestart.setTextSize(10);
        autoRestart.setContentDescription(tr("Automatically restart this server after an unexpected shutdown"));
        String restartKey = ServerRepository.autoRestartPreferenceKey(server);
        autoRestart.setChecked(preferences.getBoolean(restartKey, false));
        applyToggleStatusBorder(autoRestart);
        autoRestart.setOnCheckedChangeListener((control, checked) -> {
            preferences.edit().putBoolean(restartKey, checked).apply();
            applyToggleStatusBorder(autoRestart);
        });
        heading.addView(autoRestart);
        boolean running = isMarkedRunning(server);
        TextView stateChip = chip(running ? "Running" : "Stopped", running ? GREEN : BORDER);
        stateChip.setTag("status:" + server.getAbsolutePath());
        heading.addView(stateChip);
        currentParent().addView(heading);
        if (repository.isDirectServerFolder(server)) addText("Original folder · direct", 11, MUTED, false);

        File runnableRoot = ServerRepository.findRunnableRoot(server, 6);
        String launchIssue = runnableRoot == null ? null : ServerRepository.getLaunchIssue(runnableRoot);
        boolean runnable = runnableRoot != null && launchIssue == null;
        String launchType = runnableRoot == null
                ? "Configuration only · Bedrock executable not added"
                : (runnable ? launchType(runnableRoot) : "Bedrock server files missing");
        addText(tr(launchType) + " · " + (runnableRoot == null ? server.getAbsolutePath() : runnableRoot.getAbsolutePath()), 11, MUTED, false);
        if (!runnable) {
            addText(tr("This server has only settings. Attach a complete Linux Bedrock server folder before starting."), 11, MUTED, false);
            addButton("Attach Bedrock server files", true, v -> pickServerFolder(server));
        }
        addGap(8);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button start = button("Start", true, false, v -> {
            ServerRuntimeService.startServer(this, server);
            Toast.makeText(this, tr("Starting " + server.getName()), Toast.LENGTH_SHORT).show();
            handler.postDelayed(this::render, 500);
        });
        start.setTag("button:start:" + server.getAbsolutePath());
        start.setEnabled(!running && runnable);
        start.setAlpha(!running && runnable ? 1f : 0.45f);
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
        final String consoleKey = "console_open:" + ServerRepository.logKey(server);
        final boolean consoleInitiallyOpen = preferences.getBoolean(consoleKey, false);

        LinearLayout consoleHeader = new LinearLayout(this);
        consoleHeader.setOrientation(LinearLayout.HORIZONTAL);
        consoleHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView consoleTitle = text("Server console", 12, MUTED, true);
        consoleHeader.addView(consoleTitle, new LinearLayout.LayoutParams(0, dp(40), 1f));

        LinearLayout consolePanel = new LinearLayout(this);
        consolePanel.setOrientation(LinearLayout.VERTICAL);
        consolePanel.setVisibility(consoleInitiallyOpen ? View.VISIBLE : View.GONE);

        Button terminalToggle = button(consoleInitiallyOpen ? "Close terminal" : "Open terminal", false, false, v -> {
            boolean expand = consolePanel.getVisibility() != View.VISIBLE;
            if (expand) {
                consolePanel.setVisibility(View.VISIBLE);
                consolePanel.setAlpha(0f);
                consolePanel.setTranslationY(-dp(12));
                consolePanel.animate().alpha(1f).translationY(0f).setDuration(190).start();
            } else {
                consolePanel.animate().alpha(0f).translationY(-dp(12)).setDuration(150).withEndAction(() -> {
                    consolePanel.setVisibility(View.GONE);
                    consolePanel.setAlpha(1f);
                    consolePanel.setTranslationY(0f);
                }).start();
            }
            preferences.edit().putBoolean(consoleKey, expand).apply();
            ((Button) v).setText(tr(expand ? "Close terminal" : "Open terminal"));
        });
        consoleHeader.addView(terminalToggle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)));
        consoleHeader.setOnClickListener(v -> terminalToggle.performClick());
        currentParent().addView(consoleHeader);

        ScrollView terminalScroll = new ScrollView(this);
        terminalScroll.setFillViewport(false);
        terminalScroll.setVerticalScrollBarEnabled(true);
        terminalScroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);

        TextView log = new TextView(this);
        log.setTag("log:" + server.getAbsolutePath());
        log.setTextColor(0xffd5d5d5);
        log.setTextSize(10);
        log.setTypeface(Typeface.MONOSPACE);
        log.setPadding(dp(10), dp(8), dp(10), dp(8));
        log.setBackground(round(0xff080808, BORDER, 10));
        log.setText(readLog(server));
        log.setTextIsSelectable(true);
        log.setLongClickable(true);
        terminalScroll.addView(log, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        consolePanel.addView(terminalScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));
        terminalScroll.post(() -> terminalScroll.fullScroll(View.FOCUS_DOWN));

        LinearLayout consoleTools = new LinearLayout(this);
        consoleTools.setOrientation(LinearLayout.HORIZONTAL);
        consoleTools.setGravity(Gravity.CENTER_VERTICAL);
        Button copyOutput = button("Copy output", false, false, v -> {
            android.content.ClipboardManager clipboard =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Server console", log.getText()));
                toast("Console output copied.");
            }
        });
        Button clearOutput = button("Clear", false, false, v -> {
            if (ServerRuntimeService.clearConsoleLog(this, server)) {
                log.setText(tr("Console cleared."));
                terminalScroll.post(() -> terminalScroll.fullScroll(View.FOCUS_DOWN));
            } else toast("Could not clear this server console.");
        });
        LinearLayout.LayoutParams toolLeft = new LinearLayout.LayoutParams(0, dp(36), 1f);
        toolLeft.setMargins(0, 0, dp(5), 0);
        consoleTools.addView(copyOutput, toolLeft);
        consoleTools.addView(clearOutput, new LinearLayout.LayoutParams(0, dp(36), 1f));
        consolePanel.addView(consoleTools);

        LinearLayout terminal = new LinearLayout(this);
        terminal.setOrientation(LinearLayout.HORIZONTAL);
        terminal.setGravity(Gravity.CENTER_VERTICAL);
        EditText command = new EditText(this);
        command.setSingleLine(true);
        command.setTextColor(WHITE);
        command.setHintTextColor(MUTED);
        command.setTextSize(12);
        command.setHint(tr("Enter server console command…"));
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
        consolePanel.addView(terminal);
        currentParent().addView(consolePanel);
        cardEnd();
    }

    private void sendConsoleCommand(File server, EditText input) {
        String line = input.getText().toString().trim();
        if (line.isEmpty()) return;
        ServerRuntimeService.sendCommand(this, server, line);
        input.setText("");
        hideKeyboard(input);
    }

        private EditText formInput(String hint, String value, boolean numeric) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setTextColor(WHITE);
        input.setHintTextColor(MUTED);
        input.setTextSize(14);
        input.setHint(tr(hint));
        input.setText(value);
        input.setPadding(dp(10), dp(6), dp(10), dp(6));
        input.setBackground(round(0xff080808, BORDER, 8));
        if (numeric) input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        return input;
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
        new AlertDialog.Builder(this).setTitle(tr("Create private folder")).setView(name)
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Create"), (d, w) -> {
                    String safe = ServerRepository.safeName(name.getText().toString(), "NewFolder");
                    File folder = new File(privateFileDirectory, safe);
                    if (!folder.mkdirs()) toast("Could not create folder.");
                    render();
                }).show();
    }

    private void createExternalFolder() {
        if (phoneStorageDirectory == null) return;
        EditText name = formInput("Folder name", "", false);
        new AlertDialog.Builder(this).setTitle(tr("Create phone folder")).setView(name)
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Create"), (d, w) -> {
                    String safe = ServerRepository.safeName(name.getText().toString(), "NewFolder");
                    if (phoneStorageDirectory.createDirectory(safe) == null) toast("Folder creation was blocked by the storage provider.");
                    render();
                }).show();
    }

    private void showPrivateFileActions(File item) {
        String[] actions = item.isDirectory() ? new String[]{"Open", "Rename", "Delete"} : new String[]{"Rename", "Delete"};
        new AlertDialog.Builder(this).setTitle(item.getName()).setItems(localizedArray(actions), (d, which) -> {
            String action = actions[which];
            if ("Open".equals(action)) { privateFileDirectory = item; render(); }
            else if ("Rename".equals(action)) renamePrivateFile(item);
            else if ("Delete".equals(action)) new AlertDialog.Builder(this).setTitle(tr("Delete item?"))
                    .setMessage(tr("This permanently deletes " + item.getName() + " from the app-private folder."))
                    .setNegativeButton(tr("Cancel"), null).setPositiveButton(tr("Delete"), (x, y) -> {
                        ServerRepository.deleteRecursively(item); render();
                    }).show();
        }).show();
    }

    private void renamePrivateFile(File item) {
        EditText name = formInput("New name", item.getName(), false);
        new AlertDialog.Builder(this).setTitle(tr("Rename")).setView(name)
                .setNegativeButton(tr("Cancel"), null).setPositiveButton(tr("Save"), (d, w) -> {
                    String entered = name.getText() == null ? "" : name.getText().toString().trim();
                    if (entered.isEmpty()) { toast("Enter a valid name."); return; }
                    String safe = ServerRepository.safeName(entered, item.getName());
                    if (safe.equals(item.getName())) return;
                    if (isMarkedRunning(item)) { toast("Stop this server before renaming its folder."); return; }
                    File parent = item.getParentFile();
                    if (parent == null) { toast("Could not rename this item."); return; }
                    File target = new File(parent, safe);
                    try {
                        if (target.exists()) throw new IOException("An item with that name already exists.");
                        java.nio.file.Files.move(item.toPath(), target.toPath());
                        if (privateFileDirectory.equals(item)) privateFileDirectory = target;
                    } catch (Exception error) {
                        String detail = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
                        toast("Could not rename this item: " + detail);
                    }
                    render();
                }).show();
    }

    private void showExternalFileActions(DocumentFile item) {
        String[] actions = item.isDirectory()
                ? new String[]{"Open", "Rename", "Delete"}
                : new String[]{"Copy into private storage", "Rename", "Delete"};
        new AlertDialog.Builder(this).setTitle(item.getName()).setItems(localizedArray(actions), (d, which) -> {
            String action = actions[which];
            if ("Open".equals(action)) { phoneStorageDirectory = item; render(); }
            else if ("Copy into private storage".equals(action)) copyExternalFileToPrivate(item);
            else if ("Rename".equals(action)) {
                EditText name = formInput("New name", item.getName(), false);
                new AlertDialog.Builder(this).setTitle(tr("Rename phone item")).setView(name)
                        .setNegativeButton(tr("Cancel"), null).setPositiveButton(tr("Save"), (x, y) -> {
                            String entered = name.getText() == null ? "" : name.getText().toString().trim();
                            if (entered.isEmpty()) { toast("Enter a valid name."); return; }
                            String safe = ServerRepository.safeName(entered, item.getName());
                            if (safe.equals(item.getName())) return;
                            try {
                                if (!item.renameTo(safe)) toast("The storage provider refused the rename.");
                            } catch (Exception error) {
                                String detail = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
                                toast("The storage provider refused the rename: " + detail);
                            }
                            render();
                        }).show();
            } else new AlertDialog.Builder(this).setTitle(tr("Delete phone item?"))
                    .setMessage(tr("Delete " + item.getName() + "? Android may restrict deletion for some folders."))
                    .setNegativeButton(tr("Cancel"), null).setPositiveButton(tr("Delete"), (x, y) -> {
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
        addText("Language", 14, MUTED, true);
        addText("The app follows the device language by default. You can choose a different language here.", 12, MUTED, false);
        addText(tr("Current phone language") + ": " + getPhoneLanguageLabel(), 12, MUTED, false);
        addText(tr("App language") + ": " + getAppLanguageLabel(), 13, WHITE, true);
        addButton("Choose app language", false, v -> showLanguagePicker());
        addText("Supported languages: 17", 12, MUTED, false);
        cardEnd();

        addGap(8);
        cardStart();
        addText("Server storage", 14, MUTED, true);
        Switch directFolders = toggle("Use the original server folder directly (no full folder copy)", "direct_server_folders", false);
        directFolders.setOnCheckedChangeListener((control, checked) -> {
            preferences.edit().putBoolean("direct_server_folders", checked).apply();
            applyToggleStatusBorder(directFolders);
            if (checked) {
                if (Build.VERSION.SDK_INT < 30) {
                    directFolders.setChecked(false);
                    toast("Direct folders require Android 11 or newer. Copy mode remains available.");
                    return;
                }
                requestAllFilesAccess();
            }
        });
        currentParent().addView(directFolders);
        addText("Direct mode uses the selected folder in shared storage. Android requires the optional “Manage all files” access. The original worlds and settings stay in place; only the server executable is cached privately when Android storage prevents direct execution.", 11, MUTED, false);
        cardEnd();

        addGap(8);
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
        dialog.setTitle(tr("Linux runtime"));
        dialog.setMessage(tr("Preparing bundled offline runtime…"));
        dialog.setCancelable(false);
        dialog.show();
        io.execute(() -> {
            try {
                RuntimeInstaller.ensureInstalled(this, stage -> runOnUiThread(() -> dialog.setMessage(tr(stage))));
                runOnUiThread(() -> {
                    dialog.dismiss();
                    Toast.makeText(this, tr("Linux runtime is ready."), Toast.LENGTH_LONG).show();
                    render();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    dialog.dismiss();
                    new AlertDialog.Builder(this).setTitle(tr("Runtime installation failed"))
                            .setMessage(error.getMessage()).setPositiveButton(tr("OK"), null).show();
                });
            }
        });
    }

    private Switch toggle(String label, String key, boolean fallback) {
        Switch control = new Switch(this);
        control.setText(tr(label));
        control.setTextColor(WHITE);
        control.setTextSize(13);
        control.setPadding(dp(8), dp(6), dp(8), dp(6));
        control.setChecked(preferences.getBoolean(key, fallback));
        applyToggleStatusBorder(control);
        control.setOnCheckedChangeListener((button, checked) -> {
            preferences.edit().putBoolean(key, checked).apply();
            applyToggleStatusBorder(control);
        });
        return control;
    }

    private void applyToggleStatusBorder(Switch control) {
        int stroke = control.isChecked() ? GREEN : 0xffc62828;
        control.setBackground(round(0xff111111, stroke, 9));
    }

    private void requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()) return;
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception unavailable) {
            try { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
            catch (Exception error) { toast("Android could not open the all-files access settings."); }
        }
    }

    private void chooseServerForPack(File pack) {
        List<File> servers = repository.scanServers();
        if (servers.isEmpty()) { toast("Import a Bedrock server first."); return; }
        String[] names = new String[servers.size()];
        for (int i = 0; i < servers.size(); i++) names[i] = servers.get(i).getName();
        new AlertDialog.Builder(this).setTitle(tr("Install pack into which server?"))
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
        if (isMarkedRunning(server)) { toast("Stop this server before removing it."); return; }
        boolean direct = repository.isDirectServerFolder(server);
        String message = direct
                ? "This only removes the app's reference to " + server.getName() + ". The original folder and its files will be kept."
                : "This deletes the app's imported copy of " + server.getName() + ". It does not delete any original folder you imported from.";
        new AlertDialog.Builder(this).setTitle(tr("Remove server?")).setMessage(tr(message))
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Remove"), (dialog, which) -> {
                    if (isMarkedRunning(server)) { toast("Stop this server before removing it."); return; }
                    io.execute(() -> {
                        try {
                            if (direct) repository.unregisterDirectServerFolder(server);
                            else ServerRepository.deleteRecursively(server);
                            runOnUiThread(() -> {
                                toast(direct ? "Server reference removed. Original folder was kept." : "Server removed");
                                render();
                            });
                        } catch (Exception error) {
                            runOnUiThread(() -> toast("Could not remove server: " + error.getMessage()));
                        }
                    });
                }).show();
    }

    private void pickServerFolder() {
        attachTargetServerFolder = null;
        if (preferences.getBoolean("direct_server_folders", false)) {
            if (Build.VERSION.SDK_INT < 30) {
                toast("Direct folders require Android 11 or newer. Turn off direct mode to copy the folder.");
                return;
            }
            if (!Environment.isExternalStorageManager()) {
                toast("Grant “Manage all files” access, then choose the server folder again.");
                requestAllFilesAccess();
                return;
            }
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_SERVER_FOLDER);
    }

    private File resolveDirectServerFolder(Uri uri) throws IOException {
        if (Build.VERSION.SDK_INT < 30 || !Environment.isExternalStorageManager()) {
            throw new IOException("Android all-files access is required for direct server folders.");
        }
        if (uri == null || !"com.android.externalstorage.documents".equals(uri.getAuthority())) {
            throw new IOException("Direct mode currently supports folders from Android primary shared storage. Turn it off to import other storage providers.");
        }
        String documentId;
        try { documentId = DocumentsContract.getTreeDocumentId(uri); }
        catch (Exception error) { throw new IOException("Android could not resolve the selected folder.", error); }
        int separator = documentId == null ? -1 : documentId.indexOf(':');
        if (separator <= 0 || !"primary".equalsIgnoreCase(documentId.substring(0, separator))) {
            throw new IOException("Direct mode supports primary shared storage only. Use copy mode for SD cards or other volumes.");
        }
        String relative = documentId.substring(separator + 1);
        if (relative.trim().isEmpty()) throw new IOException("Choose a server folder, not the storage root.");
        String[] parts = relative.split("/");
        if (parts.length > 1 && "Android".equalsIgnoreCase(parts[0])
                && ("data".equalsIgnoreCase(parts[1]) || "obb".equalsIgnoreCase(parts[1]))) {
            throw new IOException("Android restricts direct access to Android/data and Android/obb. Choose another folder or use copy mode.");
        }
        File base = Environment.getExternalStorageDirectory().getCanonicalFile();
        File selected = new File(base, relative).getCanonicalFile();
        if (!selected.getPath().startsWith(base.getPath() + File.separator) || !selected.isDirectory()) {
            throw new IOException("The selected shared-storage folder is missing or not accessible.");
        }
        File root = ServerRepository.findRunnableRoot(selected, 6);
        if (root == null || !new File(root, "bedrock_server").isFile()) {
            throw new IOException("Direct mode requires a folder containing bedrock_server. Use copy mode for custom start.sh-only folders.");
        }
        return selected;
    }

    private void pickServerFolder(File targetServerFolder) {
        attachTargetServerFolder = targetServerFolder;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_SERVER_ATTACH);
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
        if (requestCode == PICK_SERVER_ATTACH && resultCode != RESULT_OK) attachTargetServerFolder = null;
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
        dialog.setMessage(tr("Importing files…"));
        dialog.setCancelable(false);
        dialog.show();
        io.execute(() -> {
            try {
                File imported;
                if (requestCode == PICK_SERVER_FOLDER) {
                    imported = preferences.getBoolean("direct_server_folders", false)
                            ? repository.registerDirectServerFolder(resolveDirectServerFolder(uri))
                            : repository.importServerFolder(uri);
                } else if (requestCode == PICK_SERVER_ATTACH) {
                    if (attachTargetServerFolder == null) throw new IOException("The target server configuration is no longer available.");
                    imported = repository.attachServerFiles(uri, attachTargetServerFolder);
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
                    if (requestCode == PICK_SERVER_ATTACH) {
                        attachTargetServerFolder = null;
                        Toast.makeText(this, tr("Server files attached."), Toast.LENGTH_LONG).show();
                    } else if (requestCode == PICK_SERVER_FOLDER && repository.isDirectServerFolder(result)) {
                        Toast.makeText(this, "Registered original folder without copying: " + result.getName(), Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "Imported " + result.getName(), Toast.LENGTH_SHORT).show();
                    }
                    selectedTab = requestCode == PICK_PACK ? 2 : 0;
                    render();
                });
            } catch (Exception error) {
                if (requestCode == PICK_SERVER_ATTACH) attachTargetServerFolder = null;
                runOnUiThread(() -> {
                    dialog.dismiss();
                    new AlertDialog.Builder(this).setTitle(tr("Import failed")).setMessage(error.getMessage()).setPositiveButton(tr("OK"), null).show();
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
            long skip = Math.max(0, log.length() - 120_000);
            in.skip(skip);
            byte[] bytes = new byte[(int) Math.min(120_000, log.length())];
            int count = in.read(bytes);
            if (count <= 0) return "Waiting for server output…";
            String[] lines = new String(bytes, 0, count, StandardCharsets.UTF_8).split("\\R");
            int first = Math.max(0, lines.length - 1000);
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
                    TextView log = (TextView) child;
                    String next = readLog(new File(tag.substring(4)));
                    boolean hasSelection = log.getSelectionStart() >= 0 && log.getSelectionEnd() >= 0;
                    if (!next.equals(log.getText().toString()) && !hasSelection) {
                        boolean followOutput = false;
                        if (group instanceof ScrollView) {
                            ScrollView scroller = (ScrollView) group;
                            View inner = scroller.getChildAt(0);
                            followOutput = inner == null || scroller.getScrollY() + scroller.getHeight()
                                    >= inner.getHeight() - dp(24);
                        }
                        log.setText(next);
                        if (followOutput && group instanceof ScrollView) {
                            ScrollView scroller = (ScrollView) group;
                            scroller.post(() -> scroller.fullScroll(View.FOCUS_DOWN));
                        }
                    }
                } else if (tag.startsWith("status:")) {
                    File server = new File(tag.substring(7));
                    boolean running = isMarkedRunning(server);
                    TextView state = (TextView) child;
                    state.setText(tr(running ? "Running" : "Stopped"));
                    state.setBackground(round(running ? GREEN : BORDER, running ? GREEN : BORDER, 20));
                } else if (tag.startsWith("button:")) {
                    String[] parts = tag.split(":", 3);
                    if (parts.length == 3) {
                        File server = new File(parts[2]);
                        boolean running = isMarkedRunning(server);
                        if ("start".equals(parts[1])) {
                            File launchRoot = ServerRepository.findRunnableRoot(server, 6);
                            boolean launchReady = launchRoot != null
                                    && ServerRepository.getLaunchIssue(launchRoot) == null;
                            child.setEnabled(!running && launchReady);
                            child.setAlpha(!running && launchReady ? 1f : 0.45f);
                        } else if ("stop".equals(parts[1]) || "restart".equals(parts[1])) {
                            child.setEnabled(running);
                            child.setAlpha(running ? 1f : 0.45f);
                        }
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
        view.setText(tr(value));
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
        button.setText(tr(label));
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
    private void toast(String message) { Toast.makeText(this, tr(message), Toast.LENGTH_LONG).show(); }
    private void hideKeyboard(View view) {
        Object service = getSystemService(INPUT_METHOD_SERVICE);
        if (service instanceof android.view.inputmethod.InputMethodManager) {
            ((android.view.inputmethod.InputMethodManager) service).hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }
}
