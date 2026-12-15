# عقد Provider — تفصيل تنفيذي

## UriMatcher الديناميكي

```kotlin
private const val META_ALL = 1
private const val META_ONE = 2
private const val STICKERS = 3
private const val ASSET = 4

matcher.addURI(authority, "metadata", META_ALL)
matcher.addURI(authority, "metadata/*", META_ONE)
matcher.addURI(authority, "stickers/*", STICKERS)
matcher.addURI(authority, "stickers_asset/*/*", ASSET)
```

## `query`

```kotlin
override fun query(uri: Uri, projection: Array<String>?, selection: String?,
                   args: Array<String>?, sort: String?): Cursor {
    requireWhatsAppCaller()
    return when (matcher.match(uri)) {
        META_ALL -> packInfoCursor(uri, repo.allPacks())
        META_ONE -> packInfoCursor(uri, listOfNotNull(repo.byIdentifier(uri.lastPathSegment)))
        STICKERS -> stickerCursor(uri, repo.byIdentifier(uri.lastPathSegment))
        else -> throw IllegalArgumentException("Unknown URI: $uri")
    }
}
```

- استخدم `MatrixCursor` بالأعمدة الحرفية.
- لا تعِد `null` من `query`؛ عُد بـ cursor فارغ عند عدم وجود حزمة.

## `openAssetFile`

```kotlin
override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
    requireWhatsAppCaller()
    if (matcher.match(uri) != ASSET) return null
    val segments = uri.pathSegments            // [stickers_asset, packId, fileName]
    if (segments.size != 3) return null
    val packId = segments[1]
    val fileName = segments[2]
    if (!repo.isServedFile(packId, fileName)) return null

    val packDir = File(packsRoot, packId).canonicalFile
    val file = File(packDir, fileName).canonicalFile
    if (!file.path.startsWith(packDir.path + File.separator)) return null
    if (!file.isFile || file.length() == 0L) return null

    val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    return AssetFileDescriptor(pfd, 0, file.length())
}
```

- `isServedFile` يتحقق من DB: الملصقات + الأيقونة + الأصوات فقط.
- لا تفتح أبدًا ملفًا غير مسجّل حتى لو كان داخل المجلد.

## فحص المتصل

```kotlin
private fun requireWhatsAppCaller() {
    val uid = Binder.getCallingUid()
    if (uid == Process.myUid()) return
    val pkgs = context.packageManager.getPackagesForUid(uid).orEmpty().toSet()
    if (pkgs.none { it == "com.whatsapp" || it == "com.whatsapp.w4b" }) {
        throw SecurityException("Caller not allowed")
    }
}
```

> في الاختبارات المحلية اسمح بـ `applicationId` نفسه.

## `getType`

| المسار | القيمة |
|---|---|
| `metadata` | `vnd.android.cursor.dir/vnd.<authority>.metadata` |
| `metadata/*` | `vnd.android.cursor.item/vnd.<authority>.metadata` |
| `stickers/*` | `vnd.android.cursor.dir/vnd.<authority>.stickers` |
| `.webp` | `image/webp` |
| `.png` | `image/png` |
| `.opus` | `audio/ogg` |
| `.m4a` | `audio/mp4` |

## بيانات الحزمة

| الحقل | القاعدة |
|---|---|
| `identifier` | `stw_` + 8–16 حرفًا، فريد |
| `name` | ≤ 128 |
| `publisher` | ≤ 128 |
| `tray_file` | اسم ملف فقط، لا مسار |
| `android_play_store_link` | `https://play.google.com/store/apps/details?id=com.rn0x.stickerworld` |
| `privacy` / `license` | https فقط، مطلوبة للنشر |
| `image_data_version` | hash قصير |

## اختبار العقد

```kotlin
@Test fun `metadata columns are exact`() {
    val c = provider.query(uri("metadata"), null, null, null, null)!!
    assertEquals(
        listOf(
            "sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher",
            "sticker_pack_icon", "android_play_store_link", "ios_app_download_link",
            "sticker_pack_publisher_email", "sticker_pack_publisher_website",
            "sticker_pack_privacy_policy_website", "sticker_pack_license_agreement_website",
            "image_data_version", "whatsapp_will_not_cache_stickers", "animated_sticker_pack",
        ),
        c.columnNames.toList(),
    )
}
```

## أخطاء حقيقية وحلولها

1. **`openFd` يفشل على الأصول** → الملف مضغوط في APK. أضف `noCompress`.
2. **`FileNotFoundException` على ملف موجود** → اسم الملف في DB لا يطابق القرص.
3. **واتساب يقرأ لكن لا يعرض** → `getType` أو `openAssetFile` يعيد `null`.
4. **التحديث لا يظهر** → لم يتم تغيير `image_data_version` أو لم يُحدَّث كاش واتساب.
5. **رفض صامت** → افحص logcat بوسم `StickerContentProvider` وأعد التحقق من المواصفة يدويًا.
