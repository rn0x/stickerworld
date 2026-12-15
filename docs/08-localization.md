# اللغات والتعريب

## اللغات

| اللغة | كود | اتجاه | الحالة |
|---|---|---|---|
| الإنجليزية | `en` | LTR | أساس |
| العربية | `ar` | RTL | أساس |
| الإسبانية | `es` | LTR | v1 |
| البرتغالية | `pt` | LTR | v1 |
| الإندونيسية | `id` | LTR | v1 |
| التركية | `tr` | LTR | v1 |
| الفرنسية | `fr` | LTR | v1 |
| الهندية | `hi` | LTR | v1 |
| الأردية | `ur` | RTL | v1 |
| الروسية | `ru` | LTR | v1 |
| الألمانية | `de` | LTR | v1 |

## القواعد

1. لا نص في الكود — كل شيء في `strings.xml`.
2. لا تجميع جمل بـ `+`. استخدم `%1$s` / `%1$d`.
3. الأعداد والجمع عبر `plurals` (`one`, `other`, `few`, `many`, `zero` حسب اللغة).
4. لا تفترض طول النص (الألمانية أطول 30%).
5. لا تضع نصًا داخل صورة.
6. الأسماء التجارية لا تُترجم.
7. `contentDescription` و`announceForAccessibility` مترجمتان أيضًا.
8. الأرقام: استخدم `NumberFormat` مع `Locale` الحالي.
9. التواريخ: `DateTimeFormatter.ofLocalizedDate` أو صيغة محلية.
10. وحدات: KB/MB/ثانية قابلة للترجمة.

## المفاتيح

```
onboarding_title
onboarding_skip
home_create_sticker
editor_tool_crop
editor_size_meter
pack_add_to_whatsapp
pack_added
error_pack_too_few
error_sticker_too_large
sound_record_start
```

- بادئة حسب الشاشة.
- لا مفاتيح عامة مثل `ok`/`cancel` إلا في `common_*`.
- لا تعِد استخدام مفتاح بمعنى مختلف.

## الجمع

```xml
<plurals name="pack_sticker_count">
  <item quantity="zero">لا ملصقات</item>
  <item quantity="one">ملصق واحد</item>
  <item quantity="two">ملصقان</item>
  <item quantity="few">%d ملصقات</item>
  <item quantity="many">%d ملصقًا</item>
  <item quantity="other">%d ملصق</item>
</plurals>
```

- العربية تحتاج `zero/one/two/few/many/other`.
- الإنجليزية `one/other`.

## RTL

- `android:supportsRtl="true"`.
- `LayoutDirection` تلقائي.
- أيقونات `autoMirrored` (رجوع، مشاركة، ترتيب).
- لا تقلب الصور/الشعار.
- اختبر كل شاشة بالعربية.

## لغة التطبيق

- `AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ar"))`.
- Android 13+: تظهر في إعدادات النظام تلقائيًا (`localeConfig`).
- خيار «لغة النظام» في الإعدادات.
- إعادة التشغيل الآمنة (Activity recreate) مع الحفاظ على الحالة.

## سير العمل

1. المفاتيح تُضاف بالإنجليزية أولًا.
2. تصدير CSV: `key,en,context,maxLength`.
3. ترجمة بشرية/مراجعة.
4. استيراد.
5. فحص `lint` للترجمات الناقصة.
6. لقطات لكل لغة.

## الاختبار

- [ ] لا نصوص إنجليزية داخل الشاشة العربية.
- [ ] لا نص مقطوع/فائض.
- [ ] الأرقام والجمع صحيحة.
- [ ] RTL سليم في المحرر والحزم.
- [ ] TalkBack يقرأ بشكل صحيح.
- [ ] تغيير اللغة لا يفقد المسودة.
- [ ] الأسماء الطويلة (ألمانية/إندونيسية) لا تكسر الأزرار.
