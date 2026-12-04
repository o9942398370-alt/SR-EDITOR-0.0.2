package dev.servers.app;

import java.util.Locale;

/** Offline interface dictionary selected from the current Android device locale. */
public final class AppLocalizer {
    private AppLocalizer() {}

    private static final String[] SUPPORTED = {
            "en", "fa", "ar", "zh", "es", "fr", "de", "ru", "pt", "hi",
            "id", "it", "ja", "ko", "tr", "nl", "ur"
    };
    private static final String[] LANGUAGES = { "ar", "zh", "es", "fr", "de", "ru", "pt", "hi", "id", "it", "ja", "ko", "tr", "nl", "ur" };
    private static final String[] KEYS = {
            "Servers",
            "Builds",
            "Packs",
            "Files",
            "Settings",
            "Create server",
            "Import Bedrock server folder",
            "No servers imported",
            "Restart",
            "Running",
            "Stopped",
            "Configuration only · Bedrock executable not added",
            "Start",
            "Stop",
            "Remove",
            "Server console",
            "Open terminal",
            "Close terminal",
            "Enter server console command…",
            "Send",
            "Create Bedrock server",
            "Automatic · safe defaults and free ports",
            "Professional · custom settings",
            "Server name",
            "Automatic server setup",
            "Cancel",
            "Create",
            "Could not create server",
            "OK",
            "Bedrock packs",
            "Import .mcpack",
            "Install",
            "File manager",
            "Private app storage",
            "Phone storage",
            "Language",
            "The app automatically follows your phone's language. Unsupported languages use English.",
            "Current phone language",
            "Supported languages: 17",
            "Linux runtime",
            "Installed",
            "Startup",
            "About",
            "Attach Bedrock server files",
            "Copy output",
            "Console output copied.",
            "Waiting for server output…",
            "Bedrock server files missing",
            "This server has only settings. Attach a complete Linux Bedrock server folder before starting.",
            "Server files attached."
    };
    private static final String[][] VALUES = {
            { "الخوادم", "الإنشاءات", "الحزم", "الملفات", "الإعدادات", "إنشاء خادم", "استيراد مجلد خادم Bedrock", "لا توجد خوادم مستوردة", "إعادة التشغيل", "قيد التشغيل", "متوقف", "إعدادات فقط · لم تتم إضافة ملف Bedrock التنفيذي", "بدء", "إيقاف", "إزالة", "وحدة تحكم الخادم", "فتح الطرفية", "إغلاق الطرفية", "أدخل أمر وحدة تحكم الخادم…", "إرسال", "إنشاء خادم Bedrock", "تلقائي · إعدادات آمنة ومنافذ متاحة", "احترافي · إعدادات مخصصة", "اسم الخادم", "إعداد تلقائي للخادم", "إلغاء", "إنشاء", "تعذر إنشاء الخادم", "حسنًا", "حزم Bedrock", "استيراد .mcpack", "تثبيت", "مدير الملفات", "تخزين التطبيق الخاص", "تخزين الهاتف", "اللغة", "يتبع التطبيق لغة هاتفك تلقائيًا. تُستخدم الإنجليزية إذا كانت لغة الهاتف غير مدعومة.", "لغة الهاتف الحالية", "اللغات المدعومة: 17", "بيئة Linux", "مثبّت", "بدء التشغيل", "حول", "إرفاق ملفات خادم Bedrock", "نسخ المخرجات", "تم نسخ مخرجات وحدة التحكم.", "في انتظار مخرجات الخادم…", "ملفات خادم Bedrock مفقودة", "يحتوي هذا الخادم على الإعدادات فقط. أرفق مجلد خادم Bedrock كاملًا بنظام Linux قبل البدء.", "تم إرفاق ملفات الخادم." },
            { "服务器", "构建", "资源包", "文件", "设置", "创建服务器", "导入 Bedrock 服务器文件夹", "尚未导入服务器", "重启", "运行中", "已停止", "仅配置 · 尚未添加 Bedrock 可执行文件", "启动", "停止", "删除", "服务器控制台", "打开终端", "关闭终端", "输入服务器控制台命令…", "发送", "创建 Bedrock 服务器", "自动 · 安全默认值和可用端口", "专业 · 自定义设置", "服务器名称", "自动服务器设置", "取消", "创建", "无法创建服务器", "确定", "Bedrock 资源包", "导入 .mcpack", "安装", "文件管理器", "应用私有存储", "手机存储", "语言", "应用会自动使用手机系统语言。不支持的语言将使用英语。", "当前手机语言", "支持 17 种语言", "Linux 运行环境", "已安装", "启动", "关于", "附加 Bedrock 服务器文件", "复制输出", "已复制控制台输出。", "正在等待服务器输出…", "缺少 Bedrock 服务器文件", "此服务器目前只有配置。启动前请附加完整的 Linux Bedrock 服务器文件夹。", "服务器文件已附加。" },
            { "Servidores", "Compilaciones", "Paquetes", "Archivos", "Ajustes", "Crear servidor", "Importar carpeta del servidor Bedrock", "No hay servidores importados", "Reiniciar", "En ejecución", "Detenido", "Solo configuración · falta el ejecutable de Bedrock", "Iniciar", "Detener", "Eliminar", "Consola del servidor", "Abrir terminal", "Cerrar terminal", "Introduce un comando de la consola…", "Enviar", "Crear servidor Bedrock", "Automático · valores seguros y puertos libres", "Profesional · ajustes personalizados", "Nombre del servidor", "Configuración automática del servidor", "Cancelar", "Crear", "No se pudo crear el servidor", "Aceptar", "Paquetes Bedrock", "Importar .mcpack", "Instalar", "Administrador de archivos", "Almacenamiento privado de la aplicación", "Almacenamiento del teléfono", "Idioma", "La aplicación sigue automáticamente el idioma del teléfono. Si no es compatible, se usará inglés.", "Idioma actual del teléfono", "17 idiomas disponibles", "Entorno Linux", "Instalado", "Inicio", "Acerca de", "Adjuntar archivos del servidor Bedrock", "Copiar salida", "Salida de la consola copiada.", "Esperando la salida del servidor…", "Faltan archivos del servidor Bedrock", "Este servidor solo contiene ajustes. Adjunta una carpeta completa de servidor Bedrock para Linux antes de iniciarlo.", "Archivos del servidor adjuntados." },
            { "Serveurs", "Versions", "Packs", "Fichiers", "Paramètres", "Créer un serveur", "Importer le dossier du serveur Bedrock", "Aucun serveur importé", "Redémarrer", "En cours d’exécution", "Arrêté", "Configuration uniquement · exécutable Bedrock absent", "Démarrer", "Arrêter", "Supprimer", "Console du serveur", "Ouvrir le terminal", "Fermer le terminal", "Saisir une commande de console…", "Envoyer", "Créer un serveur Bedrock", "Automatique · paramètres sûrs et ports libres", "Professionnel · paramètres personnalisés", "Nom du serveur", "Configuration automatique du serveur", "Annuler", "Créer", "Impossible de créer le serveur", "OK", "Packs Bedrock", "Importer .mcpack", "Installer", "Gestionnaire de fichiers", "Stockage privé de l’application", "Stockage du téléphone", "Langue", "L’application suit automatiquement la langue du téléphone. L’anglais est utilisé si la langue n’est pas prise en charge.", "Langue actuelle du téléphone", "17 langues prises en charge", "Environnement Linux", "Installé", "Démarrage", "À propos", "Joindre les fichiers du serveur Bedrock", "Copier la sortie", "Sortie de la console copiée.", "En attente de la sortie du serveur…", "Fichiers du serveur Bedrock manquants", "Ce serveur ne contient que des paramètres. Joignez un dossier complet du serveur Bedrock Linux avant de le démarrer.", "Fichiers du serveur ajoutés." },
            { "Server", "Builds", "Pakete", "Dateien", "Einstellungen", "Server erstellen", "Bedrock-Serverordner importieren", "Keine Server importiert", "Neu starten", "Läuft", "Gestoppt", "Nur Konfiguration · Bedrock-Programmdatei fehlt", "Starten", "Stoppen", "Entfernen", "Serverkonsole", "Terminal öffnen", "Terminal schließen", "Serverkonsolenbefehl eingeben…", "Senden", "Bedrock-Server erstellen", "Automatisch · sichere Vorgaben und freie Ports", "Professionell · benutzerdefinierte Einstellungen", "Servername", "Automatische Servereinrichtung", "Abbrechen", "Erstellen", "Server konnte nicht erstellt werden", "OK", "Bedrock-Pakete", ".mcpack importieren", "Installieren", "Dateimanager", "Privater App-Speicher", "Telefonspeicher", "Sprache", "Die App verwendet automatisch die Sprache deines Telefons. Nicht unterstützte Sprachen werden auf Englisch angezeigt.", "Aktuelle Telefonsprache", "17 unterstützte Sprachen", "Linux-Laufzeit", "Installiert", "Start", "Info", "Bedrock-Serverdateien hinzufügen", "Ausgabe kopieren", "Konsolenausgabe kopiert.", "Warte auf Serverausgabe…", "Bedrock-Serverdateien fehlen", "Dieser Server enthält nur Einstellungen. Füge vor dem Start einen vollständigen Linux-Bedrock-Serverordner hinzu.", "Serverdateien hinzugefügt." },
            { "Серверы", "Сборки", "Пакеты", "Файлы", "Настройки", "Создать сервер", "Импортировать папку сервера Bedrock", "Серверы не импортированы", "Перезапустить", "Работает", "Остановлен", "Только настройки · исполняемый файл Bedrock не добавлен", "Запустить", "Остановить", "Удалить", "Консоль сервера", "Открыть терминал", "Закрыть терминал", "Введите команду консоли сервера…", "Отправить", "Создать сервер Bedrock", "Автоматически · безопасные настройки и свободные порты", "Профессионально · свои настройки", "Имя сервера", "Автоматическая настройка сервера", "Отмена", "Создать", "Не удалось создать сервер", "ОК", "Пакеты Bedrock", "Импортировать .mcpack", "Установить", "Файловый менеджер", "Приватное хранилище приложения", "Память телефона", "Язык", "Приложение автоматически использует язык телефона. Для неподдерживаемых языков используется английский.", "Текущий язык телефона", "Поддерживается 17 языков", "Среда Linux", "Установлено", "Запуск", "О приложении", "Добавить файлы сервера Bedrock", "Копировать вывод", "Вывод консоли скопирован.", "Ожидание вывода сервера…", "Файлы сервера Bedrock отсутствуют", "В этой папке есть только настройки. Перед запуском добавьте полную папку Linux-сервера Bedrock.", "Файлы сервера добавлены." },
            { "Servidores", "Builds", "Pacotes", "Arquivos", "Configurações", "Criar servidor", "Importar pasta do servidor Bedrock", "Nenhum servidor importado", "Reiniciar", "Em execução", "Parado", "Apenas configuração · executável do Bedrock não adicionado", "Iniciar", "Parar", "Remover", "Console do servidor", "Abrir terminal", "Fechar terminal", "Digite um comando do console…", "Enviar", "Criar servidor Bedrock", "Automático · padrões seguros e portas livres", "Profissional · configurações personalizadas", "Nome do servidor", "Configuração automática do servidor", "Cancelar", "Criar", "Não foi possível criar o servidor", "OK", "Pacotes Bedrock", "Importar .mcpack", "Instalar", "Gerenciador de arquivos", "Armazenamento privado do app", "Armazenamento do telefone", "Idioma", "O app usa automaticamente o idioma do telefone. Idiomas não compatíveis usam inglês.", "Idioma atual do telefone", "17 idiomas compatíveis", "Ambiente Linux", "Instalado", "Inicialização", "Sobre", "Anexar arquivos do servidor Bedrock", "Copiar saída", "Saída do console copiada.", "Aguardando saída do servidor…", "Arquivos do servidor Bedrock ausentes", "Este servidor contém apenas configurações. Anexe uma pasta completa do servidor Bedrock para Linux antes de iniciar.", "Arquivos do servidor anexados." },
            { "सर्वर", "बिल्ड", "पैक", "फ़ाइलें", "सेटिंग्स", "सर्वर बनाएँ", "Bedrock सर्वर फ़ोल्डर आयात करें", "कोई सर्वर आयात नहीं किया गया", "पुनः प्रारंभ करें", "चल रहा है", "बंद", "केवल कॉन्फ़िगरेशन · Bedrock निष्पादन फ़ाइल नहीं जोड़ी गई", "शुरू करें", "रोकें", "हटाएँ", "सर्वर कंसोल", "टर्मिनल खोलें", "टर्मिनल बंद करें", "सर्वर कंसोल कमांड लिखें…", "भेजें", "Bedrock सर्वर बनाएँ", "स्वचालित · सुरक्षित डिफ़ॉल्ट और खाली पोर्ट", "विशेषज्ञ · कस्टम सेटिंग्स", "सर्वर का नाम", "स्वचालित सर्वर सेटअप", "रद्द करें", "बनाएँ", "सर्वर नहीं बनाया जा सका", "ठीक है", "Bedrock पैक", ".mcpack आयात करें", "इंस्टॉल करें", "फ़ाइल प्रबंधक", "ऐप का निजी स्टोरेज", "फ़ोन स्टोरेज", "भाषा", "ऐप अपने आप फ़ोन की भाषा अपनाता है। असमर्थित भाषा होने पर अंग्रेज़ी उपयोग होगी।", "फ़ोन की वर्तमान भाषा", "17 भाषाएँ समर्थित", "Linux रनटाइम", "इंस्टॉल", "स्टार्टअप", "जानकारी", "Bedrock सर्वर फ़ाइलें जोड़ें", "आउटपुट कॉपी करें", "कंसोल आउटपुट कॉपी हो गया।", "सर्वर आउटपुट की प्रतीक्षा…", "Bedrock सर्वर फ़ाइलें नहीं मिलीं", "इस सर्वर में केवल सेटिंग्स हैं। शुरू करने से पहले पूरा Linux Bedrock सर्वर फ़ोल्डर जोड़ें।", "सर्वर फ़ाइलें जोड़ दी गईं." },
            { "Server", "Build", "Paket", "File", "Pengaturan", "Buat server", "Impor folder server Bedrock", "Belum ada server yang diimpor", "Mulai ulang", "Berjalan", "Berhenti", "Hanya konfigurasi · file executable Bedrock belum ditambahkan", "Mulai", "Berhenti", "Hapus", "Konsol server", "Buka terminal", "Tutup terminal", "Masukkan perintah konsol server…", "Kirim", "Buat server Bedrock", "Otomatis · setelan aman dan port kosong", "Profesional · setelan khusus", "Nama server", "Pengaturan server otomatis", "Batal", "Buat", "Server gagal dibuat", "OK", "Paket Bedrock", "Impor .mcpack", "Pasang", "Pengelola file", "Penyimpanan pribadi aplikasi", "Penyimpanan ponsel", "Bahasa", "Aplikasi otomatis mengikuti bahasa ponsel. Bahasa Inggris digunakan jika bahasa tidak didukung.", "Bahasa ponsel saat ini", "Mendukung 17 bahasa", "Runtime Linux", "Terpasang", "Awal", "Tentang", "Lampirkan file server Bedrock", "Salin output", "Output konsol disalin.", "Menunggu output server…", "File server Bedrock tidak ditemukan", "Server ini hanya berisi pengaturan. Lampirkan folder Linux Bedrock server lengkap sebelum menjalankannya.", "File server berhasil dilampirkan." },
            { "Server", "Build", "Pacchetti", "File", "Impostazioni", "Crea server", "Importa cartella del server Bedrock", "Nessun server importato", "Riavvia", "In esecuzione", "Fermato", "Solo configurazione · eseguibile Bedrock non aggiunto", "Avvia", "Ferma", "Rimuovi", "Console del server", "Apri terminale", "Chiudi terminale", "Inserisci un comando della console…", "Invia", "Crea server Bedrock", "Automatico · impostazioni sicure e porte libere", "Professionale · impostazioni personalizzate", "Nome server", "Configurazione automatica del server", "Annulla", "Crea", "Impossibile creare il server", "OK", "Pacchetti Bedrock", "Importa .mcpack", "Installa", "Gestore file", "Archiviazione privata dell'app", "Memoria del telefono", "Lingua", "L'app segue automaticamente la lingua del telefono. Se non è supportata, viene usato l'inglese.", "Lingua attuale del telefono", "17 lingue supportate", "Runtime Linux", "Installato", "Avvio", "Informazioni", "Aggiungi i file del server Bedrock", "Copia output", "Output della console copiato.", "In attesa dell'output del server…", "File del server Bedrock mancanti", "Questo server contiene solo le impostazioni. Aggiungi una cartella completa del server Bedrock Linux prima di avviarlo.", "File del server aggiunti." },
            { "サーバー", "ビルド", "パック", "ファイル", "設定", "サーバーを作成", "Bedrock サーバーフォルダーをインポート", "インポートされたサーバーはありません", "再起動", "実行中", "停止", "設定のみ · Bedrock 実行ファイルが追加されていません", "開始", "停止", "削除", "サーバーコンソール", "ターミナルを開く", "ターミナルを閉じる", "サーバーコンソールコマンドを入力…", "送信", "Bedrock サーバーを作成", "自動 · 安全な既定値と空きポート", "詳細設定 · カスタム設定", "サーバー名", "サーバーの自動設定", "キャンセル", "作成", "サーバーを作成できませんでした", "OK", "Bedrock パック", ".mcpack をインポート", "インストール", "ファイルマネージャー", "アプリのプライベートストレージ", "端末のストレージ", "言語", "アプリは端末のシステム言語に自動的に従います。未対応の言語では英語を使用します。", "端末の現在の言語", "17 言語に対応", "Linux ランタイム", "インストール済み", "起動", "アプリ情報", "Bedrock サーバーファイルを追加", "出力をコピー", "コンソール出力をコピーしました。", "サーバーの出力を待機中…", "Bedrock サーバーファイルがありません", "このサーバーには設定ファイルしかありません。起動前に完全な Linux Bedrock サーバーフォルダーを追加してください。", "サーバーファイルを追加しました。" },
            { "서버", "빌드", "팩", "파일", "설정", "서버 만들기", "Bedrock 서버 폴더 가져오기", "가져온 서버가 없습니다", "다시 시작", "실행 중", "중지됨", "설정만 있음 · Bedrock 실행 파일이 추가되지 않음", "시작", "중지", "삭제", "서버 콘솔", "터미널 열기", "터미널 닫기", "서버 콘솔 명령 입력…", "보내기", "Bedrock 서버 만들기", "자동 · 안전한 기본값과 사용 가능한 포트", "고급 · 사용자 지정 설정", "서버 이름", "자동 서버 설정", "취소", "만들기", "서버를 만들 수 없습니다", "확인", "Bedrock 팩", ".mcpack 가져오기", "설치", "파일 관리자", "앱 내부 저장소", "휴대전화 저장소", "언어", "앱은 휴대전화의 시스템 언어를 자동으로 사용합니다. 지원하지 않는 언어에서는 영어를 사용합니다.", "현재 휴대전화 언어", "17개 언어 지원", "Linux 런타임", "설치됨", "시작", "정보", "Bedrock 서버 파일 연결", "출력 복사", "콘솔 출력이 복사되었습니다.", "서버 출력을 기다리는 중…", "Bedrock 서버 파일이 없습니다", "이 서버에는 설정만 있습니다. 시작하기 전에 전체 Linux Bedrock 서버 폴더를 연결하세요.", "서버 파일이 연결되었습니다." },
            { "Sunucular", "Derlemeler", "Paketler", "Dosyalar", "Ayarlar", "Sunucu oluştur", "Bedrock sunucu klasörünü içe aktar", "İçe aktarılmış sunucu yok", "Yeniden başlat", "Çalışıyor", "Durduruldu", "Yalnızca yapılandırma · Bedrock çalıştırılabilir dosyası eklenmedi", "Başlat", "Durdur", "Kaldır", "Sunucu konsolu", "Terminali aç", "Terminali kapat", "Sunucu konsolu komutunu gir…", "Gönder", "Bedrock sunucusu oluştur", "Otomatik · güvenli varsayılanlar ve boş bağlantı noktaları", "Profesyonel · özel ayarlar", "Sunucu adı", "Otomatik sunucu kurulumu", "İptal", "Oluştur", "Sunucu oluşturulamadı", "Tamam", "Bedrock paketleri", ".mcpack içe aktar", "Yükle", "Dosya yöneticisi", "Uygulama özel depolaması", "Telefon depolaması", "Dil", "Uygulama telefonunun sistem dilini otomatik kullanır. Desteklenmeyen dillerde İngilizce kullanılır.", "Telefonun geçerli dili", "17 dil desteklenir", "Linux çalışma ortamı", "Yüklendi", "Başlangıç", "Hakkında", "Bedrock sunucu dosyalarını ekle", "Çıktıyı kopyala", "Konsol çıktısı kopyalandı.", "Sunucu çıktısı bekleniyor…", "Bedrock sunucu dosyaları eksik", "Bu sunucuda yalnızca ayarlar var. Başlatmadan önce tam Linux Bedrock sunucu klasörünü ekleyin.", "Sunucu dosyaları eklendi." },
            { "Servers", "Builds", "Pakketten", "Bestanden", "Instellingen", "Server maken", "Bedrock-servermap importeren", "Geen servers geïmporteerd", "Opnieuw starten", "Actief", "Gestopt", "Alleen configuratie · Bedrock-uitvoerbaar bestand ontbreekt", "Starten", "Stoppen", "Verwijderen", "Serverconsole", "Terminal openen", "Terminal sluiten", "Voer een serverconsole-opdracht in…", "Verzenden", "Bedrock-server maken", "Automatisch · veilige standaardinstellingen en vrije poorten", "Professioneel · aangepaste instellingen", "Servernaam", "Automatische serverconfiguratie", "Annuleren", "Maken", "Server kan niet worden gemaakt", "OK", "Bedrock-pakketten", ".mcpack importeren", "Installeren", "Bestandsbeheer", "Privéopslag van de app", "Telefoonopslag", "Taal", "De app volgt automatisch de taal van je telefoon. Niet-ondersteunde talen worden in het Engels weergegeven.", "Huidige telefoontaal", "17 talen ondersteund", "Linux-runtime", "Geïnstalleerd", "Opstarten", "Over", "Bedrock-serverbestanden toevoegen", "Uitvoer kopiëren", "Console-uitvoer gekopieerd.", "Wachten op serveruitvoer…", "Bedrock-serverbestanden ontbreken", "Deze server bevat alleen instellingen. Voeg vóór het starten een volledige Linux-Bedrock-servermap toe.", "Serverbestanden toegevoegd." },
            { "سرورز", "بلڈز", "پیکجز", "فائلیں", "ترتیبات", "سرور بنائیں", "Bedrock سرور فولڈر درآمد کریں", "کوئی سرور درآمد نہیں ہوا", "دوبارہ شروع کریں", "چل رہا ہے", "رکا ہوا", "صرف ترتیبات · Bedrock قابلِ اجرا فائل شامل نہیں", "شروع کریں", "روکیں", "ہٹائیں", "سرور کنسول", "ٹرمینل کھولیں", "ٹرمینل بند کریں", "سرور کنسول کمانڈ درج کریں…", "بھیجیں", "Bedrock سرور بنائیں", "خودکار · محفوظ ڈیفالٹس اور خالی پورٹس", "پیشہ ورانہ · حسبِ ضرورت ترتیبات", "سرور کا نام", "خودکار سرور سیٹ اپ", "منسوخ کریں", "بنائیں", "سرور نہیں بنایا جا سکا", "ٹھیک ہے", "Bedrock پیکجز", ".mcpack درآمد کریں", "انسٹال کریں", "فائل مینیجر", "ایپ کی نجی اسٹوریج", "فون اسٹوریج", "زبان", "ایپ خودکار طور پر فون کی زبان استعمال کرتی ہے۔ غیر معاون زبان کی صورت میں انگریزی استعمال ہوگی۔", "فون کی موجودہ زبان", "17 زبانیں معاون ہیں", "Linux رن ٹائم", "انسٹال شدہ", "آغاز", "تعارف", "Bedrock سرور فائلیں منسلک کریں", "آؤٹ پٹ کاپی کریں", "کنسول آؤٹ پٹ کاپی ہو گیا۔", "سرور آؤٹ پٹ کا انتظار…", "Bedrock سرور فائلیں موجود نہیں", "اس سرور میں صرف ترتیبات ہیں۔ شروع کرنے سے پہلے مکمل Linux Bedrock سرور فولڈر منسلک کریں۔", "سرور فائلیں منسلک ہو گئیں." }
    };

    public static String[] supportedLanguages() {
        return SUPPORTED.clone();
    }

    public static boolean isSupported(String language) {
        if (language == null) return false;
        String normalized = language.toLowerCase(Locale.ROOT);
        for (String code : SUPPORTED) if (code.equals(normalized)) return true;
        return false;
    }

    public static String translate(String language, String value) {
        if (value == null || language == null || "en".equals(language) || "fa".equals(language)) return value;
        int languageIndex = -1;
        for (int i = 0; i < LANGUAGES.length; i++) {
            if (LANGUAGES[i].equals(language)) { languageIndex = i; break; }
        }
        if (languageIndex < 0) return value;
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i].equals(value)) return VALUES[languageIndex][i];
        }
        return value;
    }
}
