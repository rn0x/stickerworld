---
name: Play Release & APK
description: Use when preparing a Google Play release, signing, versioning, 16 KB page verification, Data safety, IAP setup, staged rollout, or distributing a direct APK.
---

# الإصدار والنشر

## متى تستخدم
- إصدار جديد أو تحديث.
- إعداد AAB/APK.
- التحقق من المتطلبات قبل الرفع.
- مشكلة رفض في Play.

## قبل البناء

- [ ] `versionCode` يزيد، `versionName` منطقي.
- [ ] `targetSdk 36`، `compileSdk 36+`.
- [ ] `minSdk 26`.
- [ ] كل الأصول مرخّصة.
- [ ] `strings.xml` مكتملة لكل لغة (لا `missing translation` fatal).
- [ ] لا IAP ولا منتج شراء — الإعلانات دائمة.
- [ ] سياسة خصوصية منشورة.
- [ ] روابط `publisher/privacy/license` صحيحة.

## التوقيع

- Play App Signing.
- `keystore.properties` خارج المستودع.
- نفس `applicationId` لـ APK المباشر.
- **تحذير:** APK المثبّت يدويًا لا يتحدّث عبر Play؛ وثّق ذلك للمستخدم.

## 16 KB

```bash
# تحقق من المكتبات الأصلية
readelf -l app/build/intermediates/merged_native_libs/release/out/lib/arm64-v8a/*.so | grep LOAD
# يجب أن يكون Align 0x4000
```

- `-Wl,-z,max-page-size=16384`.
- NDK حديث.
- اختبر على Android 15/16.
- Play يرفض غير المتوافق.

## AAB

```powershell
.\gradlew.bat :app:bundleRelease
```

- ارفع `mapping.txt`.
- ارفع native debug symbols (إن وُجدت).
- لا ترفع APK بدل AAB للـ Play.

## Data safety

| البند | القيمة |
|---|---|
| البيانات المجمّعة | Device or other IDs (اختياري) |
| الغرض | الإعلان |
| المشاركة | مع Google |
| التشفير | نعم |
| الحذف | لا حساب؛ حذف محلي من الإعدادات |
| الصور/الصوت | لا تُجمع ولا تُرفع |

- يجب أن يطابق ما يفعله SDK الإعلانات فعليًا.

## المحتوى والإعلانات

- Content rating: عام.
- Ads: نعم.
- ليس للأطفال.
- لا ادعاءات كاذبة («بدون إعلانات» مع إعلانات).
- لا استخدام علامة WhatsApp في الاسم/الأيقونة.

## صفحة المتجر

- العنوان: `Sticker World: WA Stickers` (مثال) — تحقق من التوفّر.
- وصف قصير + طويل (عربي/إنجليزي + المترجم).
- 8 لقطات لكل لغة أساسية + Feature graphic 1024×500.
- فيديو 15–30s (اختياري لكن يرفع التحويل).
- الكلمات: `WAStickerApps`, `sticker maker`, `voice stickers`.
- لا صور مضللة.

## الطرح

1. Internal testing.
2. Closed testing (10–20 مستخدمًا).
3. Production staged: 5% → 20% → 50% → 100%.
4. راقب: crash rate، ANR، تقييمات، تعليقات.
5. أوقف الطرح عند تجاوز العتبات.

## APK مباشر

- Universal APK موقّع.
- SHA-256 منشور.
- صفحة تحميل بسيطة + تحذير المصادر.
- حدّثه مع كل إصدار أو أعلن التوقف.

## بعد الإصدار

- راقب Android vitals أسبوعيًا.
- راجع شكاوى «الحزمة لا تُضاف» أولًا (عقد/إصدار واتساب).
- حدّث المواصفة عند تغيّر واتساب.
- احتفظ بـ `mapping.txt` لكل إصدار (فك الرموز).

## أخطاء شائعة

| الرفض | السبب |
|---|---|
| Target API | targetSdk < 36 |
| 16 KB | مكتبة أصلية قديمة |
| Data safety | تعارض مع SDK الإعلانات |
| علامة تجارية | WhatsApp في الاسم/الأيقونة |
| صلاحيات | طلب صلاحية غير مبررة |
