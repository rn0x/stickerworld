---
name: Sticker Media Pipeline
description: Use when working on image/video/GIF decoding, animated WebP encoding, Opus audio, libwebp/libopus JNI, size budget fitting, trimming, or media memory/performance.
---

# خط وسائط الملصقات

## متى تستخدم
- إضافة مصدر إطارات جديد.
- تعديل الترميز أو الجودة أو الحجم.
- مشكلة OOM أو بطء أو Choppy animation.
- صوت لا يُقبل في واتساب.
- بناء `core:native`.

## قواعد صلبة

1. **ممنوع FFmpeg/ffmpeg-kit.** المحرك: libwebp + libopus فقط.
2. الترميز **تدفقي**: لا تجمع كل الإطارات في الذاكرة.
3. 512×512 فقط. لا «نصدّر 1024 ثم نصغّر».
4. كل `Bitmap` مؤقت يُعاد تدويره أو يُعاد استخدامه.
5. كل عمليات NDK تُحرّر في `finally` (مقبض الترميز، المخزن).
6. 16 KB page size إلزامي:
   `-Wl,-z,max-page-size=16384`.

## WebP

### متحرك

```kotlin
WebPAnimEncoderOptions options = ...;
options.minimize_size = 1;
options.anim_params.loop_count = 0;   // لانهائي
options.anim_params.bgcolor = 0x00000000; // شفاف
```

- أضف الإطارات بـ `WebPAnimEncoderAdd(enc, &pic, timestampMs, &config)`.
- `timestampMs` تصاعدي.
- مدة الإطار = الفرق بين الطوابع، والحد الأدنى 8ms.
- `assemble` عند النهاية → `WebPMemoryWriter`.
- الجودة: ابدأ 80، `method` 4–6 (أعلى = أبطأ/أصغر).
- استخدم `alpha_quality` و`alpha_filtering` بحذر: الشفافية تستهلك الحجم.
- `kmax`/keyframes: اتركها افتراضية إن لم تقِس.

### ثابت

- جرّب lossless.
- إن > 100KB: lossy 90 → 80 → 70.
- لا تعِد ترميز صورة شفافة إلى JPEG.

## Opus/Ogg

```
sample rate 48000, mono, bitrate 32000, frame 20ms
OpusHead: version 1, channels 1, pre-skip 312, input rate 48000, gain 0, mapping 0
OpusTags: vendor "StickerWorld", no comments
```

- كل صفحة Ogg: `capture pattern "OggS"`, version 0, header type, granule position, serial, sequence, CRC32, segments.
- احسب granule position بعدد العينات 48kHz.
- لا تضع edit list (لا ينطبق على Ogg، لكنه ينطبق على M4A).
- تحقق أن `MediaExtractor` يقرأ المدة والصيغة.

### مسار احتياطي
1. `MediaCodec` `audio/opus` + `MediaMuxer(OGG)` ثم تحقق.
2. `AAC`/M4A عبر MediaMuxer، ثم افحص وجود `edts`؛ إن وُجد → عُد إلى Opus.

## الميزانية

```kotlin
data class EncodeBudget(
    val maxBytes: Int,
    val maxDurationMs: Int = 10_000,
    val maxFrames: Int = 300,
)

data class EncodeTuning(
    val fps: Int = 15,
    val quality: Int = 80,
    val durationMs: Int,
)
```

التسلسل:
1. fps=15/q=80.
2. إن تجاوز: احذف إطارًا من كل اثنين (حد أدنى 8fps و6 إطارات).
3. ثم q −10 حتى 50.
4. ثم قصّ المدة 90% حتى 1.5s.
5. إن فشل: أعد `SpecViolation.TooLarge` مع خيارات للمستخدم.

- كل تجربة تُنتج إلى `ByteArray` أو temp؛ لا تتراكم.
- `ensureActive()` بين الإطارات.
- أبلِغ عن التقدّم (frame/total) للواجهة.

## المصادر

| النوع | الطريقة | ملاحظة |
|---|---|---|
| صورة | `ImageDecoder` + targetSize | يدعم HEIC/AVIF |
| فيديو | `MediaMetadataRetriever.getScaledFrameAtTime` | بسيط وموثوق |
| فيديو كبير | MediaCodec + ImageReader + libyuv | فقط إن لزم |
| GIF | Glide `gifdecoder` | استخدم `StandardGifDecoder` |
| WebP متحرك | `WebPAnimDecoder` | لا يوجد بديل موثوق |

- اختبر مقاطع 4K/60fps وهواتف 2GB.
- لا تفك الفيديو بدقة كاملة ثم تصغّر.
- الفيديو الطويل: قصّ فوري إلى 10s مع إشعار.

## الأداء

- 512² ARGB = 1MB. ذروة العمل ≤ 120MB.
- `BitmapPool` بسعة 3، وإعادة استخدام Canvas.
- `inBitmap` حيث يدعم.
- لا `Bitmap.createScaledBitmap` متكرر؛ ارسم بـ `Canvas` مع `Paint(FILTER_BITMAP_FLAG)`.
- شغّل الترميز على `Dispatchers.Default`، والملفات على `Dispatchers.IO`.
- `onTrimMemory` يفرّغ الـ pool.

## الاختبارات

- كل ترميز → فك → تحقق 512، النوع، الحجم، المدة.
- Opus: `MediaExtractor` + مدة ضمن ±50ms.
- Golden tests: صور مرجعية صغيرة (solid, alpha, text) بأحجام متوقعة تقريبًا.
- اختبار إلغاء في منتصف الترميز لا يسرّب مقبضًا.
- Benchmark: 3s video → Sticker على جهاز متوسط ≤ 2.5s.

## أخطاء شائعة

| المشكلة | السبب | الحل |
|---|---|---|
| حجم 1.2MB | fps مرتفع/شفافية معقدة | خفّض fps ثم q |
| وميض | أول إطار ناقص | اجعل الإطار الأول كاملًا |
| خلفية سوداء | alpha غير مفعّل | `ARGB_8888` + فك PNG/WebP |
| الصوت صامت | pre-skip/CRC خطأ | أعد كتابة صفحات Ogg |
| رفض الصوت | `.m4a` edit list | استخدم Opus |
| ANR | عمل على Main | انقل للتشتيت |
| native crash | مقبض محرّر مرتين | حالة واضحة + `release` idempotent |

## مراجع
- `references/encoding-api.md`
- `docs/02-media-pipeline.md`
