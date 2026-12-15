# خط الوسائط

## نظرة

```
Uri → MediaProbe → FrameSource(Flow) → Editor → FrameRenderer(512)
    → StickerEncoder(WebP/Opus) → BudgetFitter → AtomicWrite → Validate
```

## الحدود

| المورد | الحد |
|---|---|
| أبعاد المصدر | ≤ 4096 |
| مدة الفيديو | ≤ 60s (قصّ اختياري داخل المحرر حتى **10s** كحد أقصى لواتساب) |
| إطارات الملصق | ≤ 300 |
| fps الافتراضي | 15 |
| ذاكرة العمل | ≤ 120MB |
| ذروة التطبيق | ≤ 200MB |

## WebP

### متحرك
- `WebPAnimEncoder` مع `minimize_size`، `method = 3`، `use_sharp_yuv = 1`،
  و`alpha_quality = 100`.
- `loop_count = 0`.
- خلفية شفافة (الوضع «كامل» يحافظ على أبعاد الفيديو دون قصّ).
- تدفق: `addFrame(timestamp)` ثم `assemble()`.
- 512×512 حصرًا، وطوابع زمنية على شبكة دقيقة (`15/12/10/8/6/5fps`).
- إطار المصدر يُفكّ عبر `MediaCodec` مع تحويل ألوان صحيح
  (BT.601/BT.709/BT.2020، limited/full range)، احترام `cropRect`، تدوير
  `KEY_ROTATION`، وتصغير 2×2 box filter إلى ≤1024px قبل الرسم على 512.
- `StickerCompositor` هو المصدر الوحيد للرسم: المحرر والمعاينة والترميز
  يستخدمون نفس التحويل (Fit/Fill + pinch/pan) ونفس طبقات النص.

### ثابت
- `WebPConfig` بـ`method = 6` و`use_sharp_yuv = 1`.
- lossless أولًا ثم lossy 90/80/70/60/50 عند الحاجة.
- ARGB_8888.

### الميزانية

الجودة أولًا: لا تُخفض الجودة إلى الصفر لإرضاء الحجم. لكل معدل إطارات حدّ
جودة أدنى، ثم يُخفض معدل الإطارات مع إعادة توزيع الميزانية، ولا تُقصّر المدة
إلا بعد استنفاد كل المستويات. القرار في `AnimatedEncodePlanner` (JVM نقي ومُختبر).

```
الحد 500KB (هامش 3%)
  → 15fps: جودة 86 → 46
  → 12fps: جودة 58 → 36
  → 10fps: جودة 46 → 28
  → 8fps:  جودة 38 → 22
  → 6fps:  جودة 30 → 20
  → 5fps:  جودة 24 → 18
  → تقصير تدريجي (× المتبقي من الحجم، بخطوة 250ms، بحد أدنى 0.8s)
  → فشل واضح مع خيارات
```

- التنبؤ بالتالي يستخدم نسبة التجاوز الفعلية (قفزة مباشرة بدل محاولات
  متسلسلة كثيرة) ويحافظ على 15fps إن أمكن بجودة مقبولة.

## المحرر

- قصّ الفيديو/GIF بنطاق زمني (حتى 10s؛ النافذة تنزلق تلقائيًا عند تجاوز الحد).
- معاينة تشغيل/إيقاف للمقطع المحدد (فيديو عبر إطارات مصغّرة، GIF عبر Movie).
- وضعان للإطار: **كامل** (Fit داخل مربع شفاف) أو **ملء** (قصّ مركزي)، مع
  pinch/pan.
- طبقات نص متعددة (حتى 12): نص متعدد الأسطر، 8 خطوط عربية/إنجليزية
  (Plex Arabic، Tajawal، Amiri، Lalezar، Inter، Poppins، Bebas، Lobster)،
  4 ألوان أساسية + حدود + ظل + خلفية + RTL/LTR/تلقائي + تدوير + تحجيم وسحب
  على اللوحة.
- المعاينة تُرسم بنفس `StickerCompositor` المستخدم عند الحفظ (WYSIWYG).

## Opus

```
48kHz mono 32kbps 20ms
OpusHead pre-skip 312
Ogg pages + CRC32
peak normalize −1 dBFS
قص ≤ 10s
```

- احتياطي: MediaCodec Opus + MediaMuxer(OGG).
- احتياطي ثانٍ: AAC/M4A مع فحص `edts`.

## المصادر

| المصدر | الأسلوب |
|---|---|
| صورة | ImageDecoder + targetSize (BitmapFactory fallback) |
| فيديو (ترميز) | MediaCodec + Image (YUV_420_888) + box downscale |
| فيديو (معاينة) | MediaMetadataRetriever.getScaledFrameAtTime |
| GIF (ترميز/معاينة) | android.graphics.Movie |
| WebP متحرك | libwebp decoder/encoder |

## الملكية

- كل `Bitmap` له مالك واحد.
- pool بسعة 3.
- المقابض الأصلية تُحرّر في `finally`.
- الإلغاء يُحرّر كل شيء.

## الأخطاء

| الخطأ | الرسالة |
|---|---|
| فيديو غير قابل للقراءة | «تعذّر قراءة هذا الفيديو. جرّب مقطعًا آخر.» |
| حجم كبير | «الملصق أكبر من الحد. سنقصّ المدة.» |
| ترميز فشل | «تعذّر إنشاء الملصق. جرّب جودة أقل.» |
| صوت طويل | «الصوت أطول من ١٠ ثوانٍ.» |
| ذاكرة | «الجهاز تحت ضغط. سنكمل بجودة أقل.» |

## الاختبارات

- golden images.
- Opus يقرأ بـ MediaExtractor.
- إلغاء في المنتصف.
- 30 إطارًا على جهاز 2GB.

## التنفيذ الحالي (M1)

- `core/native` يضم C++ + CMake + JNI، والمصادر في `third_party/` (تُجلب بالسكربت).
- المكتبات: `webp` + `webpdemux` + `libwebpmux` + `opus` ثابتة داخل `libsticker_codec.so`.
- واجهة JNI في `NativeCodec`، وغلاف Kotlin: `WebpAnimationEncoder` و`OpusOggEncoder`.
- `core/media` يطبّق ميزانية الحجم والتطبيع.
- بناء الأجهزة: 3 ABIs، وكل `.so` بمحاذاة صفحات 16KB.
- التحقق: `:core:native:connectedDebugAndroidTest` (5/5 على جهاز حقيقي) أو شاشة
  `CodecSelfTestActivity` في build الـ debug.
