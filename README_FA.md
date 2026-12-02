# SR-EDITOR 0.0.2

## اصلاح خطای Termux: پوشه پروژه پیدا نشد / zipalign موجود نیست

این دو خطا به معنی خراب بودن فایل کلید نیستند. پوشه `SR-EDITOR-0.0.2` را هنوز از ZIP استخراج نکرده بودی؛ بنابراین اسکریپت هم در مسیر جاری وجود نداشت. در این نسخه اسکریپت امضا دیگر به بسته جداگانه `zipalign` وابسته نیست؛ APK خروجی Gradle از قبل بسته‌بندی و هم‌تراز می‌شود و اسکریپت آن را بدون تغییر، با `apksigner` امضا می‌کند.

ابتدا خود ZIP پروژه را در Download گوشی ذخیره کن، سپس دقیقاً اجرا کن:

```bash
pkg install -y unzip apksigner openjdk-21
termux-setup-storage
mkdir -p ~/SR-EDITOR-0.0.2
unzip -o ~/storage/downloads/SR-EDITOR-0.0.2-GITHUB-PROJECT-WITH-SIGNING.zip -d ~/SR-EDITOR-0.0.2
cd ~/SR-EDITOR-0.0.2
ls -la
```

در خروجی `ls` باید `scripts`، `app`، `.github` و `README_FA.md` را ببینی. اگر ZIP نام دیگری دارد، فقط نام فایل در فرمان `unzip` را مطابق نام واقعی Downloads تغییر بده.

**APK هنوز از GitHub ساخته و دانلود نشده؟** پس فرمان امضا را اجرا نکن. اول با `gh auth login` وارد حساب GitHub شو، مخزن را طبق مراحل پایین README بساز و push کن؛ منتظر موفقیت Actions بمان؛ سپس APK unsigned را از Release دانلود کن. فقط وقتی فایل واقعی در مسیر Downloads وجود داشت، فرمان امضا را اجرا کن.

برای بررسی مسیر APK قبل از امضا:

```bash
ls -lh ~/storage/downloads/SR-EDITOR-OUTPUT/SR-EDITOR-0.0.2-unsigned.apk
```

اگر این فایل پیدا نشود، ابتدا باید مرحله دانلود Release را کامل کنی؛ مسیر مذکور صرفاً مقصد دانلود است و ZIP سورس APK آماده‌ای در آن قرار نمی‌دهد.

 — پروژه ساخت APK با GitHub Actions

این پوشه، **سورس برنامه + فایل workflow گیت‌هاب** است. ساخت APK و Runtime در GitHub Actions تعریف شده؛ APK خروجی بدون امضا است تا روی گوشی خودت امضایش کنی.

## در برنامه چه در نظر گرفته شده؟

- شناسه برنامه: `dev.servers.app`، نسخه `0.0.2`، کد نسخه `1`، حداقل Android 8 (API 26)، معماری ARM64.
- واردکردن پوشه سرور یا ZIP سرور به فضای خصوصی برنامه.
- کارت جدا برای هر سرور، با Start / Stop / Restart، نمایش وضعیت زنده و کنسول مستقل.
- امکان راه‌اندازی مجدد خودکار سرور پس از خروج غیرمنتظره؛ حداکثر پنج تلاش پیاپی و بدون راه‌اندازی مجدد پس از Stop دستی.
- نقطه شروع پشتیبانی‌شده: `start.sh`، فایل `bedrock_server` یا فایل Java با پسوند `.jar`.
- اجرای Bedrock با Box64 برای فایل‌های x86_64 و اجرای مستقیم برای فایل‌های Linux ARM64.
- محیط Ubuntu ARM64، PRoot، Box64 و OpenJDK 21 از Release عمومی گیت‌هاب دریافت می‌شود.
- واردکردن و نصب بسته‌های Bedrock با پسوند `.mcpack`.

## نکته‌های مهم پیش از شروع

1. مخزن GitHub باید **Public (عمومی)** باشد؛ برنامه Runtime را از آخرین Release عمومی همان مخزن می‌گیرد.
2. فایل کلید خصوصی `.p12` در پروژه نیست و نباید آن را در GitHub آپلود کنی.
3. این سورس در این محیط به APK تبدیل نشده و روی گوشی واقعی آزمایش نشده است. workflow ابتدا بررسی‌های استاتیک و سپس ساخت PRoot، Box64، Runtime و APK را انجام می‌دهد؛ موفقیت واقعی فقط پس از سبزشدن GitHub Actions و آزمایش نصب/اجرای سرور تأیید می‌شود.
4. کد نسخه عمداً `1` است، طبق درخواست اولیه. اگر نسخه نصب‌شده روی گوشی کد بالاتری داشته باشد، Android نصب را به‌عنوان به‌روزرسانی قبول نمی‌کند. پیش از حذف نسخه قبلی، از پوشه سرورها و جهان‌ها نسخه پشتیبان بگیر؛ حذف برنامه، فضای خصوصی آن را پاک می‌کند. برای نصب روی همان برنامه، امضای APK نیز باید با گواهی نسخه قبلی یکسان باشد.
5. این برنامه برای اجرای سرورها به Termux وابسته طراحی نشده است؛ Termux فقط برای آپلود سورس و امضای APK در مراحل زیر به کار می‌رود.

---

## مرحله ۱ — آماده‌کردن پروژه در Termux

فایل `SR-EDITOR-0.0.2-GITHUB-PROJECT.zip` را در پوشه Download گوشی ذخیره کن. سپس در Termux دستورها را یکی‌یکی وارد کن:

```bash
pkg update -y
pkg install -y git gh unzip zip openjdk-21 apksigner zipalign
termux-setup-storage
mkdir -p ~/SR-EDITOR-0.0.2
cd ~/SR-EDITOR-0.0.2
unzip -o ~/storage/downloads/SR-EDITOR-0.0.2-GITHUB-PROJECT.zip
```

اگر ZIP را در پوشه دیگری ذخیره کردی، مسیر دستور `unzip` را عوض کن. پس از استخراج، باید فایل `README_FA.md` و پوشه‌های `.github` و `app` را همین‌جا ببینی:

```bash
ls -la
```

## مرحله ۲ — ساخت مخزن گیت‌هاب

ابتدا هویت Git را با نام کاربری حساب خودت تنظیم کن:

```bash
gh auth login
GH_NAME="$(gh api user --jq .login)"
GH_ID="$(gh api user --jq .id)"
git config user.name "$GH_NAME"
git config user.email "${GH_ID}+${GH_NAME}@users.noreply.github.com"
git init -b main
git add .
git status --short
git commit -m "SR-EDITOR 0.0.2 source and build workflow"
```

در `gh auth login`، گزینه GitHub.com را انتخاب کن و مراحل ورود را در مرورگر/کد دستگاهی که خود GitHub نشان می‌دهد انجام بده. رمز و کد ورودت را در چت برای هیچ‌کس نفرست.

حالا مخزن عمومی را بساز و پروژه را ارسال کن:

```bash
gh repo create SR-EDITOR-0.0.2 --public --source=. --remote=origin --push
```

این مخزن را عمومی می‌کند. فایل `.gitignore` فایل‌های کلید و APK را از commit عادی کنار می‌گذارد؛ با این حال قبل از `git push` همیشه `git status --short` را بررسی کن و هر فایل خصوصی را دستی حذف کن.

## مرحله ۳ — ساخت خودکار APK

با اولین `push`، workflow با نام **SR-EDITOR 0.0.2** خودکار شروع می‌شود. لازم نیست همان لحظه یک Build دوم دستی اجرا کنی.

برای دیدن وضعیت:

```bash
gh run list --workflow build.yml --limit 5
```

برای دیدن جزئیات آخرین اجرا:

```bash
RUN_ID="$(gh run list --workflow build.yml --branch main --limit 1 --json databaseId --jq '.[0].databaseId')"
echo "$RUN_ID"
gh run watch "$RUN_ID" --exit-status
```

یا در برنامه/سایت GitHub، وارد مخزن خودت شو و از زبانه **Actions** وضعیت را ببین. اگر Build قرمز/Failed شد، وارد همان اجرا شو و بخش خطاهای Logs را بررسی کن؛ شکست Build را به‌معنی APK آماده تلقی نکن.

در صورت نیاز به اجرای دوباره پس از اصلاح سورس:

```bash
git add .
git commit -m "Fix build"
git push
```

هر push جدید به شاخه `main` workflow را دوباره اجرا می‌کند.

## مرحله ۴ — دانلود APK ساخته‌شده

بعد از موفق‌شدن workflow، از Termux:

```bash
mkdir -p ~/storage/downloads/SR-EDITOR-OUTPUT
REPO="$(gh repo view --json nameWithOwner --jq .nameWithOwner)"
gh release download --repo "$REPO" --pattern "SR-EDITOR-0.0.2-unsigned.apk" --dir ~/storage/downloads/SR-EDITOR-OUTPUT
```

APK بدون امضا در مسیر زیر ذخیره می‌شود:

`/storage/emulated/0/Download/SR-EDITOR-OUTPUT/`

فایل Runtime هم در Release منتشر می‌شود؛ خود برنامه آن را در اولین اجرای سرور دانلود می‌کند. بنابراین مخزن باید عمومی بماند و Release شامل `runtime-arm64-v0.0.2.tar.xz` و فایل SHA256 آن باشد.

## مرحله ۵ — آماده‌کردن کلید امضا

**کلید خصوصی را به GitHub یا ZIP پروژه اضافه نکن.** فایل `.p12` و TXT جزئیات کلید را بیرون از پوشه مخزن و در فضای خصوصی Termux نگه دار. اگر این دو فایل در Download گوشی هستند، آن‌ها را این‌طور کپی کن:

```bash
mkdir -p ~/.private/sr-editor
chmod 700 ~/.private ~/.private/sr-editor
cp ~/storage/downloads/app-keystore.p12 ~/.private/sr-editor/
cp ~/storage/downloads/keystore-details.txt ~/.private/sr-editor/
chmod 600 ~/.private/sr-editor/app-keystore.p12 ~/.private/sr-editor/keystore-details.txt
```

اگر نام یا مسیر فایل‌ها در گوشی متفاوت است، مسیر `cp` را مطابق محل واقعی فایل‌ها عوض کن. فایل TXT ممکن است رمز کلید را به‌صورت متن ساده داشته باشد؛ آن را در پوشه پروژه یا مخزن GitHub نگذار. اسکریپت امضا فقط `key_alias` و `sha256_fingerprint` را از TXT می‌خواند و رمزها را از تو در ترمینال می‌پرسد؛ رمز را در فرمان یا چت ننویس.

برای دیدن Alias و بررسی وجود کلید، می‌توانی این دستور را اجرا کنی؛ رمز را فقط در prompt خود Termux وارد کن:

```bash
keytool -list -keystore ~/.private/sr-editor/app-keystore.p12 -storetype PKCS12
```

اگر کلید قبلی را نداری، یک کلید تازه بساز و یک نسخه پشتیبان آفلاین امن از آن نگه دار:

```bash
keytool -genkeypair -v -keystore ~/.private/sr-editor/sr-editor.p12 -storetype PKCS12 -alias sr-editor -keyalg RSA -keysize 3072 -validity 10000
chmod 600 ~/.private/sr-editor/sr-editor.p12
```

**مهم:** کلید تازه گواهی متفاوتی دارد. APK جدید با کلید تازه، به‌عنوان به‌روزرسانی روی نصب قبلی که با گواهی دیگری امضا شده نصب نمی‌شود؛ برای جابه‌جایی به کلید تازه باید از داده‌های برنامه پشتیبان بگیری و احتمالاً نسخه قبلی را حذف کنی. برای حفظ امکان به‌روزرسانی، باید همان کلید قبلی و سالم را نگه داری.

## مرحله ۶ — امضای APK روی گوشی

از پوشه پروژه دستور زیر را اجرا کن. اسکریپت از روی TXT فقط Alias و اثرانگشت مورد انتظار را می‌خواند؛ رمزها را مخفیانه از تو می‌پرسد:

```bash
cd ~/SR-EDITOR-0.0.2
bash scripts/sign-apk-termux.sh \
  ~/storage/downloads/SR-EDITOR-OUTPUT/SR-EDITOR-0.0.2-unsigned.apk \
  ~/.private/sr-editor/app-keystore.p12 \
  ~/.private/sr-editor/keystore-details.txt
```

اگر از کلید تازه استفاده می‌کنی، مسیر `app-keystore.p12` را به `sr-editor.p12` تغییر بده و فایل TXT متناظر با همان کلید را بده. اسکریپت APK را `zipalign` می‌کند، سپس امضا می‌کند و اعتبار امضا را بررسی می‌کند. در صورت وجود TXT، اثرانگشت گواهی داخل APK را با `sha256_fingerprint` همان TXT مقایسه می‌کند؛ اگر متفاوت باشد، کار را ناموفق اعلام می‌کند.

خروجی امضاشده در پوشه `signed` کنار APK بدون امضا ذخیره می‌شود. برای بررسی دوباره در هر زمان:

```bash
bash scripts/verify-apk-signature.sh \
  ~/storage/downloads/SR-EDITOR-OUTPUT/signed/SR-EDITOR-0.0.2-unsigned-signed.apk \
  ~/.private/sr-editor/keystore-details.txt
```

فقط APK امضاشده‌ای را نصب کن که هر دو بررسی موفق باشند. فایل `*-aligned.apk` موقت است و اسکریپت پس از امضای موفق آن را پاک می‌کند.

## مرحله ۷ — شروع استفاده

1. APK امضاشده را نصب و باز کن.
2. از تب **Servers** پوشه سرورت را وارد کن؛ برنامه یک کپی خصوصی می‌سازد و پوشه اصلی انتخاب‌شده را تغییر نمی‌دهد.
3. برای سرور، روی **Start** بزن.
4. در اولین اجرا Runtime لینوکس از Release عمومی دانلود و آماده می‌شود؛ اینترنت و فضای ذخیره‌سازی کافی لازم است.
5. خروجی سرور در کنسول همان کارت می‌آید. فرمان را در کادر پایین همان کارت وارد کن و **Send** را بزن.
6. برای هر سرور، کارت و کنسول جداگانه در نظر گرفته شده است.

## عیب‌یابی اولیه

- **Runtime release URL is missing:** APK را از workflow همین مخزن عمومی بساز؛ APK را از یک سورس دیگر برندار.
- **Runtime download returned HTTP ...:** مطمئن شو مخزن Public است و آخرین Release هر دو فایل Runtime و SHA256 را دارد.
- **Build failed:** از زبانه Actions وارد همان اجرا شو و اولین خطای واقعی Logs را بررسی کن.
- **bedrock_server library missing:** ممکن است Build بدراک به کتابخانه‌ای نیاز داشته باشد که در Runtime یا پوشه خودش موجود نیست.
- **Java server won't start:** همه فایل‌های JAR یا همه نسخه‌های سرور تضمین‌شده نیستند؛ نسخه Java و کتابخانه‌های موردنیاز سرور می‌توانند متفاوت باشند. در صورت وجود `start.sh`، برنامه همان اسکریپت را اجرا می‌کند و فایل JAR را خودکار انتخاب نمی‌کند.
- **APK نصب نمی‌شود روی نسخه قدیمی:** معمولاً امضای متفاوت یا versionCode پایین‌تر علت است. قبل از حذف برنامه قدیمی، از جهان‌ها/فایل‌های مهم نسخه پشتیبان بگیر.

## نکته امنیتی درباره کلید بارگذاری‌شده

در این گفتگو فایل PKCS12 و TXT جزئیات آن ارسال شده‌اند؛ چون TXT حاوی رمز به‌صورت متن ساده است، این جفت فایل را از نظر امنیتی افشاشده فرض کن. آن‌ها را در GitHub یا ZIP قرار نده. اگر حفظ گواهی قبلی برای به‌روزرسانی نصب فعلی ضروری است، فعلاً کلید را فقط محلی و آفلاین نگه دار و بدان که افشای آن ریسک دارد. اگر امنیت مهم‌تر است، یک keystore جدید بساز؛ اما تغییر گواهی امکان به‌روزرسانی مستقیم نصب قبلی را از بین می‌برد.

## مواردی که هرگز نباید در مخزن عمومی قرار بگیرند

فایل `.p12`، `.jks`، `keystore.properties`، رمزها، GitHub Token، `L.zip` و هر فایل دیگری که کلید خصوصی یا اطلاعات ورود دارد.


## بررسی دستی پیش از آپلود

داخل پوشه پروژه این دستور را اجرا کن؛ قبل از ساخت سنگین، نسخه‌ها، فایل‌های اصلی، XML، اسکریپت‌ها و نبودن کلید خصوصی را بررسی می‌کند:

```bash
bash scripts/check-project.sh
```
