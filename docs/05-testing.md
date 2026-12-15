# الاختبارات

## الاستراتيجية

| المستوى | الأدوات | ما يُغطّى |
|---|---|---|
| Unit | JUnit4, MockK, Turbine | spec, budget, manifest, zip, Ogg, clip |
| Contract | Robolectric/JVM | provider columns, getType, path safety |
| Integration | instrumented | encode→decode→verify, Opus duration |
| UI | Compose Test | إنشاء، إضافة، رفض، استيراد |
| Fuzz | مولّد بسيط | ZIP/WebP/JSON |
| Benchmark | Macrobenchmark | startup, scroll, encode |
| Manual | جهاز + واتساب | add/update/sound |

## عقد Provider

```kotlin
assertEquals(expectedMetadataColumns, cursor.columnNames.toList())
assertEquals(expectedStickerColumns, stickerCursor.columnNames.toList())
assertNull(provider.openAssetFile(traversalUri, "r"))
assertNull(provider.openAssetFile(unknownFileUri, "r"))
assertNotNull(provider.openAssetFile(validUri, "r"))
```

## الوسائط

- 512×512.
- ≤ 100KB ثابت / ≤ 500KB متحرك.
- ≤ 10s.
- Opus يقرأ بـ `MediaExtractor`، المدة ±50ms.
- إلغاء لا يسرّب.

## الحالات

| الحالة | المتوقع |
|---|---|
| حزمة 2 ملصقات | رفض |
| 31 ملصقًا | رفض |
| خلط | رفض |
| 511×512 | رفض |
| 501KB | رفض |
| 10.1s | رفض |
| صوت 1.1MB | رفض |
| صوت 11s | رفض |
| `.m4a` بـ edts | رفض/تحويل |
| حزمة صالحة | قبول |

## Fuzz corpus

- zip بأسماء غريبة.
- webp رأس تالف.
- manifest بحقول ناقصة/زائدة.
- json ضخم.
- صوت بامتداد خاطئ.

## الاختبارات اليدوية

- إضافة حزمة ثابتة/متحركة/بصوت.
- تحديث حزمة.
- 3 و30 ملصقًا.
- Business.
- حذف التطبيق.
- جهاز بلا GMS.
- وضع الطيران.
- شراء/استرداد.

## الأداء

| القياس | الهدف |
|---|---|
| Startup | ≤ 1.5s |
| Editor open | ≤ 400ms |
| 3s video | ≤ 2.5s |
| Export 30 | ≤ 10s |
| Jank | < 1% |

## CI

```yaml
- ./gradlew ktlintCheck detekt lintDebug testDebugUnitTest
- ./gradlew :app:assembleRelease
```

- احفظ التقارير وmapping.
- فشل = منع الدمج.

## المصفوفة

API 26/29/33/34/35/36 + 2GB + بلا GMS.

## سجل النتائج

سجّل كل قياس في هذا الملف مع الجهاز/الإصدار/التاريخ.
