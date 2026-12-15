# صيغة `.stkpack`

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

## Manifest

انظر الـ schema الكامل:
`skills/sticker-pack-format/references/manifest.schema.json`

```json
{
  "format": "stickerworld.pack",
  "formatVersion": 1,
  "id": "uuid",
  "identifier": "stw_ab12cd34",
  "name": "...",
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

## القواعد

- ZIP، لا RAR/7z.
- 64MB أرشيف، 4MB/إدخال، 128MB بعد الفك، 200 إدخال، نسبة ≤ 100:1.
- أسماء: `[A-Za-z0-9_.-]` فقط، ≤ 128.
- لا `..`, `/` مطلق, `\`, `C:`, NUL, تحكم.
- لا symlink، لا تشفير.
- إعادة ترميز كل الوسائط.
- SHA-256 لكل ملف.
- staging → rename.

## خطوات الاستيراد

1. انسخ إلى cache.
2. تحقق الأحجام/العدد/النسب.
3. اقرأ manifest (≤ 256KB) وتحقق schema.
4. تحقق `formatVersion`.
5. لكل ملصق: bounds 512، الحجم، إعادة ترميز، hash.
6. لكل صوت: sniff، مدة، إعادة ترميز.
7. تحقق 3–30 + عدم الخلط + الأيقونة.
8. staging ثم transaction ثم rename.
9. نظّف.

## التصدير

- `cache/export/<slug>.stkpack`.
- SAF أو FileProvider.
- اسم آمن + عدم تسريب مسارات.

## الإصدار

- `formatVersion = 1`.
- إضافة حقول اختيارية فقط.
- قارئ v1 يجب أن يعمل على v2 (تجاهل الحقول الجديدة).
- `formatVersion` أعلى → «حدّث التطبيق».

## الأخطاء

| السبب | الرسالة |
|---|---|
| ليس ZIP | «الملف ليس حزمة صالحة» |
| manifest مفقود | «الحزمة تالفة» |
| عدد/حجم | «الحزمة تتجاوز الحد» |
| خلط | «لا يمكن خلط الملصقات الثابتة والمتحركة» |
| صوت | «صوت غير مدعوم» |
| إصدار | «حدّث التطبيق لقراءة هذه الحزمة» |
