# Sticker World — لوحة تحكم المكتبة العامة

حزمة واحدة قابلة للرفع على السيرفر كما هي: لوحة تحكم محلية (Node.js بدون أي مكتبات خارجية)
لرفع حزم `.stkpack` وإدارة `public/library/catalog.json` والأغلفة وملفات الحزم التي يقرأها
التطبيق من الموقع `https://stickerworld.i8x.net`.

انسخ/ارفع مجلد `library-data/` كاملًا إلى السيرفر ثم شغّل الخادم — لا يحتاج أي ملفات من
خارج هذا المجلد.

## المحتويات

```
library-data/
  server.mjs        خادم اللوحة + الموقع العام (Node.js فقط، بلا npm install)
  package.json      أوامر مختصرة (npm run serve …)
  .env              كلمة المرور والإعدادات — سري ومستثنى من Git
  .env.example      قالب الإعدادات
  static/           واجهة اللوحة (HTML/CSS/JS)
  README.md         هذا الملف
  Dockerfile        صورة الإنتاج (Node 26 Alpine، مستخدم غير جذر، healthcheck)
  docker-compose.yml  تشغيل بنقرة واحدة مع حدود أمان ومجلدات دائمة
  .dockerignore     يستثني .env وprivate وpublic من الصورة
  public/           جذر الموقع العام الجاهز للرفع/الخدمة
    library/catalog.json
    library/covers/<id>.png
    stkpack/<id>.stkpack
    privacy-policy/index.html   ← تُخدَم على /privacy-policy/
    app-ads.txt                 ← يُخدَم على /app-ads.txt
  private/          حالة خاصة غير منشورة (سجل التدقيق، ملفات مؤقتة) — مستثنى من Git
```

`server.mjs` لا يخدم عبر HTTP إلا `public/` و`static/` و`/healthz`؛ لا يمكن الوصول إلى
`.env` أو `private/` أو `server.mjs` من المتصفح.

## الإعداد

1. انسخ `.env.example` إلى `.env` داخل نفس المجلد إن لم يكن موجودًا.
2. اضبط `ADMIN_PASSWORD` بكلمة مرور قوية (12 حرفًا على الأقل).
3. المتغيرات الأخرى اختيارية: `HOST` (افتراضي `127.0.0.1`)، `PORT` (`8090`)،
   `PUBLIC_DIR` (`public`)، `DATA_DIR` (`private`)، `TLS_CERT`/`TLS_KEY`، `LOG_REQUESTS`.
4. على السيرفر: `chmod 600 .env` ولا ترفع الملف إلى Git.

## التشغيل

من داخل مجلد `library-data/`:

```powershell
node server.mjs init       # تحقق من الإعداد + تجهيز المجلدات والكتالوج
node server.mjs serve      # تشغيل اللوحة والموقع العام
node server.mjs seed-dir <folder>   # استيراد حزم .stkpack دفعة واحدة
# أو:
npm run serve
```

(يمكن أيضًا تشغيله من خارج المجلد: `node library-data\server.mjs serve`.)

ثم افتح `http://127.0.0.1:8090/admin/` وسجّل الدخول بكلمة مرور `.env`.

- لتغيير كلمة المرور: عدّل `ADMIN_PASSWORD` في `.env` ثم أعد تشغيل الخادم.
- الفحص الصحي: `GET /healthz`.
- المسارات العامة: `/library/catalog.json`، `/library/covers/<id>.png`،
  `/stkpack/<id>.stkpack`، `/privacy-policy/`، `/app-ads.txt`.

## النشر للإنتاج

- **تشغيل الخادم على السيرفر خلف Reverse Proxy مع TLS** (الأسهل لتحديث اللوحة مباشرة):
  ارفع مجلد `library-data/` وشغّل `node server.mjs serve` على `127.0.0.1:8090` تحت مدير
  عمليات (systemd/NSSM/pm2) وأمامه Caddy أو Cloudflare Tunnel لنطاق `stickerworld.i8x.net`:

  ```
  stickerworld.i8x.net {
      reverse_proxy 127.0.0.1:8090
  }
  ```

- **أو استضافة ثابتة فقط:** ارفع محتوى `public/` إلى جذر الموقع واحتفظ باللوحة محليًا
  لرفع الحزم ثم ارفع `public/` بعد التعديل.

### بديل: التشغيل عبر Docker / Docker Compose

المجلد يحتوي `Dockerfile` و`docker-compose.yml` جاهزين (بدون أي تبعيات npm):

```bash
cd library-data
# 1) تأكد من وجود .env فيه ADMIN_PASSWORD قوي (12 حرفًا على الأقل)
# 2) اجعل مالك public/ و private/ مطابقًا لمستخدم الحاوية (UID 1000 افتراضيًا):
sudo chown -R 1000:1000 public private
#    أو أضف PUID=<uid> و PGID=<gid> إلى .env ليطابق مالك المجلدات الحالي (مثلاً www في aaPanel)
# 3) ابنِ وشغّل:
docker compose up -d --build
docker compose logs -f
```

- الخدمة تنشر المنفذ على `127.0.0.1:8090` فقط (خلف Caddy/Cloudflare Tunnel كما في الأعلى)
  ويمكن تغيير منفذ الهوست عبر `PORT` في `.env`.
- `public/` و`private/` مجلدان دائمان (bind mounts): الحزم والكتالوج والتعديلات من اللوحة
  وسجل التدقيق تبقى على الهوست ولا تضيع عند إعادة إنشاء الحاوية.
- `.env` لا يُنسخ داخل الصورة (`.dockerignore`)؛ يُمرَّر كمتغيرات بيئة وقت التشغيل.
- الحاوية تعمل بمستخدم غير جذر مع `read_only` و`cap_drop: ALL` و`no-new-privileges` وhealthcheck.
- بعد تعديل `site/` (الصفحة الرئيسية) أو `server.mjs` أعد البناء: `docker compose up -d --build`.
- إيقاف: `docker compose down`.

تفاصيل إضافية في `../docs/10-bundled-packs.md` و`../docs/04-security.md`.

## ملاحظات

- الفئات المدعومة: `FUNNY` (مضحكة)، `TEXT` (كتابة)، `ISLAMIC` (إسلامية)،
  `LOVE` (حب)، `OTHER` (غير ذلك).
- الرفع يتحقق من الأرشيف (ZIP آمن، checksums، المنيفست، 3–30 ملصقًا، 512×512،
  حدود الحجم والصوت) قبل النشر الذري للكتالوج.
- حقوق الملكية: لا تنشر إلا ما تملكه أو لديك ترخيص بتوزيعه.
