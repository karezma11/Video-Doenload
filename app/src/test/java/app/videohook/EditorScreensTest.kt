package app.videohook

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import app.videohook.edit.Clip
import app.videohook.edit.Cut
import app.videohook.edit.Cutout
import app.videohook.edit.Dress
import app.videohook.edit.Editor
import app.videohook.edit.Frame
import app.videohook.edit.Kind
import app.videohook.edit.Layer
import app.videohook.edit.Look
import app.videohook.edit.Motion
import app.videohook.edit.Noise
import app.videohook.edit.Project
import app.videohook.edit.Screen
import app.videohook.edit.Shape
import app.videohook.edit.Song
import app.videohook.edit.Sound
import app.videohook.edit.Spot
import app.videohook.edit.Stills
import app.videohook.edit.Style
import app.videohook.edit.Template
import app.videohook.edit.Tune
import app.videohook.edit.Words
import app.videohook.player.Track
import app.videohook.ui.CropScreen
import app.videohook.ui.EditorActions
import app.videohook.ui.EditorPage
import app.videohook.ui.EditorScreen
import app.videohook.ui.EditorScreenActions
import app.videohook.ui.EditorState
import app.videohook.ui.HookTheme
import app.videohook.ui.NoiseChoice
import app.videohook.ui.Page
import app.videohook.ui.SaveChoice
import app.videohook.ui.SongChoice
import app.videohook.ui.StickerChoice
import app.videohook.ui.TemplateDetails
import app.videohook.ui.Tool
import app.videohook.ui.TemplateSearch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorScreensTest : ScreenTest() {
    private val done = mutableListOf<Any?>()
    private val clips by lazy { listOf(Clip.photo(sea, 2_500), Clip.photo(night, 1_800).copy(cut = Cut.WHIP), Clip.video(sea, 12_000).copy(cut = Cut.DISSOLVE, takeMs = 4_000)) }
    private val project by lazy { Project("one", clips = clips, words = listOf(Words("مساء الخير", y = 0.7f))) }

    private lateinit var editor: Editor
    private var state by mutableStateOf<EditorState?>(null)

    /** Works like the real one, only without a video. */
    private fun edit(first: EditorState, styles: List<Style> = emptyList(), dark: Boolean = false) {
        editor = Editor(first.project)
        state = first
        val actions = EditorScreenActions(
            onChange = { topic, change ->
                editor.change(topic, change)
                state = state!!.copy(project = editor.project, canUndo = editor.canUndo)
            },
            onTool = { state = state!!.copy(tool = it) }, onClip = { state = state!!.copy(clip = it) }, onWords = { state = state!!.copy(words = it) },
            onSettle = { editor.settle() }, onToggle = { done += "toggle" }, onSave = { done += "save" }, onUndo = { done += "undo" }, onStop = { done += "stop" },
            onShare = { done += "share" }, onSplit = { done += "split" }, onAdd = { done += "add" }, onReplace = { done += "replace" }, onTemplate = { done += it },
            onStyle = { done += it.name }, onKeep = { done += it }, onSong = { done += "song" }, onBeat = { done += it }, onShow = { done += "show" }, onRetry = { done += "retry" },
            onSeek = { done += it }, onLayer = { state = state!!.copy(layer = it, tool = Tool.LAYERS) }, onSound = { state = state!!.copy(sound = it) },
            onAddLayer = { done += "layer" }, onSticker = { done += "sticker" }, onScreen = { done += "screen $it" }, onLift = { done += "lift" }, onBehind = { done += "behind" },
            onCrop = { done += "crop $it" }, onNoise = { done += "noise" }, onRecord = { done += "record" }, onSoundOfVideo = { done += "video sound" }, onOtherSound = { done += "other" },
            onUnmix = { done += "unmix" }, onLeave = { done += "leave" },
        )
        compose.setContent {
            HookTheme(dark) { EditorScreen(state!!, styles, { 1_200 }, actions) { Box(it.testTag("preview").background(Brush.verticalGradient(listOf(Color(0xFF6E8FA3), Color(0xFFE3B58F))))) } }
        }
        settle()
    }

    private fun settle() {
        compose.waitForIdle()
        // Pictures load on other threads.
        Thread.sleep(400)
        compose.waitForIdle()
    }

    /** Also what is further down, or at the end of a row. */
    private fun tap(text: String, described: Boolean = false) =
        (if (described) compose.onAllNodesWithContentDescription(text) else compose.onAllNodesWithText(text)).onLast().performSemanticsAction(SemanticsActions.OnClick)

    @Test
    fun `the page offers templates, and opens what was begun`() {
        show(Page.EDITOR) { padding ->
            EditorPage(listOf(project, project.copy(id = "two", name = "رحلة الصيف")), emptyList(), padding, EditorActions({ done += "new" }, { done += it }, {}, { done += it }, { done += "remove $it" }))
        }
        capture("editor-page")
        compose.onNodeWithText("فيديو جديد").performClick()
        compose.onNodeWithText("رحلة الصيف").performClick()
        compose.onAllNodesWithContentDescription("حذف").onFirst().performClick()
        compose.onNodeWithText("هل تريد حذف هذا المشروع؟").assertIsDisplayed()
        compose.onAllNodesWithText("حذف").onLast().performClick()
        assertEquals(listOf<Any?>("new", "two", "remove one"), done)
    }

    @Test
    fun `the page at night with own templates`() {
        val style = Style("s", "أسلوبي", project.copy(look = Look.GOLD, frame = Frame.BARS))
        show(Page.EDITOR, dark = true) { EditorPage(emptyList(), listOf(style), it, EditorActions(onStyle = { style -> done += style.name })) }
        capture("editor-page-dark")
        compose.onNodeWithText("قوالبك").performClick()
        settle()
        capture("editor-page-own")
        compose.onNodeWithText("أسلوبي").performClick()
        assertEquals(listOf<Any?>("أسلوبي"), done)
    }

    @Test
    fun `templates are found by their words, and the best ones are kept together`() {
        var favorites by mutableStateOf(listOf<String>())
        show(Page.EDITOR) { EditorPage(listOf(project), emptyList(), it, EditorActions(onFavorite = { template -> favorites = if (template.name in favorites) favorites - template.name else listOf(template.name) + favorites }), favorites) }
        compose.onNodeWithText("المفضلة").assertDoesNotExist()
        compose.onNodeWithContentDescription("البحث في القوالب").performClick()
        compose.onNodeWithContentDescription("البحث في القوالب").performTextReplacement("مكه لا يوجد")
        compose.onNodeWithText("لا يوجد قالب يطابق هذه الكلمات.").assertIsDisplayed()
        compose.onNodeWithContentDescription("البحث في القوالب").performTextReplacement("تذكره سفر")
        settle()
        capture("editor-page-search")
        compose.onNodeWithText(text(Template.named("BOARDING_PASS")!!.title)).performClick()
        settle()
        compose.onNodeWithContentDescription("إضافة إلى المفضلة").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("BOARDING_PASS"), favorites)
    }

    @Test
    fun `the templates someone likes best have a place of their own`() {
        show(Page.EDITOR) { EditorPage(emptyList(), emptyList(), it, EditorActions(), listOf("KAABA_IS_NOT_ONE", "RAMADAN", "VELOCITY")) }
        tap("المفضلة")
        settle()
        capture("editor-page-favorites")
        compose.onNodeWithText(text(Template.named("RAMADAN")!!.title)).assertIsDisplayed()
        compose.onNodeWithText(text(Template.named("TREMOR")!!.title)).assertDoesNotExist()
    }

    @Test
    fun `a search ignores how the letters are written`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val search = TemplateSearch(context)
        val bag = search.find("تذكره سفر")
        assertEquals("BOARDING_PASS", bag.first().name)
        assertEquals(bag.map { it.name }, search.find("تِذكرة  سَفر ").map { it.name })
        assertEquals(Template.entries.size, search.find(" ").size)
        // Also by the kind.
        assertTrue(search.find(text(Kind.FAITH.title)).size >= Template.entries.count { it.kind == Kind.FAITH })
    }

    @Test
    fun `a template says what it is and asks for files`() {
        compose.setContent { HookTheme { Surface { TemplateDetails(Template.named("RAMADAN")!!) { done += "choose" } } } }
        settle()
        capture("editor-template")
        compose.onNodeWithText("اختيار الصور ومقاطع الفيديو").performScrollTo().performClick()
        assertEquals(listOf<Any?>("choose"), done)
    }

    @Test
    fun `templates are put on the video from the editor`() {
        edit(EditorState(project), listOf(Style("s", "أسلوبي", project.copy(look = Look.GOLD))))
        capture("editor-templates")
        compose.onNodeWithText(text(Template.named("VELOCITY")!!.title)).performClick()
        tap("قوالبك")
        settle()
        compose.onNodeWithText("أسلوبي").performClick()
        assertEquals(listOf<Any?>(Template.named("VELOCITY")!!, "أسلوبي"), done)
        compose.onNodeWithText("حفظ قالبًا").assertIsEnabled()
    }

    private fun text(id: Int) = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>().getString(id)

    @Test
    fun `a clip is made shorter, moved and removed`() {
        edit(EditorState(project, clip = 2, tool = Tool.CLIP))
        capture("editor-clip")
        tap("تقديم")
        assertEquals(listOf(sea, sea, night), state!!.project.clips.map { it.address })
        assertEquals(1, state!!.clip)
        tap("تكرار")
        assertEquals(4, state!!.project.clips.size)
        tap("تقسيم")
        tap("استبدال")
        tap("حذف")
        assertEquals(3, state!!.project.clips.size)
        compose.onNodeWithContentDescription("إضافة مقاطع").performClick()
        assertEquals(listOf<Any?>("split", "replace", "add"), done)
    }

    @Test
    fun `words are written, styled and moved with a finger`() {
        edit(EditorState(project, tool = Tool.WORDS))
        tap("مساء الخير")
        settle()
        capture("editor-words")
        compose.onNode(hasSetTextAction()).performTextReplacement("صباح النور")
        tap("متوهج")
        tap("كلمة كلمة")
        tap("في النهاية")
        settle()
        capture("editor-words-more")
        val words = state!!.project.words.single()
        assertEquals("صباح النور", words.text)
        assertTrue(words.fromMs < 0)
        // The words stay under the finger, however few of its steps arrive.
        for (steps in listOf(300L, 30L)) {
            val from = state!!.project.words.single().y
            compose.onNodeWithTag("preview").performTouchInput { swipe(Offset(centerX, height * 0.6f), Offset(centerX, height * 0.4f), steps) }
            compose.waitForIdle()
            assertEquals("after $steps ms", from - 0.2f, state!!.project.words.single().y, 0.005f)
        }
        tap("إضافة نص")
        assertEquals(2, state!!.project.words.size)
    }

    @Test
    fun `sound, transitions, motion and speed`() {
        edit(EditorState(project, clip = 1, tool = Tool.SOUND))
        tap("أغنية")
        compose.runOnIdle { state = state!!.copy(project = project.copy(song = Song("song:", "على ضفاف النيل", 200_000)), clip = 2) }
        editor.change { it.copy(song = Song("song:", "على ضفاف النيل", 200_000)) }
        settle()
        capture("editor-sound")
        tap("تبديل المقاطع مع الإيقاع")
        compose.onNodeWithText("الانتقال").performScrollTo().performClick()
        settle()
        capture("editor-cut")
        tap("ومضة")
        assertEquals(Cut.FLASH, state!!.project.clips[2].cut)
        tap("تطبيق على كل المقاطع")
        assertEquals(listOf(Cut.NONE, Cut.FLASH, Cut.FLASH), state!!.project.clips.map { it.cut })
        compose.onNodeWithText("الحركة").performScrollTo().performClick()
        tap("نبض")
        assertEquals(Motion.PULSE, state!!.project.clips[2].motion)
        compose.onAllNodesWithText("السرعة").onLast().performScrollTo().performClick()
        settle()
        capture("editor-speed")
        tap("بطيئة في الوسط")
        assertEquals(listOf<Any?>("song", true, "show", "show", "show"), done)
    }

    @Test
    fun `colors, effects, frames and sizes at night`() {
        edit(EditorState(project.copy(look = Look.WARM), tool = Tool.LOOK, canUndo = true), dark = true)
        capture("editor-look")
        tap("سينما")
        assertEquals(Look.CINEMA, state!!.project.look)
        compose.onNodeWithText("المؤثرات").performScrollTo().performClick()
        settle()
        capture("editor-sparks")
        compose.onNodeWithText("الإطار").performScrollTo().performClick()
        settle()
        capture("editor-frame")
        tap("سينما")
        assertEquals(Frame.BARS, state!!.project.frame)
        compose.onNodeWithText("الأبعاد").performScrollTo().performClick()
        settle()
        tap("مربع 1:1")
        settle()
        capture("editor-shape")
        assertEquals(Shape.SQUARE, state!!.project.shape)
        compose.onNodeWithContentDescription("تراجع").assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("إعادة").assertIsNotEnabled()
        assertEquals(listOf<Any?>("undo"), done)
    }

    private val star = Layer("⭐", Layer.Kind.STICKER, atMs = 0, takeMs = 4_000, spot = Spot(0.5f, 0.3f, 0.3f))
    private val small by lazy { Layer(night, Layer.Kind.PHOTO, 1.5f, atMs = 0, takeMs = 6_000, spot = Spot(0.7f, 0.7f, 0.4f), cutout = Cutout.ROUNDED) }

    @Test
    fun `something is laid over the video, moved, turned and taken away`() {
        edit(EditorState(project.copy(layers = listOf(small, star)), tool = Tool.LAYERS))
        capture("editor-layers")
        // The star is at the top, where the finger finds it.
        compose.onNodeWithTag("preview").performTouchInput { click(Offset(centerX, height * 0.3f)) }
        settle()
        assertEquals(1, state!!.layer)
        capture("editor-layer")
        compose.onNodeWithTag("preview").performTouchInput { swipe(Offset(centerX, height * 0.3f), Offset(width * 0.3f, height * 0.6f), 200) }
        compose.waitForIdle()
        assertEquals(0.3f to 0.6f, state!!.project.layers[1].spot.run { Math.round(x * 100) / 100f to Math.round(y * 100) / 100f })
        compose.onNodeWithTag("preview").performTouchInput {
            pinch(Offset(width * 0.25f, height * 0.6f), Offset(width * 0.1f, height * 0.6f), Offset(width * 0.35f, height * 0.6f), Offset(width * 0.5f, height * 0.6f), 200)
        }
        compose.waitForIdle()
        assertTrue("${state!!.project.layers[1].spot}", state!!.project.layers[1].spot.size > 0.8f)
        tap("نقطة هنا")
        assertEquals(1, state!!.project.layers[1].keys.size)
        settle()
        tap("إزالة النقطة")
        assertEquals("it stays where it was", state!!.project.layers[1].spotAt(1_200), state!!.project.layers[1].spot)
        tap("طوال الفيديو")
        assertEquals(state!!.project.lengthMs, state!!.project.layers[1].endMs)
        tap("حذف")
        assertEquals(listOf(small), state!!.project.layers)
        tap("العنصر 1", described = true)
        settle()
        capture("editor-layer-photo")
        tap("دائرة")
        assertEquals(Cutout.CIRCLE, state!!.project.layers[0].cutout)
        tap("إخفاء لون")
        tap("اقتصاص وتدوير")
        tap("صورة أو فيديو")
        tap("ملصق")
        assertEquals(listOf<Any?>("screen 0", "crop 0", "layer", "sticker"), done)
    }

    @Test
    fun `only the people in a picture stay, or everything but a color`() {
        edit(EditorState(project.copy(layers = listOf(small.copy(screen = Screen()), star)), tool = Tool.LAYERS, layer = 0))
        compose.onNodeWithText("إزالة الخلفية وراء الأشخاص").performScrollTo().assertIsOff()
        compose.onNodeWithText("إخفاء لون").assertIsOn()
        tap("إزالة الخلفية وراء الأشخاص")
        compose.waitForIdle()
        assertEquals(true to null, state!!.project.layers[0].run { person to screen })
        compose.onNodeWithText("إزالة الخلفية وراء الأشخاص").assertIsOn()
        compose.onNodeWithText("إخفاء لون").assertIsOff()
        capture("editor-layer-person")
        tap("إزالة الخلفية وراء الأشخاص")
        assertEquals(small, state!!.project.layers[0])
        tap("العنصر 2", described = true)
        compose.waitForIdle()
        compose.onNodeWithText("إزالة الخلفية وراء الأشخاص").assertDoesNotExist()
    }

    @Test
    fun `a sound that leaves its row stays with the finger`() {
        val sounds = listOf(Sound("file:///pop", "فرقعة", Sound.Kind.EFFECT, 400, atMs = 3_000), Sound("file:///voice", "صوتي", Sound.Kind.VOICE, 2_000, atMs = 3_000))
        edit(EditorState(project.copy(sounds = sounds), clip = 2, tool = Tool.SOUND, sound = 0))
        val length = state!!.project.lengthMs
        compose.onNodeWithContentDescription("فرقعة").performTouchInput {
            down(center)
            repeat(40) { moveBy(Offset(-4f, 0f)) }
            up()
        }
        val moved = 3_000 - state!!.project.sounds[0].atMs
        // 160 pixels, less the few that make it a drag, on a line that is a little shorter than the screen is wide.
        assertTrue("$moved of $length", moved in (length * 125 / 700)..(length * 160 / 660))
    }

    @Test
    fun `sounds are moved with a finger and fade`() {
        val sounds = listOf(Sound("file:///pop", "فرقعة", Sound.Kind.EFFECT, 900, atMs = 1_000), Sound("file:///voice", "", Sound.Kind.VOICE, 5_000, atMs = 1_500))
        edit(EditorState(project.copy(sounds = sounds, song = Song("song:", "على ضفاف النيل", 200_000)), clip = 2, tool = Tool.SOUND))
        capture("editor-sounds")
        compose.onNodeWithContentDescription("فرقعة").performTouchInput { swipe(center, center + Offset(300f, 0f), 200) }
        settle()
        assertEquals(0, state!!.sound)
        val moved = state!!.project.sounds[0].atMs
        assertTrue("$moved", moved in 3_500..5_500)
        capture("editor-sound-chosen")
        tap("ابدأ من هنا")
        assertEquals(1_200L, state!!.project.sounds[0].atMs)
        tap("تكرار")
        assertEquals(3, state!!.project.sounds.size)
        listOf("مؤثر صوتي", "تسجيل صوت", "صوت من فيديو", "ملف آخر", "فصل صوت المقطع").forEach { tap(it) }
        assertEquals(listOf<Any?>("noise", "record", "video sound", "other", "unmix"), done)
        compose.runOnIdle { state = state!!.copy(recording = 0.6f, playing = true) }
        settle()
        capture("editor-recording")
        compose.onNodeWithContentDescription("إيقاف التسجيل").performClick()
        assertEquals("record", done.last())
    }

    @Test
    fun `a clip gets its own colors, and its speed is drawn`() {
        edit(EditorState(project, clip = 2, tool = Tool.LOOK))
        compose.onNodeWithText("ألوان هذا المقطع").performScrollTo()
        compose.onNodeWithText("الإضاءة").performScrollTo()
        compose.runOnIdle { state!!.let { shown -> editor.change { it.change(2) { clip -> clip.copy(dress = Dress(tune = Tune(light = 0.4f, warmth = -0.2f))) } }; state = shown.copy(project = editor.project) } }
        settle()
        capture("editor-tune")
        tap("تطبيق على كل المقاطع")
        assertEquals(List(3) { 0.4f }, state!!.project.clips.map { it.dress.tune.light })
        tap("إعادة الضبط")
        assertEquals(Dress.NONE, state!!.project.clips[2].dress)
        compose.onAllNodesWithText("السرعة").onLast().performScrollTo().performClick()
        settle()
        compose.onNodeWithContentDescription("رسم السرعة").performScrollTo().performTouchInput { swipe(Offset(4f, height * 0.9f), Offset(width - 4f, height * 0.1f), 300) }
        settle()
        capture("editor-speed-drawn")
        val drawn = state!!.project.clips[2].drawn
        assertTrue("$drawn", drawn.first() < 0.5f && drawn.last() > 2.5f)
        tap("ثابتة")
        assertEquals(emptyList<Float>(), state!!.project.clips[2].drawn)
    }

    @Test
    fun `a picture is cropped, turned and mirrored`() {
        val picture = runBlocking { Stills.of(ApplicationProvider.getApplicationContext(), Clip.photo(sea)) }!!
        compose.setContent { HookTheme { CropScreen(picture, Dress.NONE, { done += it }, { done += "close" }) } }
        settle()
        compose.onNodeWithTag("crop").performTouchInput { swipe(Offset(1f, 1f), Offset(width * 0.25f, height * 0.25f), 200) }
        settle()
        capture("editor-crop")
        compose.onNodeWithText("تم").performClick()
        val crop = (done.single() as Dress).crop
        listOf(crop.left, crop.top, crop.right, crop.bottom).zip(listOf(0.25f, 0.25f, 1f, 1f)).forEach { (at, wanted) -> assertEquals(wanted, at, 0.03f) }
        tap("مربع 1:1")
        tap("تدوير")
        tap("عكس")
        settle()
        capture("editor-crop-turned")
        compose.onNodeWithText("تم").performClick()
        val dress = done.last() as Dress
        assertEquals(1 to true, dress.turns to dress.mirrored)
        assertEquals(1f, dress.ratio(picture.width.toFloat() / picture.height), 0.02f)
        tap("إعادة الضبط")
        compose.onNodeWithText("تم").performClick()
        assertEquals(Dress.NONE, done.last())
    }

    @Test
    fun `a video is saved in the wanted size, or as a moving picture`() {
        var cover by mutableStateOf<Long?>(null)
        compose.setContent { HookTheme { Surface { SaveChoice(project.copy(coverMs = cover), 1_200, Quality.FULL, Quality.entries, { cover = it }) { done += it } } } }
        settle()
        capture("editor-save")
        compose.onNodeWithText("4K").performClick()
        compose.onNodeWithText("اللحظة المعروضة", substring = true).performClick()
        assertEquals(1_200L, cover)
        compose.onNodeWithText("حفظ").performClick()
        compose.onNodeWithText("صورة متحركة (GIF)").performClick()
        settle()
        capture("editor-save-gif")
        compose.onNodeWithText("حفظ").performClick()
        assertEquals(listOf<Any?>(Output(Quality.ULTRA), Output(Quality.ULTRA, 1_200L until 4_200L)), done)
    }

    @Test
    fun `stickers and effects are chosen from all of them`() {
        compose.setContent { HookTheme { Surface { StickerChoice { done += it } } } }
        settle()
        capture("editor-stickers")
        compose.onNodeWithText("🔥").performClick()
        assertEquals(listOf<Any?>("🔥"), done)
    }

    @Test
    fun `sound effects are heard before they are added`() {
        compose.setContent { HookTheme { Surface { NoiseChoice({ done += it }, { done += it.name }) } } }
        settle()
        capture("editor-noises")
        compose.onNodeWithText("جرس").performClick()
        compose.onAllNodesWithContentDescription("إضافة").onFirst().performClick()
        assertEquals(listOf<Any?>(Noise.DING, "WHOOSH"), done)
    }

    @Test
    fun `the video is watched, saved and shared`() {
        edit(EditorState(project))
        compose.onNodeWithContentDescription("تشغيل").performClick()
        compose.onNodeWithText("حفظ").performClick()
        compose.runOnIdle { state = state!!.copy(saving = 0.4f) }
        settle()
        capture("editor-saving")
        compose.onNodeWithText("المتابعة في الخلفية").performClick()
        compose.onNodeWithText("إلغاء").performClick()
        compose.runOnIdle { state = state!!.copy(saving = null, saved = true) }
        settle()
        capture("editor-saved")
        compose.onNodeWithText("مشاركة").performClick()
        compose.runOnIdle { state = state!!.copy(saved = false, broken = true) }
        settle()
        capture("editor-broken")
        compose.onNodeWithText("إعادة المحاولة").performClick()
        assertEquals(listOf<Any?>("toggle", "save", "leave", "stop", "share", "retry"), done)
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = "ar-w360dp-h640dp-xhdpi")
    fun `a small phone has room for everything`() {
        edit(EditorState(project, words = 0, tool = Tool.WORDS))
        capture("editor-small")
        compose.onNodeWithContentDescription("تشغيل").assertIsDisplayed()
        compose.onNodeWithText("القوالب").assertExists()
    }

    @Test
    fun `a song is found by its name`() {
        val songs = listOf(Track("1", "content://1", false, "على ضفاف النيل", "فرقة النهر", seconds = 230), Track("2", "content://2", false, "ليلة صيف", "", seconds = 180))
        compose.setContent { HookTheme { Surface { SongChoice(songs, { done += it.title }, { done += "file" }, { done += "allow" }) } } }
        settle()
        capture("editor-songs")
        // Nothing stands before the length when it isn't known who sings.
        compose.onNodeWithText("\u20683:00\u2069").assertIsDisplayed()
        compose.onNodeWithText("إظهار أغاني الهاتف").performClick()
        compose.onNodeWithText("ملف آخر").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("أغنية غير موجودة")
        compose.onNodeWithText("لا توجد نتائج مطابقة.").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("ليله")
        compose.onNodeWithText("على ضفاف النيل").assertDoesNotExist()
        compose.onNodeWithText("ليلة صيف").performClick()
        assertEquals(listOf<Any?>("allow", "file", "ليلة صيف"), done)
    }
}
