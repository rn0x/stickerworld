# Sticker World — تعليمات المشروع

> هذه القواعد إلزامية لكل وكيل يعمل على المشروع. اقرأ `PLAN.md` و`docs/` قبل أي تعديل.

## أوامر

| الغرض | الأمر |
|---|---|
| بناء Debug | `.\scripts\build-debug.ps1` |
| تثبيت | `.\scripts\install-debug.ps1` |
| كل الفحوصات | `.\scripts\run-checks.ps1` |
| إصدار إنتاجي (AAB) | `.\scripts\preflight-release.ps1` |
| اختبارات فقط | `.\gradlew.bat test` |
| فحص حزمة | `.\scripts\verify-pack.ps1 -Path <file.stkpack>` |
| لوحة تحكم المكتبة العامة | `node library-data\server.mjs serve` |
| تهيئة المكتبة | `node library-data\server.mjs init` |

## البنية

- `feature:*` → `domain` → `data` → `core:*`.
- `core:sticker-spec` **pure JVM** (ممنوع Android).
- `core:native` لا يعرف UI.
- `core:whatsapp` يتعامل مع ContentProvider فقط.
- `app` هو الوحيد الذي يعرف كل الـ features.

## قواعد إلزامية

1. ثوابت واتساب في `core/sticker-spec/WhatsAppStickerSpec.kt` فقط. لا تكرّرها في أي مكان.
2. لا تغيّر أسماء أو ترتيب أعمدة `ContentProvider`. تغييرها = كسر التطبيق.
3. كل ملف يُكتب بـ staging ثم `rename` ذري. لا كتابة مباشرة على المسار النهائي.
4. كل `Bitmap` / `MediaCodec` / `Cursor` / `ParcelFileDescriptor` يُغلق في `finally` أو `use`.
5. لا I/O على Main Thread. لا `GlobalScope`. لا `!!`. لا `lateinit` في مسار قابل للفشل.
6. لا رفع لأي وسائط من المستخدم. الشبكة للإعلانات + تحميل كتالوج/حزم المكتبة العامة من `stickerworld.i8x.net` فقط (HTTPS، طلبات GET مجهولة).
7. لا إعلان في المحرر أو فوق زر «أضف إلى واتساب».
8. كل نص واجهة في `strings.xml`. لا نصوص عربية/إنجليزية في الكود.
9. كل تغيير في صيغة `.stkpack` يرفع `formatVersion` + اختبار توافق.
10. لا `fallbackToDestructiveMigration`. كل ترحيل مكتوب ومُختبر.
11. لا `ffmpeg-kit`. لا WebView. لا تحميل كود ديناميكي.
12. شغّل `run-checks.ps1` قبل إنهاء أي مهمة.

## أسلوب الكود

- Kotlin idiomatic + Compose. لا XML layouts.
- تسمية: `PascalCase` للأنواع، `camelCase` للأعضاء، `UPPER_SNAKE` للثوابت.
- `sealed interface` للحالات والأحداث.
- `StateFlow` + UDF. لا `LiveData` جديد.
- تعليقات قصيرة تشرح «لماذا»، لا «ماذا».
- لا تعليقات مضحكة أو توقيعات وكيل.

## الاختبارات

- كل منطق في `sticker-spec` و`pack-format` له اختبارات وحدة.
- اختبار عقد provider إلزامي عند أي لمس له.
- أي إصلاح خطأ = اختبار يفشل قبله وينجح بعده.

## الملفات الحساسة

- `app/src/main/AndroidManifest.xml` — `exported` و`readPermission` لا يُبسّطان.
- `core/whatsapp/**` — راجع `docs/01-whatsapp-contract.md`.
- `core/pack-format/**` — راجع `docs/03-pack-format.md` و`docs/04-security.md`.
- `core/native/**` — بناء CMake و16KB pages.

## عند الشك

1. اقرأ `docs/01-whatsapp-contract.md`.
2. افحص الاختبارات القائمة.
3. اسأل قبل تغيير عقد أو صيغة أو سلوك أمني.
