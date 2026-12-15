# الهوية البصرية — الملفات

| الملف | الاستخدام | ملاحظات |
|---|---|---|
| `logo.svg` | الشعار الأفقي (1200×320) | خلفية فاتحة |
| `logo-mark.svg` | الرمز (512×512) | خلفية شفافة |
| `splash.svg` | شاشة البداية (1080×1920) | نسخة فاتحة |
| `icon-foreground.svg` | طبقة أيقونة تكيفية (108)، آمنة 66dp | شفافة |
| `icon-background.svg` | خلفية الأيقونة | تدرّج كامل |

## الألوان

| الاسم | Hex |
|---|---|
| Primary | `#6C4DF6` |
| Secondary | `#00D4C8` |
| Accent | `#FFB020` |
| Ink | `#14121F` |
| Muted | `#6B6880` |
| Light BG | `#FBFAFF` |
| Dark BG | `#0B0B12` |

## التصدير إلى Android

1. **VectorDrawable:** استخدم Android Studio → `File > New > Vector Asset` → `Local file (SVG)`.
   - الأيقونة التكيفية: `res/mipmap-anydpi-v26/ic_launcher.xml` مع
     `foreground=@drawable/ic_launcher_foreground` و`background=@color/ic_launcher_background`.
   - أنشئ `ic_launcher_monochrome` (أندرويد 13+).
2. **Splash:** استخدم `androidx.core:core-splashscreen`:
   - `windowSplashScreenBackground` = تدرّج/لون العلامة.
   - `windowSplashScreenAnimatedIcon` = الرمز الأبيض.
   - `postSplashScreenTheme` = ثيم التطبيق.
3. **Play icon:** صدّر `logo-mark.svg` إلى PNG 512×512 بخلفية معتمة.
4. **Feature graphic:** 1024×500، خلفية تدرّج + الشعار + Tagline.

## النسخة الليلية

- الشعار: نفس التدرّج.
- النص: `#F5F3FF` بدل `#14121F`.
- الخلفية: `#0B0B12`.
- لا تعكس التدرّج.

## الخطوط

- Inter وIBM Plex Sans Arabic بترخيص OFL.
- أرفق `OFL.txt` في `app/src/main/assets/licenses/`.
- لا تُضمّن الخط في SVG النهائي قبل تحويله إلى مسارات (outlines) عند التسليم للمتجر.

## ممنوع

- اسم/شعار WhatsApp.
- ظل خارجي أو حدود إضافية على الشعار.
- تدوير أو تشويه أو تغيير نسب.
- خلفية غير شفافة للرمز.
- نص داخل أيقونة التطبيق.
