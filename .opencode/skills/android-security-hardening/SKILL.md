---
name: Android Security Hardening
description: Use when reviewing manifests, exported components, the sticker ContentProvider, FileProvider, archive imports, backup rules, network config, logging, obfuscation, or release hardening.
---

# تحصين أمان Android

## متى تستخدم
- أي تعديل على `AndroidManifest.xml`.
- أي مكوّن `exported`.
- استيراد ملفات من المستخدم.
- قبل كل إصدار.

## المانيفست

- [ ] `android:allowBackup="false"` + `dataExtractionRules` (استثناء كل شيء).
- [ ] `android:usesCleartextTraffic="false"` + `network_security_config`.
- [ ] `android:debuggable` غير موجود في release.
- [ ] كل مكوّن له `android:exported` صريح.
- [ ] `provider` الملصقات فقط `exported=true` وبصلاحية واتساب.
- [ ] `FileProvider` بـ `exported=false` + `grantUriPermissions=true` + مسار محدود.
- [ ] لا `android:permission` واسع على مكوّن داخلي.
- [ ] `android:enableOnBackInvokedCallback="true"` (Android 13+).

## ContentProvider

1. `readPermission="com.whatsapp.sticker.READ"`.
2. فحص UID → packages (`com.whatsapp`, `com.whatsapp.w4b`).
3. أسماء ملفات من DB فقط.
4. `canonicalPath` تحت مجلد الحزمة.
5. لا `openFile` على مسار حر.
6. `delete/insert/update` → `UnsupportedOperationException`.
7. لا تسرّب رسائل استثناء تحتوي مسارات.

## استيراد الملفات

- ZIP: حدود + تطبيع + رفض التشفير/symlink + عدّاد بايت.
- لا `ZipInputStream` مع `entry.name` مباشرة.
- أعد ترميز كل صورة/صوت.
- تحقق SHA-256.
- staging + rename.
- لا تنفّذ أي شيء من الحزمة (لا نصوص تنفيذية).

## الشبكة

- HTTPS فقط.
- `network_security_config` يمنع cleartext.
- لا HTTPS pinning (يكسر الإعلانات) لكن لا بيانات حساسة.
- كل الطلبات من SDK الإعلانات فقط.
- لا `WebView`.

## السجلات

- release: لا مسارات ملفات، لا محتوى ملصقات، لا رموز شراء.
- `Timber` → tree مخصص يفلتر release.
- لا `println`.
- لا تسجّل `purchaseToken`/`originalJson`.

## التخزين

- لا تخزّن أسرارًا.
- `DataStore` للاستحقاق (ليس سرًا).
- الصور/الصوت في `filesDir` (خاصة).
- التصدير عبر SAF فقط.

## التشفير والتوقيع

- Play App Signing.
- لا مفتاح في المستودع.
- `keystore.properties` مستثنى.
- R8 + `mapping.txt` مرفوع.
- `-keep` دقيق لـ: Room، kotlinx.serialization، provider، Hilt.

## التبعيات

- إصدارات مثبتة.
- فحص OSV/CVE في CI.
- لا مكتبات مهجورة (خصوصًا FFmpeg).
- تحقق checksums للملفات الأصلية.

## قائمة ما قبل الإصدار

- [ ] `assembleRelease` + `lintRelease` بلا fatal.
- [ ] لا `exported` غير مقصود.
- [ ] لا صلاحيات زائدة (`READ_EXTERNAL_STORAGE` غير مطلوبة مع Photo Picker).
- [ ] `targetSdk 36`.
- [ ] 16KB pages.
- [ ] Data safety مطابق.
- [ ] سياسة خصوصية.
- [ ] اختبار جهاز بلا Play services.
- [ ] اختبار ملفات خبيثة (fuzz corpus).
