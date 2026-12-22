package app.videohook

import app.videohook.data.DownloadItem
import app.videohook.data.DownloadStore
import app.videohook.data.SavedFile
import app.videohook.data.Status
import app.videohook.engine.Failure
import app.videohook.engine.Format
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DownloadStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Runs [block] on a store and returns once everything it changed is on disk. */
    private fun withStore(file: File, block: (DownloadStore) -> Unit) = runBlocking {
        val job = Job()
        block(DownloadStore(file, CoroutineScope(job)))
        job.complete()
        job.join()
    }

    private fun item(id: String, status: Status = Status.QUEUED) =
        DownloadItem(id = id, url = "https://youtu.be/$id", format = Format.VIDEO_720, status = status)

    @Test
    fun `runs downloads in the order they were added`() = withStore(folder.newFile().also { it.delete() }) { store ->
        store.add(item("first"))
        store.add(item("second"))
        assertEquals("first", store.nextQueued()?.id)
        store.change("first") { it.copy(status = Status.DONE) }
        assertEquals("second", store.nextQueued()?.id)
        assertEquals(listOf("second", "first"), store.items.value.map { it.id })
    }

    @Test
    fun `keeps finished downloads and marks unfinished ones after a restart`() {
        val file = File(folder.root, "downloads.json")
        val saved = SavedFile("content://media/external/downloads/7", "video/mp4")
        withStore(file) { store ->
            store.add(item("done", Status.DONE).copy(title = "عنوان", files = listOf(saved)))
            store.add(item("running", Status.RUNNING))
            store.add(item("failed", Status.FAILED).copy(failure = Failure.LOGIN, failureDetail = "login"))
            store.add(item("removed"))
            store.remove("removed")
        }
        withStore(file) { store ->
            assertEquals(listOf("failed", "running", "done"), store.items.value.map { it.id })
            assertEquals("عنوان", store["done"]?.title)
            assertEquals(listOf(saved), store["done"]?.files)
            assertEquals(Failure.LOGIN, store["failed"]?.failure)
            assertEquals(Status.FAILED, store["running"]?.status)
            assertEquals(Failure.INTERRUPTED, store["running"]?.failure)
            assertEquals(null, store.nextQueued())
        }
    }

    @Test
    fun `a damaged file starts an empty list`() {
        val file = File(folder.root, "downloads.json").apply { writeText("[{") }
        withStore(file) { assertEquals(emptyList<DownloadItem>(), it.items.value) }
    }
}
