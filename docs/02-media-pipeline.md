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
| مدة الفيديو | ≤ 60s (يقص إلى **7s** كحد أقصى للتطبيق؛ واتساب يسمح 10s) |
| إطارات الملصق | ≤ 300 |
| fps الافتراضي | 15 |
| ذاكرة العمل | ≤ 120MB |
| ذروة التطبيق | ≤ 200MB |

## WebP

### متحرك
- `WebPAnimEncoder` مع `minimize_size`.
- `loop_count = 0`.
- خلفية شفافة.
- تدفق: `addFrame(timestamp)` ثم `assemble()`.
- 512×512 حصرًا.

### ثابت
- lossless أولًا.
- lossy 90/80/70 عند الحاجة.
- ARGB_8888.

### الميزانية

الأولوية للسلاسة: ملصق 512px يُشاهد صغيرًا، فحركة 15 إطارًا/ثانية بجودة منخفضة تُقرأ أفضل من مقطع نظيف بـ6 إطارات.

```
الحد 500KB (هامش 8%)
  → المدة الكاملة حتى 7s
  → أعلى معدل إطارات ممكن (حتى 15fps)
  → خفض الجودة حتى 0
  → خفض الإطارات حتى 6fps
  → تقصير المدة (6، 5، 4، 3، 2.5s)
  → فشل واضح مع خيارات
```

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
| صورة | ImageDecoder + targetSize |
| فيديو | MediaMetadataRetriever.getScaledFrameAtTime |
| فيديو كبير | MediaCodec + ImageReader |
| GIF | Glide gifdecoder |
| WebP متحرك | libwebp decoder |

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
