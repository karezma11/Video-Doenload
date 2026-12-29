package app.videohook.lan

import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What is on the page of the network. */
data class LanView(
    /** Whether the network is being searched for computers. */
    val looking: Boolean = false,
    val found: List<Computer> = emptyList(),
    /** The folder that is open, as an address. Null for the list of computers. */
    val address: String? = null,
    /** Null until it was read. */
    val entries: List<Lan.Entry>? = null,
    val problem: Problem? = null,
) {
    enum class Problem { LOGIN, UNREACHABLE }
}

/** Looks around in the network, one folder at a time. */
class LanBrowser(private val lan: Lan, private val computers: Computers, private val scope: CoroutineScope) {
    private val _view = MutableStateFlow(LanView())
    val view: StateFlow<LanView> = _view.asStateFlow()
    val known get() = computers.known
    private var reading: Job? = null
    private var search: Job? = null

    fun look() {
        if (search?.isActive == true) return
        search = scope.launch {
            _view.update { it.copy(looking = true) }
            val found = lan.find()
            _view.update { it.copy(looking = false, found = found) }
        }
    }

    /** Null goes back to the list of computers. */
    fun open(address: String?) {
        val now = _view.value
        if (address == now.address && now.problem == null && (address == null || now.entries != null || reading?.isActive == true)) return
        reading?.cancel()
        _view.update { it.copy(address = address, entries = null, problem = null) }
        if (address != null) read(address.toUri())
    }

    private fun read(address: Uri) {
        reading = scope.launch {
            val (entries, problem) = try {
                withContext(Dispatchers.IO) { lan.list(address) } to null
            } catch (_: Lan.Refused) {
                null to LanView.Problem.LOGIN
            } catch (e: IOException) {
                Log.w("LanBrowser", "Not reachable", e)
                null to LanView.Problem.UNREACHABLE
            }
            _view.update { if (it.address == address.toString()) it.copy(entries = entries, problem = problem) else it }
            // Only what could be opened is worth remembering.
            if (entries != null) address.host?.let { computers.keep(computer(it), computers.login(it)) }
        }
    }

    /** Tries again, now as somebody. Nothing is kept until it worked. */
    fun login(login: Login) {
        val address = _view.value.address ?: return
        val host = address.toUri().host ?: return
        computers.use(host, login)
        open(address)
    }

    fun forget(host: String) = computers.forget(host)

    fun computer(host: String): Computer = (known.value + _view.value.found).firstOrNull { it.host == host } ?: Computer(host)
}
