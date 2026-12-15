# عقد واتساب

> **لا تعدّل هذا العقد.** أي تغيير هنا يجب أن يمر باختبار عقد ومراجعة.

## الثوابت

```kotlin
object WhatsAppStickerSpec {
    const val SIZE = 512
    const val STATIC_MAX_BYTES = 100 * 1024
    const val ANIMATED_MAX_BYTES = 500 * 1024
    const val MAX_DURATION_MS = 10_000
    const val MIN_FRAME_DURATION_MS = 8
    const val TRAY_SIZE = 96
    const val TRAY_MAX_BYTES = 50 * 1024
    const val MIN_STICKERS = 3
    const val MAX_STICKERS = 30
    const val SOUND_MAX_BYTES = 1024 * 1024
    const val SOUND_MAX_DURATION_MS = 10_000
    const val SOUND_SAMPLE_RATE = 48_000
    const val SOUND_BITRATE = 32_000
    const val MIN_WHATSAPP_WITH_SOUND = 2_26_48_10L
}
```

## التنسيقات

| العنصر | القيمة |
|---|---|
| ملصق ثابت | WebP 512×512 ≤ 100KB |
| ملصق متحرك | WebP متحرك 512×512 ≤ 500KB ≤ 10s |
| إطار | ≥ 8ms |
| أيقونة | 96×96 ≤ 50KB |
| صوت | Opus/Ogg `.opus` فقط ≤ 1MB ≤ 10s |
| حزمة | 3–30، نوع واحد فقط |
| الإيموجي | ≤ 3 لكل ملصق |
| الاسم/الناشر | ≤ 128 |

## Provider

```xml
<provider
    android:name=".whatsapp.StickerContentProvider"
    android:authorities="${applicationId}.stickercontentprovider"
    android:enabled="true"
    android:exported="true"
    android:readPermission="com.whatsapp.sticker.READ" />
```

### المسارات

```
content://<authority>/metadata
content://<authority>/metadata/<identifier>
content://<authority>/stickers/<identifier>
content://<authority>/stickers_asset/<identifier>/<file>
```

### الأعمدة

`metadata`: انظر `skills/whatsapp-sticker-contract/SKILL.md` — لا تُغيّر.

`stickers`:

```
sticker_file_name
sticker_emoji              // "😂,🤣"
sticker_accessibility_text // ≤ 125 ثابت / 255 متحرك
sticker_sound_file_name    // null/فارغ
```

## الإضافة

```kotlin
Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
    putExtra("sticker_pack_id", identifier)
    putExtra("sticker_pack_authority", authority)
    putExtra("sticker_pack_name", name)
}
```

- أرسل إلى `com.whatsapp` أو `com.whatsapp.w4b`.
- لا يوجد مسار صامت.
- تحقق عبر whitelist عند العودة.

## whitelist

```
content://com.whatsapp.provider.sticker_whitelist_check/is_whitelisted?authority=..&identifier=..
content://com.whatsapp.w4b.provider.sticker_whitelist_check/is_whitelisted?authority=..&identifier=..
```

- `result` = 0/1/null.
- استثناء = حالة غير معروفة.

## `image_data_version`

- hash لمحتوى الحزمة.
- يتغير عند: إضافة/حذف/ترتيب ملصق، صورة، صوت، أيقونة، اسم، ناشر.
- بدونه: واتساب يحتفظ بالنسخة القديمة.

## الصوت

- `.opus` هو الصيغة الوحيدة المقبولة في حزم واتساب (Ogg Opus، 48kHz، mono، 32kbps).
- ملفات `.m4a`/AAC: كان واتساب يقبلها قديمًا، لكن الإصدار 2.26.48 يرفض الحزمة
  بالكامل عند الإضافة (`handleStickerPackPreviewResult/failed`) ولا يعرض سببًا
  للمستخدم. لذلك لا يكتب التطبيق AAC إطلاقًا، و`SoundFormatMigrator` يعيد ترميز
  أي صوت قديم إلى Opus عند بدء التشغيل ويرفع `image_data_version`.
- ملف واحد تالف = رفض الحزمة بالكامل.
- الإصدار الأدنى لدعم صوت الحزم: WhatsApp Android 2.26.48.10 (وiOS 2.26.48.23).
  الإصدارات الأقدم تتجاهل عمود `sticker_sound_file_name` بالكامل وتُضيف الحزمة بلا صوت.
- أصوات الحزم ليست نفس «ملصق الصوت» في المحادثات: البوتات ترسل
  `StickerMessage.audioMessage` داخل الرسالة، وهذا مسار مختلف لا تستطيع تطبيقات
  الحزم استخدامه. لا يمكن لحزمة ملصقات أن تُشغّل صوتًا على إصدار أقدم من الحد أعلاه.
- حدّث `image_data_version` عند أي تغيير صوت.

## الأمان

1. `readPermission` + `exported`.
2. فحص UID → `com.whatsapp` / `com.whatsapp.w4b`.
3. أسماء ملفات من DB فقط.
4. `canonicalPath` تحت مجلد الحزمة.
5. `delete/insert/update` غير مدعومة.

## تشخيص

| العرض | افحص |
|---|---|
| لا تظهر الحزمة | authority، exported، صلاحية |
| بلا صور | أسماء الملفات، `getType`، `openAssetFile` |
| لا تحديث | `image_data_version` |
| رفض | 3–30، خلط، حجم، 512، صوت |
| صوت لا يعمل | الحاوية، الامتداد، edit list، إصدار واتساب |
| crash | logcat، مسار فارغ، ملف مفقود |

## المراجع الرسمية

- `https://github.com/WhatsApp/stickers` (Android README + sample provider)
- `https://faq.whatsapp.com/general/26000226`
