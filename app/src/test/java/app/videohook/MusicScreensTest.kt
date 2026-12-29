package app.videohook

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTextReplacement
import app.videohook.data.KeptQueue
import app.videohook.data.Stopped
import app.videohook.data.Tags
import app.videohook.ui.AutoLists
import app.videohook.ui.CleanUp
import app.videohook.ui.QueueSheet
import app.videohook.ui.TagsEdit
import app.videohook.ui.TagsForm
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.videohook.data.PhoneMusic
import app.videohook.data.Playlist
import app.videohook.data.Playlists
import app.videohook.data.Recording
import app.videohook.data.Song
import app.videohook.engine.Format
import app.videohook.player.NowPlaying
import app.videohook.player.Queued
import app.videohook.player.Repeat
import app.videohook.player.Track
import app.videohook.ui.AddToList
import app.videohook.ui.HomeActions
import app.videohook.ui.HomePage
import app.videohook.ui.HomeStart
import app.videohook.ui.HookTheme
import app.videohook.ui.Marks
import app.videohook.ui.MusicActions
import app.videohook.ui.MusicPage
import app.videohook.ui.MusicPlace
import app.videohook.ui.Page
import app.videohook.ui.PlayerActions
import app.videohook.ui.PlayerScreen
import app.videohook.ui.QueueList
import app.videohook.ui.TrackActions
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

// Asking for a name isn't here: with a text field in a dialog, Compose never comes to rest under Robolectric.
class MusicScreensTest : ScreenTest() {
    private val songs = listOf(
        Song(1, "أغنية المطر", "فرقة النهر", "مواسم", 1, 214, 50),
        Song(2, "رحلة إلى الشمال", "سلمى الهادي", "طرق", 2, 187, 40),
        Song(3, "على ضفاف النيل", "فرقة النهر", "مواسم", 1, 305, 60),
        Song(4, "مساء الخير", null, null, 9, 65, 10),
        Song(5, "Blue Morning", "The Quiet Hours", "Early", 3, 241, 70),
        Song(6, "Slow Train", "The Quiet Hours", "Early", 3, 198, 71),
    )
    private val recordings = listOf(
        Song(11, "24 ديسمبر، 8:15 م", "تسجيل من واتساب", seconds = 34, recording = Recording.WHATSAPP),
        Song(12, "Call with Mona", "مكالمة مسجّلة", seconds = 412, recording = Recording.CALL),
        Song(13, "23 ديسمبر، 11:02 ص", "تسجيل من واتساب", seconds = 128, recording = Recording.WHATSAPP),
        Song(14, "محاضرة الأحد", "تسجيل صوتي", seconds = 3_720, recording = Recording.VOICE),
    )
    private val phone = PhoneMusic.Ready(songs, recordings)

    private fun video(id: String, title: String, author: String, picture: String?, seconds: Int = 230) =
        "https://www.youtube.com/watch?v=$id".let { Track(it, it, true, title, author, picture, seconds) }

    private val videos by lazy {
        listOf(
            video("aaaaaaaaaa1", "أجمل لحظات الشروق على البحر", "قناة الطبيعة", sea),
            video("aaaaaaaaaa2", "Ocean sounds for a quiet evening by the shore", "Waves", night),
            video("aaaaaaaaaa3", "عزف عود هادئ", "أوتار", sea, 3_900),
            video("aaaaaaaaaa4", "صوت المطر", "هدوء", night),
        )
    }
    private val recent by lazy { listOf(videos[1], songs[2].track, videos[2], songs[4].track) }
    private val lists by lazy {
        listOf(
            Playlist(Playlists.FAVORITES, "", listOf(videos[0], songs[0].track)),
            Playlist("road", "أغاني الطريق", listOf(songs[1].track, videos[2], songs[4].track, songs[2].track)),
            Playlist("new", "للمذاكرة", emptyList()),
        )
    }
    private val auto by lazy { AutoLists(listOf(songs[2].track, videos[2], songs[0].track), songs.take(3).map { it.track }, songs.takeLast(2).map { it.track }) }
    private val marks = Marks(songs[2].track.key, setOf(songs[0].track.key))
    private val now = NowPlaying(songs[2].track, playing = true, positionMs = 92_000, durationMs = 305_000, hasNext = true, hasPrevious = true)
    private val done = mutableListOf<Any>()
    private val tracks = TrackActions(
        onPlay = { list, start, shuffle -> done += Triple(list.size, list[start].title, shuffle) },
        onNext = { done += "next ${it.single().title}" }, onAdd = { done += "add ${it.size}" }, onFavorite = { done += "like ${it.title}" },
        onDownload = { done += "download $it" },
    )

    private fun music(place: MusicPlace? = null, dark: Boolean = false, phone: PhoneMusic = this.phone, actions: MusicActions = MusicActions(tracks = tracks)) =
        show(Page.MUSIC, dark, now) { MusicPage(phone, lists, recent, auto, marks, place, it, actions) }

    private fun home(start: HomeStart, dark: Boolean = false, actions: HomeActions = HomeActions(tracks = tracks), now: NowPlaying? = null) =
        show(Page.HOME, dark, now) { HomePage("", Find.Nothing, Format.VIDEO_BEST, start, marks, it, actions) }

    private val suggestions by lazy {
        Suggestions.State(listOf(Shelf(Reason.SONG, "عزف عود هادئ", videos), Shelf(Reason.ARTIST, "فرقة النهر", videos.reversed()), Shelf(Reason.NEW, null, videos.drop(1))))
    }

    @Test
    fun `the first page shows what was played, and suggestions that play in a row`() {
        home(HomeStart(recent, suggestions), actions = HomeActions(onFavorites = { done += "favorites" }, onMusic = { done += "music" }, tracks = tracks))
        capture("home-start")
        compose.onNodeWithText("المفضلة").performClick()
        compose.onNodeWithText("أغاني الهاتف").performClick()
        compose.onNodeWithText("على ضفاف النيل").performClick()
        compose.onNodeWithText("أجمل لحظات الشروق على البحر").performClick()
        assertEquals(listOf("favorites", "music", Triple(4, "على ضفاف النيل", null), Triple(4, "أجمل لحظات الشروق على البحر", null)), done)
    }

    @Test
    fun `the first page in dark theme while something plays`() {
        home(HomeStart(recent, suggestions.copy(loading = true)), dark = true, now = now)
        capture("home-start-dark")
    }

    @Test
    fun `the first page of a new person`() {
        home(HomeStart(suggestions = Suggestions.State(loading = true)))
        compose.onNodeWithText("يكفي اختيار «مشاركة»", substring = true).assertIsDisplayed()
        capture("home-new")
    }

    @Test
    fun `suggestions that didn't come can be asked for again`() {
        home(HomeStart(suggestions = Suggestions.State(failed = true)), actions = HomeActions(onRefresh = { done += "refresh" }))
        compose.onNodeWithText("إعادة المحاولة").performClick()
        compose.onNodeWithContentDescription("تحديث المقترحات").performClick()
        assertEquals(listOf<Any>("refresh", "refresh"), done)
    }

    @Test
    fun `a suggestion has a menu with everything else`() {
        home(HomeStart(emptyList(), suggestions.copy(shelves = suggestions.shelves.take(1))))
        fun choose(text: String) {
            compose.onAllNodesWithContentDescription("المزيد").onFirst().performClick()
            compose.onNodeWithText(text).performClick()
        }
        listOf("تشغيل بعد الأغنية الحالية", "إضافة إلى المفضلة", "إضافة إلى قائمة تشغيل", "تنزيل").forEach(::choose)
        val title = "أجمل لحظات الشروق على البحر"
        assertEquals(listOf<Any>("next $title", "like $title", "add 1", "download https://www.youtube.com/watch?v=aaaaaaaaaa1"), done)
    }

    @Test
    fun `the songs of the phone play from the tapped one, or all, or in any order`() {
        music()
        capture("music")
        compose.onNodeWithText("6 أغانٍ").assertIsDisplayed()
        compose.onNodeWithText("رحلة إلى الشمال").performClick()
        compose.onNodeWithText("تشغيل الكل").performClick()
        compose.onNodeWithText("تشغيل عشوائي").performClick()
        assertEquals(listOf(Triple(6, "رحلة إلى الشمال", null), Triple(6, "أغنية المطر", false)), done.take(2))
        assertEquals(6 to true, (done[2] as Triple<*, *, *>).let { it.first to it.third })
    }

    @Test
    fun `songs in another order, and a search that forgives spelling`() {
        music()
        compose.onNodeWithText("حسب الاسم").performClick()
        compose.onNodeWithText("الأحدث إضافةً").performClick()
        compose.onNodeWithText("تشغيل الكل").performClick()
        assertEquals("Slow Train", (done.single() as Triple<*, *, *>).second)
        compose.onNodeWithContentDescription("البحث في الموسيقى").performClick()
        compose.onNodeWithContentDescription("البحث في الموسيقى").performTextInput("اغنيه")
        compose.onNodeWithText("أغنية المطر").assertIsDisplayed()
        compose.onNodeWithText("Slow Train").assertDoesNotExist()
    }

    @Test
    fun `a search goes through everything, and going back ends it`() {
        music()
        compose.onNodeWithText("الألبومات").performClick()
        compose.onNodeWithContentDescription("البحث في الموسيقى").performClick()
        compose.onNodeWithContentDescription("البحث في الموسيقى").performTextInput("quiet")
        compose.onNodeWithText("The Quiet Hours").assertIsDisplayed()
        compose.onNodeWithText("Slow Train").assertIsDisplayed()
        capture("music-search")
        compose.onNodeWithContentDescription("البحث في الموسيقى").performTextClearance()
        compose.onNodeWithContentDescription("البحث في الموسيقى").performTextInput("طريق")
        compose.onNodeWithText("أغاني الطريق").assertIsDisplayed()
        Espresso.pressBack()
        compose.onNodeWithText("الألبومات").assertIsDisplayed()
    }

    @Test
    fun `asks before it looks for songs`() {
        music(phone = PhoneMusic.NotAllowed, actions = MusicActions(onAllow = { done += "allow" }))
        capture("music-allow")
        compose.onNodeWithText("السماح بالوصول").performClick()
        assertEquals(listOf<Any>("allow"), done)
    }

    @Test
    fun `artists and albums open`() {
        music(actions = MusicActions(onOpen = { done += it!!.save() }))
        compose.onNodeWithText("الفنانون").performClick()
        compose.onNodeWithText("فنان غير معروف").assertIsDisplayed()
        capture("music-artists")
        compose.onNodeWithText("The Quiet Hours").performClick()
        compose.onNodeWithText("الألبومات").performClick()
        compose.onNodeWithText("مواسم").performClick()
        assertEquals(listOf<Any>("ARTIST the quiet hours", "ALBUM 1"), done)
    }

    @Test
    fun `an artist's songs`() {
        music(MusicPlace(MusicPlace.Kind.ARTIST, "the quiet hours"))
        compose.onNodeWithText("Blue Morning").assertIsDisplayed()
        compose.onNodeWithText("Slow Train").performClick()
        assertEquals(listOf<Any>(Triple(2, "Slow Train", null)), done)
        capture("music-artist")
    }

    @Test
    fun `playlists open, the favorites first`() {
        music(actions = MusicActions(onOpen = { done += it!!.save() }))
        compose.onNodeWithText("القوائم").performClick()
        capture("music-lists")
        compose.onNodeWithText("قائمة تشغيل جديدة").assertIsDisplayed()
        compose.onNodeWithText("أغاني الطريق").performClick()
        assertEquals(listOf<Any>("LIST road"), done)
    }

    @Test
    fun `a playlist plays, loses a song, and takes another order`() {
        music(
            MusicPlace(MusicPlace.Kind.LIST, "road"),
            actions = MusicActions(onRemove = { id, key -> done += "$id $key" }, onReorder = { _, keys -> done.add(keys.map { key -> lists[1].tracks.indexOfFirst { it.key == key } }) }, tracks = tracks),
        )
        capture("list")
        compose.onNodeWithText("عزف عود هادئ").performClick()
        compose.onAllNodesWithContentDescription("المزيد")[2].performClick()
        compose.onNodeWithText("إزالة من القائمة").performClick()
        assertEquals(listOf<Any>(Triple(4, "عزف عود هادئ", null), "road aaaaaaaaaa3"), done)
        done.clear()
        compose.onNodeWithText("رحلة إلى الشمال").performTouchInput {
            // The handle is next to the button at the end, which is on the left here.
            down(Offset(72.dp.toPx(), centerY))
            repeat(10) { moveBy(Offset(0f, height * 2f / 10)); advanceEventTime(30) }
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf<Any>(listOf(1, 2, 0, 3)), done)
    }

    @Test
    fun `a screen reader can change the order too`() {
        music(MusicPlace(MusicPlace.Kind.LIST, "road"), actions = MusicActions(onReorder = { _, keys -> done += lists[1].tracks.indexOfFirst { it.key == keys[0] } }))
        val actions = compose.onNodeWithText("عزف عود هادئ").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle { actions.first { it.label == "نقل إلى أعلى" }.action() }
        assertEquals(listOf<Any>(1), done)
    }

    @Test
    fun `an empty playlist says how to fill it, and deleting asks first`() {
        music(MusicPlace(MusicPlace.Kind.LIST, "new"), actions = MusicActions(onDelete = { done += "delete $it" }, onOpen = { done += it!!.save() }))
        compose.onNodeWithText("هذه القائمة فارغة", substring = true).assertIsDisplayed()
        compose.onNodeWithText("إضافة أغانٍ").performClick()
        compose.onNodeWithContentDescription("المزيد").performClick()
        compose.onNodeWithText("حذف القائمة").performClick()
        compose.onNodeWithText("حذف").performClick()
        assertEquals(listOf<Any>("PICK new", "delete new"), done)
    }

    @Test
    fun `several songs go into a playlist at once`() {
        music(MusicPlace(MusicPlace.Kind.PICK, "road"), actions = MusicActions(onAddTo = { id, list -> done += "$id ${list.map { it.title }}" }))
        // These two are there already.
        compose.onNode(hasText("رحلة إلى الشمال") and isToggleable()).assertIsOn().assertIsNotEnabled()
        compose.onNodeWithText("أغنية المطر").performClick()
        compose.onNodeWithText("Ocean sounds for a quiet evening by the shore").performClick()
        capture("list-pick")
        compose.onNodeWithText("إضافة (2)").performClick()
        assertEquals(listOf<Any>("road [أغنية المطر, Ocean sounds for a quiet evening by the shore]"), done)
    }

    @Test
    fun `any song can go to a playlist`() {
        compose.setContent { HookTheme(false) { Surface(color = MaterialTheme.colorScheme.surface) { AddToList(lists, onPick = { done += it.id }, onNew = { done += it }) } } }
        capture("add-to-list")
        compose.onNodeWithText("المفضلة").performClick()
        compose.onNodeWithText("للمذاكرة").performClick()
        assertEquals(listOf<Any>(Playlists.FAVORITES, "new"), done)
    }

    private fun player(now: NowPlaying, dark: Boolean = false, favorite: Boolean = false, actions: PlayerActions = PlayerActions()) {
        compose.setContent { HookTheme(dark) { PlayerScreen(now, favorite, emptyFlow(), false, actions) { Box(it) } } }
        compose.waitForIdle()
    }

    @Test
    fun `the player for a song`() {
        player(
            now.copy(shuffle = true, repeat = Repeat.ALL), favorite = true,
            actions = PlayerActions(
                onShuffle = { done += it }, onRepeat = { done += it }, onFavorite = { done += it.title }, onAdd = { done += it.size },
            ),
        )
        capture("player-song")
        listOf("تشغيل عشوائي", "التكرار", "إزالة من المفضلة", "إضافة إلى قائمة تشغيل").forEach { compose.onNodeWithContentDescription(it).performClick() }
        assertEquals(listOf(false, Repeat.ONE, "على ضفاف النيل", 1), done)
        compose.onNodeWithContentDescription("تنزيل").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "+w860dp-h400dp-land")
    fun `the player on its side`() {
        player(now, dark = true)
        compose.onNodeWithContentDescription("إيقاف مؤقت").assertIsDisplayed()
        compose.onNodeWithContentDescription("قائمة الانتظار").assertIsDisplayed()
        capture("player-song-land")
    }

    @Test
    fun `the queue jumps, forgets and is kept as a playlist`() {
        val queue = (songs.map { it.track } + songs[0].track).mapIndexed(::Queued)
        val actions = PlayerActions(onJump = { done += "jump $it" }, onRemove = { done += "remove $it" }, onAdd = { done += "add ${it.size}" }, onMove = { from, to -> done += "move $from $to" })
        compose.setContent { HookTheme(false) { Surface(color = MaterialTheme.colorScheme.surface) { QueueList(queue, now.copy(index = 2), actions) } } }
        compose.waitForIdle()
        capture("queue")
        compose.onNodeWithText("مساء الخير").performClick()
        compose.onAllNodesWithContentDescription("إزالة من قائمة الانتظار").onLast().performClick()
        compose.onNodeWithContentDescription("إضافة إلى قائمة تشغيل").performClick()
        assertEquals(listOf<Any>("jump 3", "remove 6", "add 7"), done)
    }

    @Test
    fun `the small player skips`() {
        show(Page.MUSIC, now = now, player = PlayerActions(onNext = { done += "next" }, onOpen = { done += "open" })) { }
        compose.onNodeWithContentDescription("التالي").performClick()
        compose.onAllNodesWithText("على ضفاف النيل").onFirst().performClick()
        assertEquals(listOf<Any>("next", "open"), done)
    }

    @Test
    fun `recordings have a place of their own, and play alone`() {
        val moved = mutableListOf<Track>()
        music(actions = MusicActions(tracks = TrackActions(onPlay = { list, start, _ -> done += list.size to list[start].title }, onMove = { moved += it })))
        compose.onAllNodesWithText("Call with Mona").assertCountEquals(0)
        compose.onNodeWithText("التسجيلات").performClick()
        capture("music-recordings")
        compose.onAllNodesWithText("على ضفاف النيل").assertCountEquals(1) // Only what is playing, at the bottom.
        compose.onNodeWithText("المكالمات").performClick()
        compose.onNodeWithText("تسجيل واحد").assertIsDisplayed()
        compose.onAllNodesWithText("محاضرة الأحد").assertCountEquals(0)
        compose.onNodeWithText("Call with Mona").performClick()
        assertEquals(listOf<Any>(1 to "Call with Mona"), done)
        compose.onAllNodesWithContentDescription("المزيد").onFirst().performClick()
        compose.onNodeWithText("نقل إلى الأغاني").performClick()
        assertEquals(listOf(recordings[1].track), moved)
    }

    @Test
    fun `a search finds recordings after the songs`() {
        music()
        compose.onNodeWithContentDescription("البحث في الموسيقى").performClick()
        compose.onNodeWithContentDescription("البحث في الموسيقى").performTextInput("mona")
        compose.onNodeWithText("Call with Mona").assertIsDisplayed()
        compose.onNodeWithText("التسجيلات").assertIsDisplayed()
    }

    @Test
    fun `a phone without recordings says what would be there`() {
        music(phone = PhoneMusic.Ready(songs))
        compose.onNodeWithText("التسجيلات").performClick()
        compose.onNodeWithText("لا توجد تسجيلات", substring = true).assertIsDisplayed()
    }

    @Test
    fun `a recording has no lyrics`() {
        compose.setContent { HookTheme(false) { PlayerScreen(now.copy(track = recordings[0].track), false, emptyFlow(), false, PlayerActions()) { Box(it) } } }
        capture("player-recording")
        compose.onAllNodesWithContentDescription("كلمات الأغنية").assertCountEquals(0)
    }

    private val inFolders = PhoneMusic.Ready(
        songs.mapIndexed { index, song -> song.copy(folder = "/storage/emulated/0/" + if (index < 4) "Music/عربي" else "Download") },
        recordings.map { it.copy(bytes = it.seconds * 8_000L, addedAt = 1_798_000_000L - it.id * 3_000_000) },
        listOf(Song(21, "Notification", folder = "/storage/emulated/0/Ringtones")),
    )

    @Test
    fun `folders can be opened and hidden, and the hidden ones come last`() {
        val actions = MusicActions(onOpen = { done += it!!.key }, onHide = { folder, hidden -> done += folder to hidden })
        music(phone = inFolders, actions = actions)
        compose.onNodeWithText("المجلدات").performClick()
        capture("music-folders")
        compose.onNodeWithText("المجلدات المخفية").assertIsDisplayed()
        compose.onNodeWithText("عربي").performClick()
        assertEquals(listOf<Any>("/storage/emulated/0/Music/عربي"), done)
    }

    @Test
    fun `an open folder can be hidden`() {
        music(MusicPlace(MusicPlace.Kind.FOLDER, "/storage/emulated/0/Download"), phone = inFolders, actions = MusicActions(onHide = { folder, hidden -> done += folder to hidden }))
        compose.onNodeWithText("Slow Train").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("المزيد").onFirst().performClick()
        compose.onNodeWithText("إخفاء المجلد").performClick()
        assertEquals(listOf<Any>("/storage/emulated/0/Download" to true), done)
    }

    @Test
    fun `holding a song marks it, and then many can be deleted together`() {
        val gone = mutableListOf<String>()
        music(actions = MusicActions(tracks = TrackActions(onDelete = { list -> gone += list.map { it.title } }, onPlay = { _, _, _ -> done += "play" })))
        compose.onNodeWithText("مساء الخير").performTouchInput { longClick() }
        compose.onNodeWithText("Blue Morning").performClick()
        compose.onNodeWithText("المحدد: 2").assertIsDisplayed()
        capture("music-selection")
        compose.onNodeWithContentDescription("تحديد الكل").performClick()
        compose.onNodeWithText("المحدد: 6").assertIsDisplayed()
        compose.onNodeWithContentDescription("تحديد الكل").performClick()
        compose.onNodeWithText("Blue Morning").performClick()
        compose.onAllNodesWithContentDescription("المزيد").onLast().performClick()
        compose.onNodeWithText("حذف من الهاتف").performClick()
        assertEquals(listOf("Blue Morning"), gone)
        compose.onAllNodesWithText("المحدد", substring = true).assertCountEquals(0)
        assertEquals(emptyList<Any>(), done)
    }

    @Test
    fun `marked songs of a playlist can be taken out of it`() {
        music(MusicPlace(MusicPlace.Kind.LIST, "road"), actions = MusicActions(onRemove = { list, key -> done += list to key }))
        compose.onNodeWithText("Blue Morning").performTouchInput { longClick() }
        compose.onNodeWithText("رحلة إلى الشمال").performClick()
        compose.onAllNodesWithContentDescription("المزيد").onLast().performClick()
        compose.onNodeWithText("إزالة من القائمة").performClick()
        assertEquals(listOf<Any>("road" to songs[4].track.key, "road" to songs[1].track.key), done)
    }

    @Test
    fun `old messages are found by their age, and deleted at once`() {
        val gone = mutableListOf<String>()
        val now = 1_798_000_000_000
        compose.setContent {
            HookTheme { Surface(color = MaterialTheme.colorScheme.background) { CleanUp(inFolders.recordings.filter { it.recording == Recording.WHATSAPP } + Song(15, "28 ديسمبر", seconds = 9, bytes = 72_000, addedAt = now / 1000), PaddingValues(20.dp), { gone += it.map { song -> song.title } }, {}, now) } }
        }
        compose.onNodeWithText("أقدم من سنة").performClick()
        capture("music-clean")
        compose.onNodeWithText("28 ديسمبر").assertDoesNotExist()
        compose.onNodeWithText("23 ديسمبر، 11:02 ص").performClick()
        compose.onNodeWithText("حذف تسجيل واحد", substring = true).performClick()
        assertEquals(listOf("24 ديسمبر، 8:15 م"), gone)
    }

    @Test
    fun `recordings can be named, and the name taken away`() {
        val named = mutableListOf<Any>()
        music(
            phone = PhoneMusic.Ready(songs, listOf(recordings[0].copy(title = "موعد الطبيب", artist = "24 ديسمبر، 8:15 م", isNamed = true))),
            actions = MusicActions(tracks = TrackActions(onName = { track, name -> named += track.address to name })),
        )
        compose.onNodeWithText("التسجيلات").performClick()
        compose.onAllNodesWithContentDescription("المزيد").onFirst().performClick()
        capture("recording-menu")
        compose.onNodeWithText("إزالة الاسم").performClick()
        assertEquals(listOf<Any>(recordings[0].address to ""), named)
    }

    @Test
    fun `the tags of a song are changed in one place`() {
        var saved: Tags? = null
        compose.setContent {
            HookTheme { Surface { TagsForm(TagsEdit(songs[1].track, Tags("أغنية المطر", "فرقة النهر", "مواسم", "تراث", "2019")), {}, { saved = it }) } }
        }
        capture("tags")
        compose.onNodeWithText("حفظ").assertIsNotEnabled()
        compose.onNodeWithText("2019").performTextReplacement("2020")
        compose.onNodeWithText("حفظ").performClick()
        assertEquals(Tags("أغنية المطر", "فرقة النهر", "مواسم", "تراث", "2020"), saved)
    }

    @Test
    fun `a queue from before goes on where it was`() {
        val kept = KeptQueue(System.currentTimeMillis() - 7_200_000, Stopped(songs.map { it.track }, 3, 40_000))
        compose.setContent {
            HookTheme { Surface(color = MaterialTheme.colorScheme.surface) { QueueSheet(listOf(Queued(0, songs[0].track)), listOf(kept), now, PlayerActions(onQueue = { done += it.stopped.index }), true, { done += "close" }) } }
        }
        compose.onNodeWithContentDescription("القوائم السابقة").performClick()
        capture("queues")
        compose.onNodeWithText("4 من 6", substring = true).assertIsDisplayed()
        compose.onNodeWithText("مساء الخير").performClick()
        assertEquals(listOf<Any>("close", 3), done)
    }
}
