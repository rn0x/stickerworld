# الإصدار

## قبل الرفع

- [ ] `versionCode` +1، `versionName` صحيح.
- [ ] targetSdk 36 / compileSdk 36+.
- [ ] 16KB pages.
- [ ] 64-bit.
- [ ] AAB.
- [ ] mapping.txt.
- [ ] Data safety.
- [ ] Content rating.
- [ ] Ads declaration = نعم.
- [ ] معرّفات AdMob الحقيقية + مراجعة التطبيق مكتملة.
- [ ] `app-ads.txt` منشور ومتحقق.
- [ ] سياسة خصوصية.
- [ ] روابط الناشر.
- [ ] كل اللغات مكتملة.
- [ ] اختبار حزمة على واتساب حقيقي.

## التوقيع

- **Play App Signing** مفعّل (Google يحتفظ بمفتاح التوزيع، وأنت تحتفظ بمفتاح الرفع).
- مفتاح الرفع الحالي: `%USERPROFILE%\.stickerworld-keys\stickerworld-upload.jks`
  وخصائصه في `keystore.properties` بنفس المجلد — **خارج المستودع**.
- `app/build.gradle.kts` يقرأ الخصائص من هناك تلقائيًا، ويمكن تجاوز المسار بمتغيّر
  البيئة `STICKERWORLD_KEYSTORE` في CI.
- 🔴 **احتفظ بنسختين احتياطيتين** من `stickerworld-upload.jks` + `keystore.properties`
  (قرص خارجي + مدير كلمات مرور). فقدانهما يعني عدم القدرة على تحديث التطبيق إطلاقًا،
  واضطرارك لطلب إعادة تعيين مفتاح الرفع من Google.
- لا تغيّر مفتاح الرفع بعد أول رفع.

## الأوامر

```powershell
.\scripts\preflight-release.ps1     # يبني AAB موقّعًا ويتحقق من كل شيء
.\scripts\preflight-release.ps1 -SkipBuild   # يتحقق من AAB موجود
.\gradlew.bat :app:bundleRelease    # البناء فقط
.\gradlew.bat :app:assembleRelease  # APK مباشر للتوزيع اليدوي
```

`preflight-release.ps1` يفحص: `applicationId`، `versionCode`، مفتاح الرفع، معرّفات
AdMob الحقيقية، توقيع الحزمة (`jarsigner`)، محاذاة **16 KB** لكل `.so`، ووجود
`mapping.txt`، ثم ينسخ الحزمة إلى `release\<versionName>-<versionCode>\` مع SHA-256.

## 16 KB

```powershell
$lib = "app\build\intermediates\merged_native_libs\release\out\lib\arm64-v8a"
Get-ChildItem $lib -Filter *.so | ForEach-Object { readelf -l $_.FullName | Select-String LOAD }
```

يجب `0x4000`. (على Windows: `llvm-readelf` من `C:\Android\sdk\ndk\*`.)

## AdMob — قبل أول رفع إنتاجي

معرّف التطبيق `ca-app-pub-7565296297970041~5254291989` هو تطبيق `Sticker World` المرتبط بـ Google Play
على الحزمة `com.rn0x.stickerworld`، والوحدات: بانر `…/2373279095`، بيني `…/4699050372` — كلها مضبوطة في `app/build.gradle.kts`.
(التطبيق القديم `~8071062015` ووحداته السابقة لم تعد مستخدمة.)

تفاصيل المتابعة:

1. **App review** في AdMob (حالة «يتطلب مراجعة») — لا تُخدم إعلانات حقيقية قبل الاعتماد.
2. **Privacy & messaging**: رسالة EEA/UK + رسالة الولايات المتحدة.
3. **App-ads.txt** (تحت) + التحقق منه من AdMob.

## app-ads.txt

الملف `app-ads.txt` في جذر المشروع يُرفع إلى **جذر الدومين** (نفس المجلد الذي يحتوي `privacy-policy/`):

```
https://stickerworld.i8x.net/app-ads.txt
```

المحتوى (سطر واحد):

```
google.com, pub-7565296297970041, DIRECT, f08c47fec0942fa0
```

- الصفحة الحية: `https://stickerworld.i8x.net/privacy-policy/`.
- في Play Console → **Store settings → Store listing contact details → Website** ضع
  `https://stickerworld.i8x.net/` — هذا هو الدومين الذي يقرأ منه AdMob الملف.
- AdMob يفحص أولًا `stickerworld.i8x.net/app-ads.txt` ثم `i8x.net/app-ads.txt`.
- بعد النشر: AdMob → **Apps → app-ads.txt** → **Check for updates** (حتى 24 ساعة).

## Play Console — مسار الإنتاج (بلا مسار اختبار)

1. **Create app**: الاسم `Sticker World: Voice Stickers`، اللغة الافتراضية `en-US`،
   النوع App، مجاني.
2. **App content** (كلها إلزامية قبل الإنتاج):
   - Privacy policy → رابط الصفحة في `privacy-policy/index.html` بعد نشرها.
   - Ads → **نعم، يحتوي إعلانات**.
   - App access → كل المحتوى متاح بلا تسجيل دخول.
   - Content rating → استبيان IARC.
   - Target audience → 13+ فقط (لا تشمل تحت 13).
   - Data safety → طابق جدول `privacy-policy/README.md`.
   - Government apps = لا، Financial features = لا، Health = لا.
   - **News app** = لا (إلزامي في 2026).
3. **Store listing**: الأصول من `brand/store/` والنصوص من `docs/store-listing.md`.
4. **Production → Create new release** → ارفع `release\<version>-<code>\*.aab` →
   Play App Signing → Release notes (عربي + إنجليزي) → **Next** → **Save**.
5. **Countries/regions** → اختر الأسواق.
6. **Publishing overview** → حلّ كل التنبيهات → **Send for review**.
7. أول مراجعة تأخذ عادة **1–7 أيام**. لا يوجد مسار «إنتاج فوري»؛ الاختبار الداخلي
   اختياري لتجربة الحزمة نفسها قبل الإرسال.

### Release notes جاهزة

```
ar: الإصدار الأول — إنشاء ملصقات واتساب صوتية ومتحركة من الفيديو والصور والتسجيل المباشر.
en: First release - build WhatsApp voice and animated sticker packs from video, photos and live recording.
```

## بعد النشر

- Vitals أسبوعيًا.
- شكاوى «لا تُضاف» أولًا.
- تحديث عند تغيّر واتساب.
- احتفظ بالخرائط.


## صفحة المتجر

- الاسم (en-US): `Sticker World: Voice Stickers` — 29/30.
- الاسم (ar): `عالم الملصقات: ملصقات صوتية` — 27/30.
- الفئة: **التخصيص**. العلامات: محرر الصور · رموز الإيموجي · الرموز المعبّرة · تعديل الفيديو · مسجّل الصوت.
- النصوص الكاملة (اسم/قصير/طويل، عربي وإنجليزي) في `docs/store-listing.md` — المصدر الوحيد للحقيقة.
- وصف قصير ≤ 80 حرفًا.
- وصف طويل ≤ 4000 حرف بلا HTML ولا تنسيق.
- 8 لقطات لكل لغة.
- Feature graphic 1024×500.
- فيديو 15–30s.
- كلمات: `voice stickers`, `sticker maker`, `audio stickers`, `WAStickerApps`.
- لا تذكر «إزالة الإعلانات» أو أي شراء — الإعلانات دائمة.

## APK

- Universal APK موقّع.
- SHA-256 منشور.
- تحذير المصدر.
- تحديث يدوي.

## بعد النشر

- Vitals أسبوعيًا.
- شكاوى «لا تُضاف» أولًا.
- تحديث عند تغيّر واتساب.
- احتفظ بالخرائط.

## الرفض الشائع

| السبب | الحل |
|---|---|
| target API | 36 |
| 16KB | أعد بناء native |
| Data safety | طابق SDK الإعلانات |
| علامة تجارية | لا WhatsApp في الاسم |
| صلاحيات | احذف غير المبرر |
| إعلانات | طابق Data safety + app-ads.txt |
