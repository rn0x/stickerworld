# Sticker World

> **خطة التنفيذ الرسمية** — Android · Kotlin · Jetpack Compose
>
> **المجلد:** `C:\Users\rn0x\OneDrive\Documents\Default Project\App Sticker`
>
> **الحالة:** جاهز للتنفيذ (M0). هذه الخطة هي المصدر الوحيد للحقيقة.
>
> **آخر تحديث:** 2026-12-12

---

## 0. الملخص التنفيذي

**Sticker World** تطبيق Android لإنشاء وإدارة حزم ملصقات واتساب، بمعالجة محلية 100%:

| القدرة | التفصيل |
|---|---|
| إنشاء | صورة، كاميرا، فيديو، GIF، WebP متحرك، ملصق موجود |
| تحرير | لوحة 512×512، إزالة خلفية، حدود، ظل، نص عربي/إنجليزي، فلاتر، تحكم بالإطارات |
| صوت | تسجيل/استيراد/قص/تطبيع ثم ترميز **Opus** — مدعوم رسميًا داخل حزم واتساب |
| حزم | 3–30 ملصقًا، أيقونة 96×96، إيموجي + وصف إمكانية الوصول |
| واتساب | إضافة مباشرة (العادي + Business) + تحقق فعلي من الإضافة |
| نقل | استيراد/تصدير/مشاركة `.stkpack` مع تحصين كامل |
| جاهز | حزم مبدئية مضمّنة عالية الجودة |
| ربح | AdMob + إعلانات دائمة (لا شراء) |
| هوية | شعار + Splash احترافي، وضع نهاري/ليلي، 10 لغات |

### القرارات المعتمدة

| البند | القرار |
|---|---|
| الاسم | **Sticker World** (إنجليزي في كل اللغات) |
| Package | `com.rn0x.stickerworld` (namespace الكود `com.stickerworld.app`) |
| التوزيع | Google Play (AAB) + APK مباشر |
| الجمهور | عام (General Audience) — ليس للأطفال |
| الإعلانات | GMA Next-Gen + UMP، **ممنوعة داخل المحرر** |
| إزالة الإعلان | لا توجد — الإعلانات دائمة |
| اللغات | ar, en + es, pt, id, tr, fr, hi, ur, ru, de |
| المظهر | نهاري/ليلي/تلقائي + Material You اختياري |
| الحد الأدنى | Android 8.0 (API 26) |
| المعالجة | محلية 100% — لا سيرفر ولا رفع ولا حساب |

### المبادئ غير القابلة للتفاوض

1. لا رفع لأي صورة أو صوت. الشبكة للإعلانات فقط.
2. لا إعلانات في المحرر أو فوق زر «أضف إلى واتساب».
3. عقد واتساب مُقدّس: الأسماء والترتيب لا تتغير.
4. لا `ffmpeg-kit` (تقاعد وأُزيلت ثنائياته). محرك أصلي صغير: libwebp + libopus.
5. لا BLOBs في قاعدة البيانات. الملفات على القرص، الميتاداتا في Room.
6. لا `fallbackToDestructiveMigration`. كل ترحيل مكتوب ومُختبر.
7. لا عمل ثقيل على Main Thread. لا `GlobalScope`. لا `!!`.

---

## 1. الحقائق التقنية الموثّقة

المصدر: مستودع `WhatsApp/stickers` الرسمي (README أندرويد + عينة `StickerContentProvider`) ووثائق AdMob وPlay.

### 1.1 مواصفة الملصق

| العنصر | القاعدة |
|---|---|
| ثابت | WebP، **512×512 بالضبط**، ≤ 100 KB |
| متحرك | WebP متحرك، **512×512**، ≤ 500 KB، ≤ 10 ثوانٍ، كل إطار ≥ 8 ms |
| أول إطار | يجب أن يكون الصورة الكاملة (واتساب ينهي الحلقة عليه) |
| أيقونة الحزمة | ثابتة **96×96**، ≤ 50 KB |
| العدد | **3–30** لكل حزمة |
| الخلط | **ممنوع** خلط ثابت ومتحرك |
| الشفافية | إلزامية عمليًا + حد أبيض 8px مستحسن |
| الصوت | ملف واحد/ملصق، ≤ 1 MB، ≤ 10s، **Opus/Ogg** أو AAC/M4A بدون edit list |
| إصدار واتساب للصوت | Android **2.26.48.10+** |

> الصوت يُعرّف **داخل الحزمة** لكل ملصق، وليس ميزة منفصلة. الحزمة قد تخلط ملصقات بصوت وبدونه.

### 1.2 عقد ContentProvider

```text
content://<authority>/metadata
content://<authority>/metadata/<pack_identifier>
content://<authority>/stickers/<pack_identifier>
content://<authority>/stickers_asset/<pack_identifier>/<file_name>
```

**أعمدة `metadata` (حرفيًا وبهذا الترتيب):**

```
sticker_pack_identifier, sticker_pack_name, sticker_pack_publisher,
sticker_pack_icon, android_play_store_link, ios_app_download_link,
sticker_pack_publisher_email, sticker_pack_publisher_website,
sticker_pack_privacy_policy_website, sticker_pack_license_agreement_website,
image_data_version, whatsapp_will_not_cache_stickers, animated_sticker_pack
```

**أعمدة `stickers`:**

```
sticker_file_name, sticker_emoji, sticker_accessibility_text, sticker_sound_file_name
```

- `sticker_emoji`: حتى 3 إيموجي مفصولة بفاصلة.
- `sticker_sound_file_name`: فارغ/`null` إن لا صوت.
- `image_data_version`: **يتغير عند أي تعديل** وإلا لن يحدّث واتساب الحزمة.
- `getType`: `image/webp` للملصق، `image/png` للأيقونة، `audio/ogg` أو `audio/mp4` للصوت.
- المانيفست: `android:readPermission="com.whatsapp.sticker.READ"` + `exported="true"`.

### 1.3 الإضافة والتحقق

```kotlin
Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
    putExtra("sticker_pack_id", identifier)
    putExtra("sticker_pack_authority", authority)
    putExtra("sticker_pack_name", name)
}
```

التحقق:

```text
content://com.whatsapp.provider.sticker_whitelist_check/is_whitelisted?authority=..&identifier=..
content://com.whatsapp.w4b.provider.sticker_whitelist_check/is_whitelisted?authority=..&identifier=..
```

العمود `result`: `0` / `1` / `null` (إصدار قديم). لا تُظهر خطأ عند فشل الاستعلام.

### 1.4 ما تغيّر في 2026

| المعلومة | الأثر |
|---|---|
| دعم الصوت في حزم الطرف الثالث | الميزة الأساسية قابلة للتنفيذ رسميًا |
| تقاعد `ffmpeg-kit` وإزالة الثنائيات | محرك native مخصص (libwebp + libopus) |
| GMA Next-Gen SDK هو المفضّل | `ads-mobile-sdk` + UMP 4.x |
| Play يفرض targetSdk 36 (منذ 2026-08-31) | targetSdk = 36 |
| Play يفرض دعم صفحات 16 KB | `-Wl,-z,max-page-size=16384` |

---

## 2. النطاق

### 2.1 داخل v1.0

**الإنشاء:** معرض، كاميرا، فيديو، GIF، WebP متحرك، قالب نصي.
**المحرر:** 512×512، قص/تكبير/تدوير/قلب، إزالة خلفية (ML Kit + فرشاة)، حدود، ظل، نص RTL، فلاتر، تحكم بالإطارات، Undo/Redo، حفظ تلقائي للمسودة.
**الصوت:** تسجيل، استيراد، موجة، قص، تطبيع، Opus، إرفاق فردي/جماعي.
**الحزم:** إنشاء/تسمية/ترتيب/حذف، أيقونة، إيموجي، وصف وصول، فحص صارم، منع الخلط.
**واتساب:** إضافة، تحقق، دعم Business، تحذير إصدار الصوت.
**النقل:** `.stkpack` تصدير/استيراد/مشاركة + نسخ احتياطي كامل (v1.1).
**المكتبة:** حزمي + الجاهزة + الأخيرة، بحث، مفضلة.
**الربح:** Banner/Native/Interstitial محدود، إعلانات دائمة بلا شراء.
**النظام:** 10 لغات، RTL، نهاري/ليلي، Splash، إشعارات اختيارية، تشخيص.

### 2.2 خارج v1.0

- حساب/مزامنة سحابية.
- متجر حزم أونلاين.
- iOS.
- تصدير Telegram/Signal (نجهّز `PackExporter` للتوسع).
- محرر فيديو كامل.

---

## 3. الهوية البصرية وتجربة المستخدم

### 3.1 الاسم والشعار

- **الاسم:** Sticker World.
- **الشعار:** فقاعة حوار مربعة بزوايا دائرية، طرفها السفلي يتحول إلى **موجة صوت**؛ بداخلها حرف W سلبي المساحة.
- **الفكرة:** «ملصق + صوت + عالم». بسيط، يعمل 16×16px، ويقرأ بوضوح في الأيقونة التكيفية.
- **الملفات:** `brand/logo.svg`, `brand/logo-mark.svg`, `brand/splash.svg`, `brand/icon-foreground.svg`.

### 3.2 الألوان

| الرمز | نهاري | ليلي |
|---|---|---|
| Primary | `#6C4DF6` | `#9B85FF` |
| Secondary | `#00B8AD` | `#3EE0D4` |
| Accent | `#FFB020` | `#FFC55C` |
| Background | `#FBFAFF` | `#0B0B12` |
| Surface | `#FFFFFF` | `#15151F` |
| SurfaceVariant | `#F0EDFF` | `#1F1F2E` |
| Error | `#D92D20` | `#FF5A5F` |
| OnBackground | `#14121F` | `#F5F3FF` |

- تدرّج العلامة: `#6C4DF6 → #00D4C8` بزاوية 135°.
- Material You: خيار «ألوان النظام» (Android 12+) مع الحفاظ على التدرّج في الشعار.
- تباين AA على الأقل، و`dynamicColor` لا يكسر حالة النجاح/الخطأ.

### 3.3 الخطوط

- عربي: **IBM Plex Sans Arabic** (OFL).
- لاتيني: **Inter** (OFL).
- أوزان: 400/500/600/700. تُضمّن مع `OFL.txt`.
- أحجام: Display 32/40، Title 22، Body 16، Label 14، Caption 12. سطور 1.4–1.6.

### 3.4 Splash

- استخدام **AndroidX SplashScreen** (لا Activity مخصصة).
- خلفية: تدرّج العلامة في الوضعين (أيقونة بيضاء).
- الأيقونة: الشعار داخل دائرة 192dp مع `windowSplashScreenAnimatedIcon`.
- المدة: ≤ 800ms. لا انتظار شبكة. إن احتاج التطبيق تحميلًا → skeleton، لا شاشة سوداء.
- `postSplashScreenTheme` ينتقل مباشرة للمحتوى.
- APK على Android < 12: نفس الشكل عبر `Theme.SplashScreen` backport.

### 3.5 تجربة الاستخدام

| المبدأ | التنفيذ |
|---|---|
| سرعة | فتح المحرر ≤ 400ms، لا حواجز |
| وضوح | خطوة واحدة لكل شاشة، زر أساسي واحد |
| أمان | Undo لكل حذف (Snackbar 5 ثوانٍ) |
| استمرارية | حفظ تلقائي للمسودة + استعادة عند العودة |
| صدق | مقياس حجم حقيقي + سبب الرفض + ما يجب فعله |
| لمس | أهداف ≥ 48dp، Haptics خفيفة |
| حركة | 150–250ms، `spring`، احترام «تقليل الحركة» |
| وصول | TalkBack، تكبير الخط، تباين، `contentDescription` لكل أيقونة |
| RTL | LayoutDirection تلقائي + أيقونات `autoMirrored` |
| أخطاء | رسالة بشرية + إجراء واحد واضح + «تفاصيل» |

### 3.6 الشاشات

1. **Splash**
2. **Onboarding** (3 خطوات، تخطي)
3. **الرئيسية:** زر إنشاء كبير، آخر الحزم، حالة الإضافة، بانر سفلي
4. **المكتبة:** حزمي / الجاهزة / الأخيرة + بحث
5. **إنشاء:** اختيار المصدر مع شرح
6. **المحرر:** Canvas + Dock أدوات + مقياس حجم + معاينة
7. **الصوت:** موجة + قص + تطبيع
8. **تفاصيل الحزمة:** شبكة، ترتيب، أيقونة، إضافة/تصدير/مشاركة
9. **الاستيراد:** منتقي + تقرير تحقق
10. **الإعدادات:** اللغة، المظهر، الجودة، الإعلانات، الخصوصية، التخزين
11. **حول/قانوني:** الإصدار، التراخيص، الخصوصية، حذف البيانات

---

## 4. المعمارية

### 4.1 الوحدات

```
app/
core/
  common/          # Result, dispatchers, file utils, logging
  model/           # Pack, Sticker, SoundClip, SpecViolation
  designsystem/    # Theme, type, components, RTL
  database/        # Room + DAOs + migrations
  datastore/       # settings, entitlement, ad caps
  media/           # Kotlin facade: decoders, encoders, probe
  native/          # C++: libwebp, libopus, JNI
  sticker-spec/    # pure JVM rules + validator + budget fitter
  pack-format/     # .stkpack manifest, zip, hardening
  whatsapp/        # provider, intents, whitelist, version checks
  ads/             # AdGateway, UMP, composables
data/              # repositories
domain/            # use cases
feature/
  home/ library/ editor/ audio/ packdetail/ importexport/ discover/ settings/
benchmark/
build-logic/
```

**الاعتمادات:** `feature → domain → data → core`. `core:native` لا يعرف UI. `core:sticker-spec` بلا Android.

### 4.2 تدفق الإنشاء

```
Source(Uri) → MediaProbe → FrameSource(Flow<Frame>)
  → EditorState (قص/فلاتر/نص) → FrameRenderer(512) 
  → StickerEncoder (streaming WebP/Opus)
  → BudgetFitter → AtomicWriter → StickerValidator
  → Room + filesDir/packs/<packId>/
```

### 4.3 قواعد الحالة

- `StateFlow<UiState>` + أحداث `sealed interface`.
- ViewModel لا يحتفظ بـ Context/View.
- `SavedStateHandle` للتنقل والحالة الحرجة.
- مسودة المحرر على القرص، لا في الذاكرة فقط.
- عمليات طويلة في WorkManager مع تقدّم وإلغاء.

---

## 5. الحزمة التقنية

### 5.1 خط الأساس (قابل للبناء محليًا)

البيئة المحلية المكتشفة:

- JDK **17.0.21** (Corretto).
- Android SDK: `C:\Android\sdk` — platforms **35, 36**، build-tools 34/35.
- Gradle 8.9 مثبت، لكن المشروع سيستخدم **Wrapper**.
- NDK **غير مثبت** → `scripts/bootstrap.ps1` يثبّته.
- adb متاح.

| المكوّن | الإصدار |
|---|---|
| Gradle | 8.13 (wrapper) |
| AGP | 8.11.1 |
| Kotlin | 2.2.0 |
| KSP | 2.2.0-2.0.2 |
| Compose BOM | 2025.06.01 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 26 |
| JDK | 17 |
| NDK | 27.2.12479018 |

> **مسار الترقية (اختياري بعد M1):** AGP 9.x + Kotlin 2.5 + Compose 2026.x + compileSdk 37.1. لا تُرقّي قبل أن يعمل MVP واختباراته. تُوثّق الترقية في ADR.

### 5.2 المكتبات

| المجال | المكتبة |
|---|---|
| UI | Compose + Material 3 + Navigation (type-safe) |
| DI | Hilt + KSP |
| DB | Room + KSP (schemas) |
| Prefs | DataStore |
| JSON | kotlinx.serialization |
| صور | Coil 3 |
| فيديو | Media3 (preview/trim) |
| صوت | AudioRecord + libopus |
| تقسيم | ML Kit Subject Segmentation (اختياري + fallback) |
| إعلانات | GMA Next-Gen + UMP 4.x |
| اختبارات | JUnit + MockK + Turbine + Robolectric + Compose UI + Macrobenchmark |
| جودة | ktlint + detekt + Android Lint (fatal) |

---

## 6. خط الوسائط

### 6.1 المحرك الأصلي

- `libwebp 1.6` (BSD) — `WebPAnimEncoder` + `WebPAnimDecoder` + ترميز ثابت.
- `libopus 1.5` (BSD) — ترميز 48kHz mono 32kbps + كاتب Ogg.
- JNI رقيق: `createEncoder / addFrame / assemble / release`.
- **16 KB pages:** `-Wl,-z,max-page-size=16384` إلزامي.
- ABIs: `arm64-v8a`, `armeabi-v7a`, `x86_64`.
- التحقق من SHA-256 للاعتماديات في `scripts/fetch-native-deps.ps1`.

### 6.2 الترميز

**WebP متحرك:**
- `WebPAnimEncoderOptions.minimize_size = 1`, `loop_count = 0`, خلفية شفافة.
- إضافة الإطارات **تدفقيًا** — لا نجمع 30 Bitmap.
- 12–15 fps افتراضيًا، مدة الإطار ≥ 8ms.
- إعادة استخدام buffer واحد.

**WebP ثابت:**
- lossless أولًا → إن > 100KB: lossy 90 → 80 → 70.

**Opus/Ogg:**
- 48kHz mono 32kbps، إطارات 20ms.
- `OpusHead` (pre-skip 312) + `OpusTags` + صفحات + CRC32.
- تطبيع peak إلى −1 dBFS، قصّ ≤ 10s.
- احتياطي: MediaCodec Opus + MediaMuxer(OGG) مع تحقق.
- احتياطي أخير: AAC/M4A مع فحص `edts`؛ إن وُجد → Opus.

**BudgetFitter:**

```text
(fps=15, q=80) → إن تجاوز:
 1) قلّل الإطارات (حد أدنى 8fps/6 إطارات)
 2) قلّل الجودة (حتى 50)
 3) قلّص المدة (حتى 1.5s)
إن فشل → شاشة "قلّل المدة" مع شريط قص
```

### 6.3 المصادر

| المصدر | الأسلوب |
|---|---|
| صورة | `ImageDecoder` بـ targetSize=512 |
| فيديو | `MediaMetadataRetriever.getScaledFrameAtTime` |
| فيديو (تحسين) | MediaCodec + ImageReader + libyuv |
| GIF | Glide `gifdecoder` (Apache-2) |
| WebP متحرك | libwebp `WebPAnimDecoder` |

### 6.4 الذاكرة

- إطار 512² ARGB = 1MB. الذروة المستهدفة ≤ 200MB.
- `BitmapPool` بسعة 3 + ملكية واضحة.
- فك بدقة مصغّرة، لا فك 4K ثم تصغير.
- كل codec/cursor/descriptor في `use` أو `finally`.

---

## 7. تكامل واتساب

### 7.1 المانيفست

```xml
<provider
    android:name=".whatsapp.StickerContentProvider"
    android:authorities="${applicationId}.stickercontentprovider"
    android:enabled="true"
    android:exported="true"
    android:readPermission="com.whatsapp.sticker.READ" />
```

`noCompress` للأصول: `webp`, `opus`, `m4a`, `png`.

### 7.2 التنفيذ الديناميكي

- UriMatcher عام: `metadata`, `metadata/*`, `stickers/*`, `stickers_asset/*/*`.
- تحقق من `Binder.getCallingUid()` → حزمة ∈ {`com.whatsapp`, `com.whatsapp.w4b`}.
- اقرأ `packId` من cache/Room، وتأكد أن `fileName` مسجّل في DB.
- `canonicalPath` تحت `filesDir/packs/<packId>/` حصرًا.
- `AssetFileDescriptor(ParcelFileDescriptor.open(file, MODE_READ_ONLY), 0, length)`.

### 7.3 `image_data_version`

`sha256(manifest-canvas).take(16)` ويتغير عند أي تعديل في: الملصقات، الترتيب، الصور، الأصوات، الأيقونة، الاسم، الناشر.

### 7.4 الحالات

| الحالة | السلوك |
|---|---|
| واتساب غير مثبت | زر معطّل + رابط المتجر |
| Business فقط | عرض خيار الإضافة له |
| إصدار قديم | تحذير أن الصوت سيُتجاهل |
| رفض المستخدم | إعادة الفحص عند العودة |
| فشل whitelist | حالة «غير معروفة» بلا خطأ |
| حزمة غير صالحة | منع + أول 3 مخالفات |

---

## 8. صيغة الحزمة

### 8.1 `.stkpack` (ZIP)

```
manifest.json
icons/tray.png
stickers/001.webp
sounds/001.opus
previews/001.png
LICENSE.txt
CREDITS.json
checksums.sha256
```

```json
{
  "format": "stickerworld.pack",
  "formatVersion": 1,
  "id": "uuid",
  "identifier": "stw_ab12cd34",
  "name": "Reactions Vol. 1",
  "publisher": "Sticker World",
  "animated": false,
  "createdAt": "2026-12-12T10:00:00Z",
  "appVersion": "1.0.0",
  "tray": "icons/tray.png",
  "stickers": [
    { "file": "stickers/001.webp", "emoji": ["😂"], "accessibility": "...",
      "sound": "sounds/001.opus", "sha256": "...", "width": 512, "height": 512,
      "bytes": 41234, "durationMs": 0 }
  ],
  "links": { "publisherEmail": "...", "privacy": "...", "license": "..." }
}
```

### 8.2 تحصين الاستيراد

| الخطر | الإجراء |
|---|---|
| Zip Slip | رفض `..` و`/` المطلق و`\` و`C:` وNUL والأسماء > 128 |
| Zip bomb | 64MB أرشيف، 4MB/إدخال، 128MB فك، نسبة ≤ 100:1، ≤ 200 إدخال |
| تكرار | مقارنة case-insensitive |
| مشفّر/symlink | رفض |
| امتداد غريب | سماح فقط webp/png/opus/m4a/json/txt |
| صورة ملغومة | bounds أولًا، ≤ 4096، ثم إعادة ترميز 512 |
| صوت غير متوافق | sniff + فك المدة + إعادة ترميز |
| تلاعب | SHA-256 + `checksums.sha256` |
| كتابة جزئية | staging → تحقق → `rename` ذري |

### 8.3 التصدير
- SAF `ACTION_CREATE_DOCUMENT` + MIME `application/vnd.stickerworld.pack+zip`.
- مشاركة: `FileProvider` + `ACTION_SEND` + `ClipData` + grant.
- تنظيف الملفات المؤقتة.

---

## 9. البيانات

```sql
CREATE TABLE packs (
  id TEXT PRIMARY KEY,
  identifier TEXT NOT NULL UNIQUE,
  name TEXT NOT NULL,
  publisher TEXT NOT NULL,
  animated INTEGER NOT NULL,
  tray_file TEXT NOT NULL,
  image_data_version TEXT NOT NULL,
  source TEXT NOT NULL,          -- BUNDLED | IMPORTED | CREATED
  sort_index INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  added_to_whatsapp INTEGER NOT NULL DEFAULT 0,
  added_to_business INTEGER NOT NULL DEFAULT 0,
  last_checked_at INTEGER
);

CREATE TABLE stickers (
  id TEXT PRIMARY KEY,
  pack_id TEXT NOT NULL REFERENCES packs(id) ON DELETE CASCADE,
  file_name TEXT NOT NULL,
  sound_file_name TEXT,
  emojis TEXT NOT NULL DEFAULT '',
  accessibility_text TEXT,
  width INTEGER NOT NULL,
  height INTEGER NOT NULL,
  bytes INTEGER NOT NULL,
  duration_ms INTEGER NOT NULL DEFAULT 0,
  frame_count INTEGER NOT NULL DEFAULT 1,
  sort_index INTEGER NOT NULL,
  created_at INTEGER NOT NULL,
  UNIQUE(pack_id, file_name)
);
```

```
filesDir/
├─ packs/<packId>/{tray.png, stickers/*.webp, sounds/*.opus}
├─ bundled/            # أو assets مباشرة
└─ cache/{drafts,exports,import}/
```

- `allowBackup="false"` + `dataExtractionRules`.
- `exportSchema=true` + كل ترحيل مُختبر.
- عند تلف DB: نسخ احتياطي للملف + إعادة تهيئة + تنبيه.

---

## 10. الربح: الإعلانات

### 10.1 الإعلانات

- **GMA Next-Gen:** `com.google.android.libraries.ads.mobile.sdk:ads-mobile-sdk` (الهدف).
  - **البداية الفعلية:** `play-services-ads:24.6.0` للاستقرار، ثم الانتقال في M6 بعد التحقق (انظر `docs/adr/0004-ads.md`).
- **UMP:** `com.google.android.ump:user-messaging-platform:4.0.0`.
- تراجع: `play-services-ads:25.x` إن لزم.
- التهيئة على خيط خلفي + الموافقة قبل أي تحميل.

| الموضع | القاعدة |
|---|---|
| Banner adaptive | أسفل الرئيسية/المكتبة |
| Native | كل 6 بطاقات في «الجاهزة» |
| Interstitial | بعد التصدير الثالث، ≥ 3 دقائق بين مرتين |
| Rewarded | اختياري: حزمة مميزة 24 ساعة |
| App Open | **ممنوع** |
| المحرر / زر الإضافة | **ممنوع قطعيًا** |

### 10.2 الامتثال

- Data safety: معرّفات الجهاز لأغراض الإعلان.
- إقرار الإعلانات = نعم، الفئة عامة، ليس للأطفال.
- `tagForChildDirectedTreatment(false)` + `maxAdContentRating` مناسب.
- سياسة خصوصية منشورة (مطلوبة أيضًا في `contents.json`).
- لا نقرات محفّزة، لا إعلان يغطي زرًا، لا إعلان داخل Canvas.

---

## 11. اللغات

| اللغة | القيمة | اتجاه |
|---|---|---|
| العربية | `ar` | RTL |
| الإنجليزية (افتراضي) | `en` | LTR |
| الإسبانية | `es` | LTR |
| البرتغالية | `pt` | LTR |
| الإندونيسية | `id` | LTR |
| التركية | `tr` | LTR |
| الفرنسية | `fr` | LTR |
| الهندية | `hi` | LTR |
| الأردية | `ur` | RTL |
| الروسية | `ru` | LTR |
| الألمانية | `de` | LTR |

- كل النصوص في `strings.xml` + `plurals` — لا نصوص في الكود.
- اختيار اللغة داخل التطبيق عبر `AppCompatDelegate.setApplicationLocales` + دعم إعدادات النظام (Android 13+).
- أرقام/تواريخ بـ `Locale` الحالي، مع `NumberFormat` للعربية الغربية.
- أيقونات `autoMirrored` حيث يلزم.
- خطة ترجمة: CSV/PO مع سياق وحد أقصى للطول + مراجعة بشرية للعربية.

---

## 12. الأمان والخصوصية

| التهديد | الدفاع |
|---|---|
| حزمة ملغومة | تطبيع مسارات + staging + رفض مطلق |
| Zip bomb | حدود + عدّاد بايت أثناء الفك |
| وسائط خبيثة | فك مُحدّث + حدود أبعاد + إعادة ترميز + fuzz |
| Provider مكشوف | صلاحية + فحص UID + مسار قانوني |
| انتحال حزمة | فحص UID→packages |
| Intent hijack | FileProvider + grant + ClipData |
| نسخ احتياطي | `allowBackup=false` |
| EXIF/GPS | إعادة ترميز كل صورة |
| سجلات | لا مسارات/محتوى في release |
| WebView/كود ديناميكي | غير موجود |
| تتبع | UMP + لا analytics |

- `usesCleartextTraffic=false` + `network_security_config`.
- `PendingIntent` immutable.
- `exported` صريح لكل مكوّن.
- R8 + `mapping.txt` + `-keep` دقيق.
- فحص تبعيات (OSV) + تثبيت إصدارات + checksums.
- شاشة خصوصية + «احذف كل بياناتي».

---

## 13. معالجة الأخطاء

- `sealed interface AppResult<out T>` + تصنيف الأخطاء.
- كل عملية خارجية داخل `runCatching` + رسالة بشرية + «تفاصيل».
- Workers: `retry()` للعابر، `failure()` للدائم.

| السيناريو | السلوك |
|---|---|
| صلاحية مرفوضة | شرح + إعدادات (Photo Picker بلا صلاحية) |
| ميكروفون مرفوض | بديل: استيراد ملف صوت |
| فيديو تالف/DRM | رسالة + اقتراح آخر |
| فيديو طويل | قص تلقائي 7s + إشعار |
| ذاكرة منخفضة | تقليل fps + استئناف |
| فشل ترميز | إعادة بجودة أقل مرة ثم خطأ واضح |
| حجم > الحد | شاشة قص |
| تخزين ممتلئ | فحص مسبق + رسالة |
| استيراد فاشل | تقرير أول 3 مخالفات |
| أقل من 3 | منع + «أضف N» |
| خلط ثابت/متحرك | منع + خيار «حوّل الكل» |
| واتساب غير مثبت | زر معطّل + متجر |
| رفض واتساب | تشخيص مواصفة |
| DB تالفة | نسخ + إعادة تهيئة |
| انقطاع شبكة | لا تأثير على الإنشاء |
| دوران/تغيير لغة | ViewModel/SavedState |
| قتل العملية | استعادة مسودة |

---

## 14. الأداء والذاكرة

| المقياس | الهدف |
|---|---|
| بدء بارد | ≤ 1.5s |
| فتح المحرر | ≤ 400ms |
| صورة → ثابت | ≤ 300ms |
| فيديو 3s → متحرك | ≤ 2.5s |
| صوت 10s | ≤ 800ms |
| تصدير 30 ملصقًا | ≤ 10s |
| تمرير | 60fps (jank < 1%) |
| ذاكرة ذروة | ≤ 200MB |
| تسريبات | 0 بعد 30 دقيقة |

قائمة منع التسريب: انظر `docs/04-security.md` و`skills/android-testing-quality`.

- Baseline Profile + Macrobenchmark + R8 + resource shrinking.
- Coil بحدود ذاكرة/قرص، لا صور كاملة في القوائم.
- WorkManager للمهام الطويلة (نوع `dataSync`).

---

## 15. الاختبارات

| المستوى | التغطية |
|---|---|
| Unit | validator, budget fitter, manifest, zip reader, Ogg CRC, clip math |
| Contract | أعمدة provider حرفيًا + `getType` + الترتيب |
| Integration | ترميز → فك → تحقق 512/الحجم/المدة |
| UI | Compose: إنشاء، إضافة، رفض، استيراد فاشل |
| Fuzz | ZIP، WebP headers، JSON، أسماء |
| Benchmark | بدء، تمرير، ترميز |
| Manual | واتساب حقيقي: إضافة/تحديث/صوت/حذف |

مصفوفة الأجهزة: API 26, 29, 33, 34, 35, 36 + جهاز 2GB + جهاز بلا خدمات Google.

---

## 16. الإصدار

### 16.1 Play

- AAB + Play App Signing + targetSdk 36 + 64-bit + 16KB pages.
- Data safety + Content rating + Ads declaration.
- سياسة خصوصية عامة + رابط في التطبيق و`contents.json`.
- لقطات (عربي/إنجليزي) + Feature graphic + فيديو.
- Internal → Closed → Staged 5% → 20% → 50% → 100%.
- Pre-launch report + Android vitals.

### 16.2 APK

- Universal APK موقّع من نفس مفتاح الرفع (نفس `applicationId`).
- يُنشر على موقع/GitHub Releases مع SHA-256.
- ملاحظة: مستخدم Play يتحدّث عبر Play؛ مستخدم APK يتحدّث يدويًا.
- تحذير للمستخدم: تثبيت APK من خارج المتجر.

---

## 17. المراحل

| المرحلة | المخرجات | معيار الإنجاز | التقدير |
|---|---|---|---|
| **M0** | Gradle + وحدات + CI + ثيم + تنقل + Splash | `assembleDebug` + CI أخضر | 3–5 أيام |
| **M1** | محرك WebP/Opus + اختبارات ذهبية | ترميز 512/≤500KB + Opus يقرأ | 1–2 أسبوع |
| **M2** | spec + Room + provider + intent + whitelist | إضافة حزمة في واتساب حقيقي | 1–2 أسبوع |
| **M3** | محرر صورة/فيديو/GIF + budget fitter | ملصق من فيديو 3s | 2 أسابيع |
| **M4** | صوت + ربط + تحقق | ملصق بصوت يعمل في واتساب | 1 أسبوع |
| **M5** | `.stkpack` + استيراد/تصدير/مشاركة | استيراد حزمة خارجية | 1 أسبوع |
| **M6** | AdMob + UMP + إعدادات | إعلان بعد الموافقة | 1 أسبوع |
| **M7** | تحصين + fuzz + benchmark + QA | لا crash/leak | 1–2 أسبوع |
| **M8** | أصول المتجر + AAB + APK + طرح | نشر 100% | 3–5 أيام |

**الإجمالي:** 9–12 أسبوعًا لمطوّر واحد مع OpenCode.

---

## 18. تجهيز OpenCode (منفّذ)

| الملف | الدور |
|---|---|
| `AGENTS.md` | قواعد إلزامية + أوامر |
| `opencode.json` | إعداد المشروع + صلاحيات + وكلاء |
| `.opencode/agents/*` | architect / qa / security |
| `.opencode/skills/*` | 8 مهارات تخصصية |
| `docs/*` | العقد، الوسائط، الصيغة، الأمان، الاختبار، النشر، الهوية، اللغات، الربح |
| `scripts/*` | bootstrap / build / install / checks / verify-pack / fetch-native |
| `brand/*` | شعار وSplash (SVG) |
| `gradle/libs.versions.toml` | مصدر الإصدارات |

راجع `README.md` للبدء، و`docs/00-product.md` للنطاق التفصيلي.

---

## 19. المخاطر

| المخاطرة | التخفيف |
|---|---|
| تغيّر مواصفة واتساب | اختبار عقد + متابعة المستودع الرسمي |
| بناء libwebp/libopus | سكربت + checksums + CI + 4 ABIs |
| أداء فيديو على أجهزة ضعيفة | MediaMetadataRetriever + fps منخفض + trim |
| ML Kit يحتاج Play services | fallback فرشاة + إخفاء ذكي |
| سياسة إعلانات | لا إعلانات في المحرر + UMP + Data safety |
| حجم APK | ABI splits + نموذج عند الطلب + R8 |
| حقوق الحزم | أصول أصلية/CC0 + سجل تراخيص |
| اسم عام/تشابه | فحص العلامة + `applicationId` فريد |

---

## 20. القرارات المتبقية

1. أصول الحزم الجاهزة: تصميم داخلي أم شراء/CC0؟
2. بريد/موقع الناشر وسياسة الخصوصية (روابط حقيقية قبل النشر).
3. هل نضيف Rewarded لحزم مميزة أم لا؟
4. هل نفعّل ML Kit (يزيد الحجم) أم الفرشاة فقط في v1؟
5. مفتاح التوقيع: من يدير keystore؟
