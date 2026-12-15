---
name: Android Testing & Quality
description: Use when adding tests, contract tests, fuzzing, leak checks, macrobenchmarks, CI gates, or validating the WhatsApp pack contract and media output.
---

# الاختبارات والجودة

## متى تستخدم
- إضافة ميزة أو إصلاح خطأ.
- تغيير عقد provider أو صيغة الحزمة.
- التحقق من الأداء أو التسريبات.
- إعداد CI.

## الهرم

| المستوى | ما يُختبر | سرعة |
|---|---|---|
| Unit (JVM) | spec, budget, manifest, zip, Ogg CRC, clip math | ثوانٍ |
| Contract | أعمدة provider + `getType` + الترتيب | ثوانٍ |
| Integration | ترميز → فك → تحقق | ثوانٍ/دقيقة |
| UI (Compose) | تدفقات المستخدم | دقائق |
| Fuzz | ZIP/WebP/JSON | دقائق |
| Benchmark | بدء/تمرير/ترميز | دقائق |
| Manual | واتساب حقيقي | ساعات |

## اختبار العقد (إلزامي)

```kotlin
@Test fun `metadata columns are exact`() { /* انظر skill/whatsapp */ }

@Test fun `asset is served only when registered`() {
    assertNull(provider.openAssetFile(uri("stickers_asset/p1/../../secret"), "r"))
    assertNull(provider.openAssetFile(uri("stickers_asset/p1/unknown.webp"), "r"))
    assertNotNull(provider.openAssetFile(uri("stickers_asset/p1/001.webp"), "r"))
}

@Test fun `image data version changes when pack changes`() {
    val a = repo.pack("p1").imageDataVersion
    repo.addSticker("p1", sticker)
    val b = repo.pack("p1").imageDataVersion
    assertNotEquals(a, b)
}
```

## اختبارات الوسائط

- كل ترميز → فك → تحقق:
  - 512×512
  - النوع المتوقع (WebP/Opus)
  - الحجم ضمن الحد
  - المدة ضمن ±50ms
- Opus: `MediaExtractor` يقرأ `audio/opus` والمدة.
- golden images: solid / alpha / text / 1px edge.
- إلغاء في المنتصف: لا مقبض مسرّب ولا ملف جزئي.

## الاختبارات الوحدية المطلوبة

- `StickerSpecValidator`: كل مخالفة على حدة + حالات حدية (3/30، 100KB/500KB، 10s، 8ms).
- `BudgetFitter`: يصل للحد دائمًا أو يفشل بوضوح.
- `PackZipReader`: `..`، `/abs`، `C:`، NUL، تكرار، عملة، نسبة ضغط، عدد إدخالات.
- `FileNameSanitizer`: Unicode، مسافات، رموز، طول.
- `OggPageWriter`: CRC32، granule، pre-skip.
- `ClipMath`: تحويلات 512، دوران، RTL.

## Fuzz

- corpus صغير في `src/test/resources/fuzz/`.
- استخدم `jqwik` أو مولّد عشوائي بسيط + حدود.
- أي crash/OOM = فشل.
- شغّل على CI (دقيقتان).

## التسريبات

- LeakCanary في debug.
- سيناريو: فتح/إغلاق المحرر 20 مرة، تدوير، تبديل حزم، تصدير/استيراد.
- `StrictMode` (disk/network على Main).
- راقب native memory بعد 30 دقيقة.

## الأداء

- Macrobenchmark: `StartupTimingMetric`, `FrameTimingMetric`.
- Baseline Profile.
- قياسات: بدء، فتح محرر، ترميز 3s، تصدير 30.
- سجّل النتائج في `docs/05-testing.md`.

## CI

```yaml
- ./gradlew ktlintCheck detekt lintDebug testDebugUnitTest
- ./gradlew :benchmark:connectedCheck   # اختياري
- ./gradlew :app:assembleRelease
```

- فشل أي خطوة = فشل.
- احفظ `mapping.txt` و`native symbols`.
- تقرير اختبارات كـ artifact.

## مصفوفة الأجهزة

| API | لماذا |
|---|---|
| 26 | أدنى |
| 29 | Opus/Scoped storage |
| 33 | إشعارات/Photo Picker |
| 34 | Foreground types |
| 35 | 16KB |
| 36 | سلوكيات target |

+ جهاز 2GB + جهاز بلا GMS.

## قائمة واتساب اليدوية

- [ ] إضافة حزمة ثابتة.
- [ ] إضافة حزمة متحركة.
- [ ] إضافة حزمة بصوت.
- [ ] تحديث حزمة (إضافة ملصق) → يظهر التحديث.
- [ ] حزمة 30 ملصقًا.
- [ ] حزمة 3 ملصقات.
- [ ] Business.
- [ ] حذف التطبيق → الحزمة تختفي/تنكسر كما هو متوقع.
