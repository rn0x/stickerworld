# Sticker World 🎨🎙️

تطبيق Android لصنع **ملصقات واتساب صوتية ومتحركة** بسرعة وبجودة — صور، فيديو، GIF، مع صوت Opus — بمعالجة محلية بالكامل، بلا حساب وبلا رفع لوسائط المستخدم.

> **Sticker World** — أسرع وأجمل طريقة لصنع ملصقات واتساب بصوت على Android.

[![Website](https://img.shields.io/badge/Website-stickerworld.i8x.net-0f766e?style=flat-square)](https://stickerworld.i8x.net/)
[![Google Play](https://img.shields.io/badge/Google%20Play-Sticker%20World-3ddc84?style=flat-square&logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=com.rn0x.stickerworld)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white)](#)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7f52ff?style=flat-square&logo=kotlin&logoColor=white)](#)

---

## ✨ المميزات

- **ملصقات ثابتة ومتحركة:** WebP ‏512×512 ضمن حدود واتساب (≤100KB ثابت، ≤500KB متحرك، ≤10 ثوانٍ).
- **صوت للملصق:** تسجيل مباشر أو استيراد صوت وتحويله إلى **Opus/Ogg** (48kHz mono 32kbps)، متوافق مع WhatsApp 2.26.48+.
- **فيديو وGIF:** قص المدة، اختيار الإطارات، وتحويلها إلى ملصق متحرك.
- **محرر مدمج:** قص الفيديو/GIF حتى 10 ثوانٍ، إطار «كامل» أو «ملء» مع قص/تكبير بإصبعين، إزالة خلفية للصور، طبقات نص متعددة (حتى 12) بـ8 خطوط عربية/إنجليزية وRTL/LTR وحدود وظل وخلفية وتدوير، معاينة متحركة مطابقة تمامًا للملصق النهائي.
- **جودة ترميز أعلى:** مسار فك فيديو بتصحيح ألوان BT.601/709/2020 واحترام التدوير وcrop، ومخطط ترميز يحافظ على الجودة أولًا ثم معدل الإطارات ثم المدة (بدل خفض الجودة إلى الصفر).
- **مكتبة عامة عن بُعد:** حزم متنوعة (مضحكة، نصوص، إسلامية، رومانسية، غير ذلك) تُحمَّل من `https://stickerworld.i8x.net` مع:
  - حفظ الكتالوج والأغلفة محليًا للعمل **بدون إنترنت**.
  - تنزيل مُجزَّأ (4 أجزاء متوازية عبر HTTP Range)، **إيقاف مؤقت/استئناف/إلغاء**، نسبة تقدم وحجم متبقٍ.
  - تحقق SHA-256 وفحص كامل للحزمة قبل التثبيت.
- **حزم `.stkpack`:** تصدير/استيراد/مشاركة حزمة كملف واحد، مع حماية ضد Zip Slip وZip bombs.
- **إضافة لواتساب:** ContentProvider متوافق مع عقد واتساب الرسمي (بيانات، ملصقات، أصوات، أيقونة، `image_data_version`).
- **8 لغات:** العربية (RTL كامل)، الإنجليزية، الإسبانية، الفرنسية، الهندية، الإندونيسية، التركية، الأردية — مع وضع نهاري/ليلي/تلقائي.
- **إعلانات محترمة:** AdMob + موافقة UMP، **بلا إعلانات داخل المحرر أو فوق زر «أضف إلى واتساب»**.
- **خصوصية أولًا:** `allowBackup=false`، منع الاتصال غير المشفّر، لا تحليلات، لا رفع لوسائط المستخدم.

---

## 📱 لقطات الشاشة

<table>
  <tr>
    <td><img src="library-data/site/assets/screens/ar-01-home.webp" width="220" alt="الرئيسية (عربي)"></td>
    <td><img src="library-data/site/assets/screens/ar-03-sound.webp" width="220" alt="إضافة صوت"></td>
    <td><img src="library-data/site/assets/screens/en-01-home.webp" width="220" alt="Home (English)"></td>
    <td><img src="library-data/site/assets/screens/en-04-pack-reactions.webp" width="220" alt="Sticker pack (English)"></td>
  </tr>
</table>

المزيد من الأصول ولقطات المتجر في [`brand/store/`](brand/store/) ولصفحة الموقع في [`library-data/site/assets/`](library-data/site/assets/).

---

## 🚀 روابط

| الوجهة | الرابط |
|---|---|
| الموقع الرسمي | https://stickerworld.i8x.net/ |
| Google Play | https://play.google.com/store/apps/details?id=com.rn0x.stickerworld |
| المكتبة العامة (API) | https://stickerworld.i8x.net/library/catalog.json |
| سياسة الخصوصية | https://stickerworld.i8x.net/privacy-policy/ |
| لوحة تحكم المكتبة | `https://stickerworld.i8x.net/admin/` (كلمة المرور في `library-data/.env`) |
| `app-ads.txt` | https://stickerworld.i8x.net/app-ads.txt |

---

## 🧱 البنية

```
app/                  تطبيق Android (UI, Navigation, DI, بث/استيراد .stkpack)
feature/              home, library, editor, audio, packdetail, importexport, discover, settings
domain/               حالات واستخدامات (RemoteLibrary states, download errors...)
data/                 Room + RemoteLibraryRepositoryImpl + HTTP Range downloader + cache
core/
  sticker-spec/       ثوابت واتساب ومدقّق (JVM خالص)
  pack-format/        قراءة/كتابة .stkpack وتحصين الأرشيف
  whatsapp/           StickerContentProvider + whitelist + intent الإضافة
  media/              ترميز WebP/Opus عبر JNI + Ogg Opus writer
  native/             CMake + libwebp 1.6.0 + libopus 1.5.2 (صفحات 16KB)
  database/ datastore/ ads/ designsystem/ common/ model/
build-logic/          Convention plugins (Android/Kotlin/Compose/Hilt)
library-data/         لوحة تحكم Node.js + موقع عام + مجلد نشر واحد
  server.mjs          خادم بدون تبعيات npm (API, Range, 404, أمان)
  static/             لوحة التحكم /admin/
  site/               الموقع العام عربي/English + 404 + الأصول
  public/             جذر النشر (catalog, covers, stkpack, privacy, app-ads) — غير متتبّع
  private/            سجل التدقيق + مؤقتات الرفع — غير متتبّع
  Dockerfile / docker-compose.yml
docs/                 العقد، الوسائط، الصيغة، الأمان، النشر، المتجر...
privacy-policy/       صفحة سياسة الخصوصية
brand/                الهوية وأصول Google Play
scripts/              bootstrap, build, checks, preflight-release, verify-pack...
```

---

## 🛠️ التشغيل السريع

**المتطلبات:** JDK 17، Android SDK (platform 36، build-tools 35)، NDK 27.2.12479018، CMake 3.22.1 (يثبّتها `bootstrap`)، اتصال إنترنت لتحميل الاعتماديات.

```powershell
# 1) تجهيز البيئة وتحميل libwebp/libopus
.\scripts\bootstrap.ps1
.\scripts\fetch-native-deps.ps1

# 2) بناء Debug
.\scripts\build-debug.ps1

# 3) تثبيت على جهاز/محاكي
.\scripts\install-debug.ps1

# 4) كل بوابات الجودة (ktlint + detekt + lint + tests)
.\scripts\run-checks.ps1
```

على Linux/macOS استخدم `./gradlew` مباشرة (يتطلب `chmod +x gradlew`، ووجود نفس حزم Android SDK/NDK/CMake).

---

## 📦 الإنتاج وGoogle Play

- **إصدار التطبيق:** `com.rn0x.stickerworld` — `versionCode 2` / `versionName 1.1.0`.
- **المفتاح:** مفتاح الرفع خارج المستودع في `%USERPROFILE%\.stickerworld-keys\` ويُقرأ عبر `keystore.properties` أو متغير `STICKERWORLD_KEYSTORE` (لا يُرفع أبدًا إلى Git).
- **بناء AAB مع كل الفحوصات:**

```powershell
.\scripts\preflight-release.ps1
```

يفحص: `applicationId`، الإصدار، مفتاح الرفع، معرّفات AdMob الحقيقية، توقيع الحزمة (`jarsigner`)، محاذاة 16KB لكل مكتبات `.so` عبر `llvm-readelf`، ثم ينسخ الناتج إلى:

```
release\1.1.0-2\stickerworld-1.1.0-2.aab
release\1.1.0-2\mapping.txt
release\1.1.0-2\sha256.txt
```

- **خطوات Play Console وقائمة التحقق:** [`docs/06-release.md`](docs/06-release.md) و[`docs/store-listing.md`](docs/store-listing.md) و[`privacy-policy/README.md`](privacy-policy/README.md) (Data safety + نص الإعلان).
- **المكتبة العامة والموقع:** مجلد واحد `library-data/` قابل للرفع والتشغيل بـ Node 20+ بدون `npm install`، أو عبر Docker Compose. راجع [`library-data/README.md`](library-data/README.md) و[`docs/10-bundled-packs.md`](docs/10-bundled-packs.md).
  - في نسخة جديدة: انسخ `privacy-policy/index.html` إلى `library-data/public/privacy-policy/index.html` و`app-ads.txt` إلى `library-data/public/app-ads.txt` (لأن `public/` غير متتبّع في Git)، واضبط `.env` ثم:

```bash
cd library-data
node server.mjs init
node server.mjs serve          # أو: docker compose up -d --build
```

- **روابط الموقع:** عدّل `CONFIG` في `library-data/site/app.js` ثم أعد نشر `library-data/site/`.

---

## 🔐 الأمان والخصوصية

- ContentProvider للملصقات فقط هو المكشوف، بصلاحية `com.whatsapp.sticker.READ` وفحص UID لتطبيقي واتساب/واتساب بزنس.
- كل ملفات المستخدم داخل `filesDir` الخاص بالتطبيق؛ لا نسخ احتياطي، ولا رفع للوسائط.
- الشبكة HTTPS فقط (`usesCleartextTraffic=false`؛ استثناء `10.0.2.2` في debug فقط).
- استيراد الحزم عبر `ZipFile` مع رفض المسارات الخبيثة والتشفير والروابط الرمزية وتحديد الحجم ونسبة الضغط، ثم SHA-256 و`PackArchive.read`.
- لوحة المكتبة: scrypt في الذاكرة، جلسات HttpOnly/SameSite/Secure، CSRF، تحديد محاولات الدخول، CSP صارم، وتحقق كامل من الحزم قبل النشر الذري.
- التفاصيل الكاملة في [`docs/04-security.md`](docs/04-security.md) و[`privacy-policy/index.html`](privacy-policy/index.html).

---

## 📚 التوثيق

| الموضوع | الملف |
|---|---|
| المنتج ومعايير القبول | [`docs/00-product.md`](docs/00-product.md) |
| عقد واتساب | [`docs/01-whatsapp-contract.md`](docs/01-whatsapp-contract.md) |
| خط الوسائط والترميز | [`docs/02-media-pipeline.md`](docs/02-media-pipeline.md) |
| صيغة `.stkpack` | [`docs/03-pack-format.md`](docs/03-pack-format.md) |
| الأمان والخصوصية | [`docs/04-security.md`](docs/04-security.md) |
| الإعلانات والموافقة | [`docs/05-ads.md`](docs/05-ads.md) |
| الاختبارات | [`docs/05-testing.md`](docs/05-testing.md) |
| النشر وGoogle Play | [`docs/06-release.md`](docs/06-release.md) |
| الهوية | [`docs/07-branding.md`](docs/07-branding.md) |
| اللغات | [`docs/08-localization.md`](docs/08-localization.md) |
| الربح | [`docs/09-monetization.md`](docs/09-monetization.md) |
| المكتبة العامة واللوحة | [`docs/10-bundled-packs.md`](docs/10-bundled-packs.md) |
| قائمة المتجر | [`docs/store-listing.md`](docs/store-listing.md) |

---

## 🌍 English (summary)

**Sticker World** is an Android app (Kotlin, Jetpack Compose, Room, Hilt) for creating WhatsApp static, animated, and **voice** sticker packs locally — from photos, video, GIFs, and live recording — with Opus audio, `.stkpack` import/export, a hardened WhatsApp ContentProvider, a remote public library with offline catalog caching and resumable parallel downloads, plus a zero-dependency Node.js admin dashboard, bilingual landing page, and Docker deployment in `library-data/`.

Build with JDK 17 + Android SDK 36 + NDK 27.2; run `./scripts/run-checks.ps1` for quality gates and `./scripts/preflight-release.ps1` for a signed, 16KB-aligned Play AAB. See the docs table above for the full contract, security, and release guides.

---

## 📄 الترخيص

خاص — جميع الحقوق محفوظة. انظر [`LICENSE`](LICENSE). الأصول المضمّنة أصلية أو بترخيص يسمح بالتوزيع التجاري.  
WhatsApp علامة تجارية لـ Meta Platforms, Inc.، وهذا المشروع غير تابع لها ولا معتمد منها.
