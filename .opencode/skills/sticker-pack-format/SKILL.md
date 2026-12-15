---
name: Sticker Pack Format
description: Use when reading or writing .stkpack files, changing the manifest schema, importing/exporting/sharing packs, or hardening archive handling against zip bombs and path traversal.
---

# صيغة حزمة `.stkpack`

## متى تستخدم
- إضافة/تعديل حقل في `manifest.json`.
- استيراد أو تصدير أو مشاركة حزمة.
- تغيير `formatVersion`.
- مراجعة أمنية لملف قادم من المستخدم.

## البنية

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

- ZIP فقط. لا RAR/7z.
- أسماء إنجليزية، أرقام، `_`، `-`، `.` فقط.
- لا مجلدات متداخلة أعمق من 2.

## الحدود

| العنصر | الحد |
|---|---|
| حجم الأرشيف | 64 MB |
| حجم إدخال واحد | 4 MB |
| الحجم بعد الفك | 128 MB |
| نسبة الضغط | ≤ 100:1 (لكل إدخال وللكل) |
| عدد الإدخالات | ≤ 200 |
| الملصقات | 3–30 |
| طول الاسم/الملف | ≤ 128 |
| الأبعاد | 512×512 بالضبط |
| الصوت | ≤ 1 MB، ≤ 10s، `.opus`/`.m4a` |

## قواعد التطبيع

1. `entry.name` → استبدل `\` بـ `/` ثم ارفض:
   - `..` كأي مقطع.
   - بداية بـ `/`.
   - احتواء `:`.
   - أحرف تحكم/NUL.
   - طول > 128.
   - أسماء مكررة (case-insensitive).
2. لا تقبل `symbolic link` أو إدخالًا مشفّرًا.
3. لا تكتب إلى المسار النهائي. اكتب إلى:
   `cache/import/<uuid>/` ثم تحقق ثم انقل.
4. عند الفك: عدّ البايتات المكتوبة فعليًا، وأوقف عند تجاوز السقف.

## خطوات الاستيراد

```
1. انسخ الملف إلى cache/import/<uuid>/source.stkpack
2. افتح ZipFile (لا ZipInputStream مع مسارات)
3. تحقق من عدد الإدخالات والأحجام والنسب
4. اقرأ manifest.json بحجم ≤ 256KB → kotlinx.serialization
5. تحقق schema + formatVersion
6. تحقق identifiers والأسماء الفريدة
7. لكل ملصق:
   - decode bounds → 512×512
   - افحص الحجم
   - أعد الترميز إلى WebP قياسي (لا تثق بالملف)
   - افحص SHA-256
8. لكل صوت:
   - sniff الحاوية + المدة + الحجم
   - أعد الترميز إلى Opus
9. تحقق: 3–30، لا خلط، أيقونة 96×96
10. اكتب إلى staging نهائي
11. Room transaction
12. rename إلى filesDir/packs/<packId>
13. احذف cache
```

- أي فشل → احذف staging، وأعد خطأ مصنّفًا.
- لا تحتفظ بالملف الأصلي بعد النجاح (إلا إن طلب المستخدم).

## التصدير

- اكتب إلى `cache/export/<packId>.stkpack` ثم SAF.
- ترتيب الإدخالات ثابت + `checksums.sha256`.
- لا تضع مسارات جهاز أو وقتًا غير ضروري في manifest (خصوصية).
- المشاركة: `FileProvider` + `ClipData` + `FLAG_GRANT_READ_URI_PERMISSION`.

## التحقق من السلامة

```
sha256(file)  لكل إدخال
checksums.sha256  سطر: <hex>  <relative/path>
```

- تحقق من كل الإدخالات، لا عيّنة.
- إن غاب `checksums.sha256` → اقبل مع تحذير (توافق خلفي) أو ارفض حسب `formatVersion`.

## الإصدارات

| formatVersion | الحالة |
|---|---|
| 1 | الحالي |
| 2 | عند إضافة حقول — يجب أن يظل قارئ v1 يعمل |

- أضف حقولًا اختيارية فقط. لا تحذف حقلًا مستخدمًا.
- `formatVersion` أعلى من المدعوم → رسالة «حدّث التطبيق».

## مراجع
- `references/manifest.schema.json`
- `docs/03-pack-format.md`
