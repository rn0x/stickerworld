---
name: Compose Sticker Editor
description: Use when building the 512x512 sticker canvas, gestures, tool dock, undo/redo, text overlays, preview animation, autosave drafts, RTL text, or editor performance in Jetpack Compose.
---

# محرر Compose

## متى تستخدم
- بناء/تعديل شاشة المحرر.
- مشكلة إيماءات أو قص أو دوران.
- بطء أو jank داخل المحرر.
- نص عربي/RTL غير صحيح.
- Undo/Redo أو حفظ مسودة.

## الحالة

```kotlin
data class EditorState(
    val canvas: Int = 512,
    val transform: Transform = Transform(),
    val crop: RectF? = null,
    val filter: Filter = Filter.None,
    val text: TextOverlay? = null,
    val stroke: StrokeStyle = StrokeStyle.white8,
    val shadow: Boolean = false,
    val frames: FrameTimeline = FrameTimeline.empty,
    val selectedFrame: Int = 0,
    val playing: Boolean = true,
    val tool: Tool = Tool.Crop,
)

sealed interface EditorIntent {
    data class Pan(val dx: Float, val dy: Float) : EditorIntent
    data class Zoom(val factor: Float, val focus: Offset) : EditorIntent
    data class Rotate(val degrees: Float) : EditorIntent
    data object Flip : EditorIntent
    data class SetText(val value: String) : EditorIntent
    data object Undo : EditorIntent
    data object Redo : EditorIntent
    data object SaveDraft : EditorIntent
}
```

- `EditorViewModel` يملك `StateFlow<EditorState>`.
- الرسم على `Canvas` واحد؛ لا `Composable` لكل عنصر.
- لا تحتفظ بـ `Bitmap` داخل `@Composable` state (استخدم `remember` + مالك واضح).

## اللوحة

```kotlin
Box(
    Modifier
        .aspectRatio(1f)
        .clip(RoundedCornerShape(24.dp))
        .background(checkerboard())
        .pointerInput(Unit) {
            detectTransformGestures { centroid, pan, zoom, rotation ->
                onIntent(Transform(pan, zoom, rotation, centroid))
            }
        }
) {
    Canvas(Modifier.fillMaxSize()) {
        withTransform({ translate(...); scale(...); rotate(...) }) {
            drawImage(image)
        }
        drawStickerStroke(...)
        text?.let { drawText(it) }
    }
}
```

- الشبكة الشفافة (checkerboard) تُرسم بـ `drawRect` صغير أو shader، لا صورة.
- حدود الشاشة: `clipToBounds`.
- الحواف: `drawRoundRect` بحد أبيض 8px **داخل** 512.

## الإيماءات

- `detectTransformGestures` للـ pan/zoom/rotate.
- `detectTapGestures` للاختيار.
- `awaitEachGesture` عند الحاجة للتمييز بين السحب والقص.
- احفظ `Transform` كنسب (0..1) لا بكسلات، حتى تعمل كل الأحجام.
- رتّب التحويل: `translate → rotate → scale` (ثابت وموثّق).
- لا تستخدم `graphicsLayer` لتغيير أبعاد الصورة النهائية؛ الرسم النهائي بـ `Canvas` على bitmap 512.

## النص

- استخدم `TextMeasurer` + `drawText` على Canvas.
- النص العربي يُشكّل تلقائيًا في Compose؛ لا تكتب مُشكّلًا يدويًا.
- `TextStyle(textDirection = TextDirection.Content)`.
- في واجهة الإدخال استخدم `BasicTextField` مع `TextDirection` حسب المحتوى.
- لا تقطع النص إلى أحرف؛ استخدم `min`/`max` على المستطيل.
- غلّف السطر تلقائيًا عند الحواف.

## Undo/Redo

- `ArrayDeque<EditorState>` بحجم أقصى 30.
- سجّل فقط التغييرات الدلالية (انتهاء إيماءة/تغيير نص)، لا كل إطار.
- `undoredo` يعيد `Bitmap`؟ لا؛ يعيد الحالة (transform/filter/text/crop).
- بعد التصدير: امسح stack.

## المعاينة

- `LaunchedEffect(playing, frames)`:
  - `withFrameNanos` أو `delay(frame.durationMs)`.
  - أعد رسم `currentFrame` فقط.
- لا تُشغّل الفيديو الأصلي أثناء التحرير؛ استخدم إطارات مصغّرة 512.
- عند `ON_STOP` أوقف التشغيل.

## المسودة

- كل تغيير دلالي → `saveDraft` بعد 2s debounce.
- المسار: `cache/drafts/<draftId>/state.json` + `source.bin` (أو `sourceUri` مع صلاحية دائمة).
- عند الفتح: إن وُجدت مسودة أحدث من المصدر → اسأل «استعادة؟».
- احذف المسودات الأقدم من 7 أيام.

## الأداء

- `derivedStateOf` للقيم المشتقة.
- `remember` للـ Paint/Path/TextMeasurer.
- لا `Bitmap` جديد لكل إعادة رسم.
- لا `collectAsState()` في المحرر؛ `collectAsStateWithLifecycle`.
- `Modifier.drawWithCache` للعناصر الثابتة.
- صوّر 512 فقط للمعاينة؛ العرض النهائي عند التصدير.

## إمكانية الوصول

- كل أداة: `contentDescription` + `stateDescription` للحالة النشطة.
- أهداف لمس ≥ 48dp.
- دعم تكبير الخط (لا تحصر النص في ارتفاع ثابت).
- لا تعتمد على اللون وحده (حد/أيقونة/نص).

## أخطاء شائعة

| المشكلة | السبب | الحل |
|---|---|---|
| الصورة مقلوبة | تجاهل EXIF/الدوران | استخدم `ImageDecoder` أو اقرأ EXIF |
| القص يزيح | تحويل بين إحداثيات الشاشة واللوحة | اشتغل دائمًا بإحداثيات 512 |
| الوميض | إعادة إنشاء Bitmap كل إطار | أعد استخدام canvas/bitmap |
| النص العربي مقلوب | `TextDirection` خطأ | `Content` |
| ANR عند التصدير | عمل على Main | `Dispatchers.Default` |
| فقدان العمل | لا مسودة | autosave + استعادة |

## مراجع
- `docs/07-branding.md`
- `skills/sticker-media-pipeline/SKILL.md`
