---
name: WhatsApp Sticker Contract
description: Use when implementing, reviewing, or debugging the WhatsApp sticker ContentProvider, pack metadata, add-to-WhatsApp intent, whitelist check, image_data_version, or sticker sound support.
---

# عقد ملصقات واتساب

## متى تستخدم
- تعديل `StickerContentProvider` أو `core:whatsapp`.
- إضافة/تعديل حقل في `contents` أو `manifest`.
- زر «أضف إلى واتساب» أو حالة «مضافة».
- دعم الصوت داخل الحزمة.
- شكوى «واتساب يرفض الحزمة» أو «لا يظهر التحديث».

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
    const val IDENTIFIER_REGEX = "^[A-Za-z0-9_.\\- ]{1,128}$"
}
```

- لا تكرر هذه القيم خارج هذا الكائن.
- الثوابت خاصة بالعرض في واتساب؛ لا تقرّبها بناءً على «تحسين».

## مسارات Provider

```
content://<authority>/metadata
content://<authority>/metadata/<pack_identifier>
content://<authority>/stickers/<pack_identifier>
content://<authority>/stickers_asset/<pack_identifier>/<file_name>
```

## الأعمدة (حرفيًا)

`metadata`:

```
sticker_pack_identifier, sticker_pack_name, sticker_pack_publisher,
sticker_pack_icon, android_play_store_link, ios_app_download_link,
sticker_pack_publisher_email, sticker_pack_publisher_website,
sticker_pack_privacy_policy_website, sticker_pack_license_agreement_website,
image_data_version, whatsapp_will_not_cache_stickers, animated_sticker_pack
```

`stickers`:

```
sticker_file_name, sticker_emoji, sticker_accessibility_text, sticker_sound_file_name
```

- `sticker_emoji`: حتى 3، مفصولة بفاصلة.
- `animated_sticker_pack`: `1`/`0`.
- `whatsapp_will_not_cache_stickers`: `0` دائمًا (السلوك مهجور).
- `getType`: `image/webp`، الأيقونة `image/png`، الصوت `audio/ogg` أو `audio/mp4`.

## المانيفست

```xml
<provider
    android:name=".whatsapp.StickerContentProvider"
    android:authorities="${applicationId}.stickercontentprovider"
    android:enabled="true"
    android:exported="true"
    android:readPermission="com.whatsapp.sticker.READ" />
```

- `authority` يبدأ بـ `applicationId`.
- لا تضع `grantUriPermissions` بلا داعٍ.
- إن استخدمت أصولًا مضمّنة: `noCompress += listOf("webp","opus","m4a","png")`.

## أمان الـ Provider

1. تحقق من `Binder.getCallingUid()` ثم `PackageManager.getPackagesForUid(uid)`.
   المسموح: `com.whatsapp`, `com.whatsapp.w4b`.
2. اقرأ `packId` و`fileName` وقارنهما بسجلات Room. لا تقبل مسارًا.
3. `File(packDir, fileName).canonicalPath` يجب أن يبدأ بـ `packDir.canonicalPath + File.separator`.
4. أعِد `null` لأي طلب غير معروف — لا ترمِ استثناءً.

## الإضافة

```kotlin
val intent = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
    putExtra("sticker_pack_id", identifier)
    putExtra("sticker_pack_authority", authority)
    putExtra("sticker_pack_name", name)
    setPackage(targetPackage) // com.whatsapp أو com.whatsapp.w4b
}
```

- `startActivity` + `catch (ActivityNotFoundException)`.
- لا تفترض النجاح. افحص whitelist عند `ON_RESUME`.

## التحقق من الإضافة

```
content://com.whatsapp.provider.sticker_whitelist_check/is_whitelisted?authority=..&identifier=..
content://com.whatsapp.w4b.provider.sticker_whitelist_check/is_whitelisted?authority=..&identifier=..
```

- العمود `result`: `0`/`1`/`null`.
- `SecurityException`/`IllegalArgumentException` → حالة غير معروفة، بلا إظهار خطأ.

## `image_data_version`

- متغير عندما يتغير أي شيء: صور، أصوات، ترتيب، أيقونة، اسم، ناشر.
- ثابت عندما لا يتغير شيء (ليس الوقت).
- اقتراح: `sha256(canonicalPackJson).take(16)`.
- بدون تغييره، واتساب سيبقي النسخة القديمة.

## أخطاء شائعة

| العرض | السبب |
|---|---|
| الحزمة لا تظهر | authority لا يبدأ بـ applicationId، أو `exported=false` |
| تظهر لكن بلا صور | اسم ملف في الميتاداتا لا يطابق الملف، أو `getType` خطأ |
| التحديث لا يصل | `image_data_version` لم يتغير |
| رفض عند الإضافة | عدد < 3، خلط، حجم، أبعاد، امتداد |
| الصوت لا يعمل | `.m4a` فيه edit list، أو الحاوية/الامتداد غير متطابق |
| ينهار على واتساب قديم | لا تضع افتراضات عن دعم الصوت؛ تحقق من الإصدار |
| رفض الحزمة كلها | صوت واحد تالف يكفي لرفض الحزمة بالكامل |

## قائمة تحقق

- [ ] اختبار عقد يتحقق من الأعمدة والترتيب حرفيًا.
- [ ] `image_data_version` يتغير عند تعديل حزمة.
- [ ] الأيقونة 96×96 ≤ 50KB.
- [ ] كل ملصق 512×512.
- [ ] لا خلط ثابت/متحرك.
- [ ] الصوت ≤ 10s و≤ 1MB وامتداده مطابق.
- [ ] provider يرفض UID غير واتساب.
- [ ] provider يرفض `../` وأي اسم غير مسجل.
- [ ] يعمل على واتساب العادي وBusiness.
- [ ] اختبار يدوي على جهاز حقيقي.

## مراجع
- `references/provider-contract.md`
- `docs/01-whatsapp-contract.md`
