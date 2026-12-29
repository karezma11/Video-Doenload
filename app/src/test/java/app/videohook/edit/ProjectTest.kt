package app.videohook.edit

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val video = Clip.video("content://a", 10_000)
    private val photo = Clip.photo("content://b", 2_000)

    private fun project(vararg clips: Clip) = Project("p", clips = clips.toList())

    @Test
    fun `clips follow each other`() {
        val project = project(video.copy(takeMs = 4_000, speed = 2f), photo, video.copy(takeMs = 3_000))
        assertEquals(listOf(0L, 2_000L, 4_000L, 7_000L), project.starts)
        assertEquals(listOf(0, 0, 1, 2, 2), listOf(0L, 1_999L, 2_000L, 4_000L, 9_000L).map(project::clipAt))
        assertEquals(0, project().clipAt(0))
        assertEquals(0, project().lengthMs)
    }

    @Test
    fun `a clip is shown as long as it should be, or as its file lasts`() {
        Pace.entries.forEach { pace ->
            listOf(0.5f, 1f, 2f).forEach { speed ->
                val clip = video.copy(pace = pace, speed = speed).lasting(1_500)
                assertEquals("$pace $speed", 1_500f, clip.shownMs.toFloat(), 2f)
                assertTrue(clip.fromMs + clip.takeMs <= clip.lengthMs)
            }
        }
        assertEquals(10_000L, video.lasting(60_000).takeMs)
        assertEquals("from the end of a file it goes back", 7_000L, video.copy(fromMs = 9_000).lasting(3_000).fromMs)
        assertEquals(500L, photo.lasting(500).shownMs)
    }

    @Test
    fun `splitting keeps every moment`() {
        val project = project(photo, video.copy(fromMs = 1_000, takeMs = 6_000, speed = 2f, cut = Cut.ZOOM)).copy(words = listOf(Words("a", clip = 1), Words("b", clip = 0)))
        val split = project.split(3_000)
        assertEquals(3, split.clips.size)
        assertEquals(project.lengthMs, split.lengthMs)
        assertEquals(1_000L to 2_000L, split.clips[1].fromMs to split.clips[1].takeMs)
        assertEquals(3_000L to 4_000L, split.clips[2].fromMs to split.clips[2].takeMs)
        assertEquals("only the first part comes in with a change", listOf(Cut.ZOOM, Cut.NONE), split.clips.drop(1).map { it.cut })
        assertEquals("too near to the beginning", project, project.split(2_100))
        assertEquals(2, project(video.copy(pace = Pace.WAVE)).split(1_500).clips.size)
    }

    @Test
    fun `words go with their clip`() {
        val project = project(photo, video, photo).copy(words = listOf(Words("a", clip = 0), Words("c", clip = 2), Words("all")))
        assertEquals(listOf(2, 1, null), project.move(0, 2).words.map { it.clip })
        assertEquals(listOf(1, null), project.remove(0).words.map { it.clip })
        assertEquals(listOf(0, 4, null), project.insert(0, listOf(photo, photo)).words.map { it.clip })
        assertEquals(project, project.move(0, 7))
    }

    @Test
    fun `words come and go when they should`() {
        val project = project(photo, photo)
        assertEquals(0L until 4_000L, project.time(Words("a")))
        assertEquals(0L until 1_000L, project.time(Words("a", toMs = 1_000)))
        assertEquals(3_000L until 4_000L, project.time(Words("a", fromMs = -1_000)))
        assertEquals(2_000L until 4_000L, project.time(Words("a", clip = 1)))
        assertTrue(project.time(Words("a", clip = 5)).isEmpty())
        assertEquals("a video that is shorter than the words", 0L until 4_000L, project.time(Words("a", fromMs = -9_000)))
    }

    @Test
    fun `clips change on the beat`() {
        val song = Song("content://s", "s", 60_000, fromMs = 1_000, beats = List(100) { 1_000L + it * 600L })
        val project = project(photo.lasting(1_000), video.lasting(1_000), photo.lasting(500), photo.lasting(1_300)).copy(song = song).toBeat()
        assertEquals(listOf(0L, 1_200L, 1_800L, 2_400L, 3_600L), project.starts)
        val quiet = project(photo, photo)
        assertEquals("without beats nothing changes", quiet, quiet.toBeat())
    }

    @Test
    fun `a single video gives a template all the moments it needs`() {
        val long = Clip.video("content://long", 60_000)
        val project = Template.named("BEATS")!!.on(Project("p", clips = listOf(long)), { "" })
        assertEquals(Template.named("BEATS")!!.best.first, project.clips.size)
        assertEquals(List(8) { it * 7_500L }, project.clips.map { it.fromMs })
        assertEquals("the next template starts from the video again", Template.named("TRIP")!!.on(Project("p", clips = listOf(long)), { "" }).clips, Template.named("TRIP")!!.on(project, { "" }).clips)
        val edited = project.remove(3)
        assertEquals("what was changed by hand stays", 7, Template.named("QUOTE")!!.on(edited, { "" }).clips.size)

        val mixed = Project("p", clips = listOf(photo, Clip.video("content://short", 2_000), long)).spread(6)
        assertEquals(listOf("content://b", "content://short") + List(4) { "content://long" }, mixed.clips.map { it.address })
        assertEquals("photos stay what they are", 1, Project("p", clips = listOf(photo)).spread(6).clips.size)
    }

    @Test
    fun `every template takes one clip as well as many`() {
        Template.entries.forEach { template ->
            listOf(1, 2, 7, 30).forEach { count ->
                val clips = List(count) { if (it % 2 == 0) photo else video.copy(lengthMs = 1_200, takeMs = 1_200) }
                val project = template.on(Project("p", clips = clips), { "$it %d" })
                assertTrue(project.clips.size >= count)
                assertEquals("nothing comes before the first clip", Cut.NONE, project.clips[0].cut)
                assertTrue(project.clips.all { it.shownMs >= 200 && it.fromMs + it.takeMs <= it.lengthMs })
                assertTrue("$template: ${project.words}", project.words.none { it.text.contains("%d") && it.clip != null })
                assertEquals("what is written can be read again", project, Project.fromJson(JSONObject(project.toJson().toString())))
            }
        }
    }

    @Test
    fun `what another version wrote is read as far as it is known`() {
        val json = JSONObject("""{"id":"x","shape":"ROUND","look":"MONO","clips":[{"address":"content://a","length":5000,"take":5000,"cut":"EXPLODE"},{"photo":true}],"words":[{"text":"a"}]}""")
        val project = Project.fromJson(json)
        assertNotNull(project)
        assertEquals(Shape.TALL to Look.MONO, project!!.shape to project.look)
        assertEquals(listOf(Clip.video("content://a", 5_000)), project.clips)
        assertEquals(listOf(Words("a")), project.words)
    }

    @Test
    fun `templates someone likes best are remembered, along with their own`() {
        fun projects(work: (Projects) -> Unit) = runBlocking { coroutineScope { work(Projects(folder.root, this)) } }
        projects { projects ->
            assertEquals(emptyList<String>(), projects.favorites.value)
            projects.keep("Mine", project(photo))
            listOf("RAMADAN", "VELOCITY", "QUOTE", "VELOCITY").forEach { projects.toggleFavorite(Template.named(it)!!) }
        }
        projects { projects ->
            assertEquals(listOf("QUOTE", "RAMADAN"), projects.favorites.value)
            assertEquals(listOf("Mine"), projects.styles.value.map { it.name })
        }
    }

    @Test
    fun `a clip stays within a file that turned out to be shorter`() {
        val whole = Clip.video("a", 5_016)
        assertEquals(whole.copy(lengthMs = 5_000, takeMs = 5_000), whole.within(5_000))
        assertEquals(whole, whole.within(5_016))
        val part = whole.copy(fromMs = 1_000, takeMs = 2_000)
        assertEquals(part.copy(lengthMs = 5_000), part.within(5_000))
        val end = whole.copy(fromMs = 4_900, takeMs = 116).within(5_000)
        assertEquals(5_000, end.fromMs + end.takeMs)
    }
}
