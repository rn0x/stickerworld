---
name: AdMob & UMP
description: Use when integrating Google Mobile Ads, consent (UMP), ad placements, or frequency caps.
---

# الإعلانات والموافقة

## متى تستخدم
- إضافة/تعديل أي موضع إعلاني.
- تهيئة SDK أو الموافقة.
- مشكلة «لا تظهر إعلانات».
- مراجعة امتثال Play/Data safety.

## SDK

| الخيار | الاعتماد |
|---|---|
| الأساس (مستقر) | `com.google.android.gms:play-services-ads:24.6.0` |
| المفضّل (Next-Gen) | `com.google.android.libraries.ads.mobile.sdk:ads-mobile-sdk` |
| الموافقة | `com.google.android.ump:user-messaging-platform:4.0.0` |

- ابدأ بـ legacy للاستقرار، ثم انتقل إلى Next-Gen في M6 بعد التحقق.
- عند Next-Gen: استبعد `play-services-ads` و`play-services-ads-lite` عالميًا.

## التهيئة

```kotlin
// Application, on background dispatcher
MobileAds.initialize(context) { /* ready */ }

val params = ConsentRequestParameters.Builder()
    .setTagForUnderAgeOfConsent(false)
    .build()

consentInformation.requestConsentInfoUpdate(activity, params, {
    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
        if (error == null && consentInformation.canRequestAds()) adGateway.start()
    }
}, { error -> /* لا تعطّل التطبيق */ })
```

- لا تُحمّل إعلانًا قبل `canRequestAds()`.
- خزّن `canRequestAds` و`lastConsentAt` في DataStore.
- زر «خيارات الخصوصية» يظهر فقط عند `privacyOptionsRequirementStatus == REQUIRED`.

## المواضع

| النوع | مسموح | ممنوع |
|---|---|---|
| Banner adaptive | أسفل الرئيسية/المكتبة | داخل المحرر/فوق زر الإضافة |
| Native | كل 6 بطاقات | داخل شبكة الملصقات نفسها |
| Interstitial | بعد التصدير الثالث | عند الإقلاع/بعد الحذف |
| Rewarded | فتح حزمة مميزة 24h | إجبار على إضافة حزمة |
| App Open | — | ممنوع |

- فاصل زمني ≥ 180 ثانية بين interstitials.
- لا تظهر interstitial أكثر من 3 مرات/جلسة.
- `adView.pause()/resume()/destroy()` مرتبطة بدورة الحياة.
- `setAppMuted` عند كتم التطبيق.

## معرفات الاختبار

| النوع | ID |
|---|---|
| Banner | `ca-app-pub-3940256099942544/6300978111` |
| Interstitial | `ca-app-pub-3940256099942544/1033173712` |
| Rewarded | `ca-app-pub-3940256099942544/5224354917` |
| Native | `ca-app-pub-3940256099942544/2247696110` |

- لا تستخدم IDs حقيقية في debug.
- لا تُسجّل نقرات ولا تحاكيها.

## الامتثال

- Data safety: Device or other IDs → Advertising.
- Ads declaration = نعم.
- الجمهور: عام، ليس للأطفال.
- `maxAdContentRating` مناسب (G/PG).
- سياسة خصوصية عامة.
- لا «انقر لتحصل على ملصق».
- لا إعلان يغطي محتوى تفاعليًا أو زرًا.

## اختبار

- جهاز بلا خدمات Google: لا crash، لا إعلانات، كل الميزات تعمل.
- وضع الطيران: لا crash.
- UMP: EEA (test device) → form → رفض → لا إعلانات.

## أخطاء شائعة

| العرض | السبب |
|---|---|
| لا إعلانات | لم تُهيأ SDK أو `canRequestAds=false` أو ID خاطئ |
| إعلان يغطي زرًا | موضع خاطئ — انقله |
| رفض Play | إعلان مضلل/تغطية/نقر محفّز |
| crash عند الإقلاع | تهيئة على Main أو قبل الموافقة |
