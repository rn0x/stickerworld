# الأمان والخصوصية

## نموذج التهديد

| # | التهديد | الأثر | الدفاع |
|---|---|---|---|
| 1 | حزمة ملغومة (Zip Slip) | كتابة خارج المجلد | تطبيع + رفض مطلق + canonical path |
| 2 | Zip bomb | OOM/تجميد | حدود صارمة + عدّاد بايت + نسبة ضغط |
| 3 | WebP/صوت خبيث | crash/OOM | فك مُحدّث + حدود أبعاد + إعادة ترميز + fuzz |
| 4 | Provider مكشوف | تسريب ملفات | صلاحية + UID + مسار قانوني |
| 5 | انتحال واتساب | قراءة غير مصرح | فحص UID→packages |
| 6 | Intent hijack | اعتراض المشاركة | FileProvider + grant + ClipData |
| 7 | نسخ احتياطي | خروج الصور | allowBackup=false + rules |
| 8 | EXIF/GPS | كشف موقع | إعادة ترميز كل صورة |
| 9 | سجلات | بيانات حساسة | Timber مخصص + لا مسارات |
| 10 | WebView/كود ديناميكي | RCE | غير موجود |
| 11 | تتبع | خصوصية | UMP + لا analytics |
| 12 | تلاعب بكتالوج المكتبة | حقن حزمة/رابط خبيث | HTTPS + مضيف محدد + رفض المسارات الخبيثة + فحص الحزمة عبر SHA-256 و`PackArchive.read` |
| 13 | حزمة عامة تالفة/معدّلة | crash/ملفات خبيثة | SHA-256 + `PackArchive.read` (نفس فحوصات Zip/المواصفة) + حد حجم |
| 14 | لوحة تحكم مكشوفة | تغيير المكتبة | scrypt + جلسات HttpOnly/SameSite + CSRF + Rate limit + CSP + خلف HTTPS |

## المانيفست

- [ ] `allowBackup="false"`
- [ ] `dataExtractionRules` تستثني كل شيء
- [ ] `usesCleartextTraffic="false"` + `network_security_config`
- [ ] `android:exported` صريح للكل
- [ ] `provider` الملصقات فقط exported
- [ ] `FileProvider` غير exported + مسار محدود
- [ ] لا صلاحيات زائدة
- [ ] `enableOnBackInvokedCallback="true"`

## Provider

1. `readPermission="com.whatsapp.sticker.READ"`.
2. UID ∈ واتساب/واتساب بزنس.
3. اسم الملف من DB.
4. `canonicalPath` تحت `packs/<id>/`.
5. لا `openFile` حر.
6. `insert/update/delete` → رفض.
7. لا رسائل خطأ تكشف مسارات.

## الاستيراد

- `ZipFile` لا `ZipInputStream` مع مسار مباشر.
- رفض: `..`, مطلق, `\`, `:`, NUL, تحكم, طول > 128, تكرار.
- رفض: مشفّر, symlink.
- عدّ البايتات أثناء الفك.
- إعادة ترميز كل وسائط.
- SHA-256.
- staging + rename.
- لا تنفيذ أي محتوى.

## التخزين

- الصور/الصوت في `filesDir` (خاص).
- التصدير عبر SAF.
- لا أسرار في DataStore.
- لا مفاتيح في المستودع.

## الشبكة

- HTTPS فقط (`usesCleartextTraffic="false"`؛ استثناء cleartext لـ `10.0.2.2` في debug فقط).
- بلا pinning (لأنه يكسر الإعلانات).
- لا بيانات مستخدم تُرسل.
- الإعلانات + تحميل المكتبة العامة فقط:
  - `GET` مجهول لـ `https://stickerworld.i8x.net/library/catalog.json`
    والأغلفة والحزم؛ بدون كوكيز أو معرّفات.
  - فحص بنية الكتالوج ورفضه إن تجاوز 2MB أو احتوى مسارات غير آمنة/معرّفات مكررة.
  - التحقق من حجم الحزمة وSHA-256 قبل التثبيت، ثم `PackArchive.read`؛ حد أقصى 64MB.
  - مهلة اتصال/قراءة قصيرة، وETag، وإخفاء تبويب «حزم عامة» عند فشل أي تحقق أو انقطاع.
  - المسارات النسبية في الكتالوج تُرفض إذا احتوت `..` أو مطلق أو مخطط URL.

## لوحة تحكم المكتبة (library-data)

- تعمل على `127.0.0.1` خلف Reverse Proxy مع HTTPS (Caddy/Cloudflare Tunnel).
- كل شيء داخل مجلد واحد قابل للرفع: `library-data/` (الخادم + `public/` + `.env` + `private/`).
- كلمة المرور في `library-data/.env` (`ADMIN_PASSWORD`، 12 حرفًا على الأقل، الملف مستثنى من
  Git) وتُخزَّن في الذاكرة كـ scrypt + ملح فقط؛ لا تُكتب على القرص ولا في السجلات.
- جلسات HttpOnly/SameSite=Strict/Secure، CSRF لكل طلب كتابة، تحديد 5 محاولات دخول فاشلة/15
  دقيقة، CSP صارم، ترويسات nosniff/DENY/no-referrer/HSTS.
- الرفع يُكتب مؤقتًا ويتحقق عبر ZIP/حدود/checksums/منيفست/مواصفة قبل النشر الذري.
- الخادم لا يخدم عبر HTTP إلا `public/` و`static/` و`/healthz`؛ `private/` (سجل التدقيق
  والمؤقتات) و`.env` و`server.mjs` غير مخدومة إطلاقًا.
- `public/` هو جذر الموقع العام الجاهز للرفع؛ لا يحتوي أي أسرار.

## السجلات

- release: لا مسارات، لا محتوى، لا رموز شراء.
- `Timber` tree يفلتر.
- لا `println`.

## التبعيات

- إصدارات مثبتة.
- فحص OSV في CI.
- لا مكتبات مهجورة.
- checksums للأصول الأصلية.

## الخصوصية

- شاشة «الخصوصية»: ماذا/أين/كم/كيف تحذف.
- «حذف كل بياناتي» يمسح DB + الملفات + الكاش.
- لا تحليلات.
- Crash reporting معطّل افتراضيًا (v1).

## ما قبل الإصدار

- [ ] `lintRelease` بلا fatal.
- [ ] فحص exported/صلاحيات.
- [ ] 16KB.
- [ ] Data safety مطابق.
- [ ] اختبار ملفات خبيثة.
- [ ] اختبار جهاز بلا GMS.
