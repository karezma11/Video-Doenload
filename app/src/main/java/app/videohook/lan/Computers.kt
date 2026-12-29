package app.videohook.lan

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import app.videohook.data.JsonFile
import app.videohook.data.mapObjects
import app.videohook.data.text
import app.videohook.data.toJsonArray
import java.io.File
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** What opens a computer. Without a [user] it is asked as a guest. */
data class Login(val user: String = "", val password: String = "") {
    override fun toString() = "Login"
}

/** A computer in the same network that shares files. [host] is its address there. */
data class Computer(val host: String, val name: String = host)

/** The computers that were opened before, with what opens them. Passwords are written down only in a form that nothing but this phone can read. */
class Computers(file: File, scope: CoroutineScope, private val safe: Safe = PhoneSafe) {
    /** Turns a text into one that says nothing, and back. */
    interface Safe {
        fun close(text: String): String?
        fun open(text: String): String?
    }

    private val storage = JsonFile(file, scope)

    // The player reads them from its own thread.
    private val logins = ConcurrentHashMap<String, Login>()
    private val written = HashMap<String, Login>()
    private val _known = MutableStateFlow<List<Computer>>(emptyList())
    val known: StateFlow<List<Computer>> = _known.asStateFlow()

    init {
        storage.read { text ->
            JSONArray(text).mapObjects { json ->
                json.text("host")?.let { host ->
                    logins[host] = Login(json.optString("user"), json.text("secret")?.let(safe::open).orEmpty()).also { written[host] = it }
                    Computer(host, json.text("name") ?: host)
                }
            }
        }?.let { _known.value = it }
    }

    fun login(host: String): Login = logins[host] ?: Login()

    /** Only for now. See [keep]. */
    fun use(host: String, login: Login) {
        logins[host] = login
    }

    fun keep(computer: Computer, login: Login) {
        if (_known.value.firstOrNull() == computer && written[computer.host] == login) return
        logins[computer.host] = login
        _known.value = listOf(computer) + _known.value.filter { it.host != computer.host }
        save()
    }

    fun forget(host: String) {
        logins -= host
        _known.value = _known.value.filter { it.host != host }
        save()
    }

    private fun save() {
        val all = _known.value.map { it to login(it.host) }
        written.clear()
        all.forEach { (computer, login) -> written[computer.host] = login }
        storage.write {
            all.toJsonArray { (computer, login) ->
                JSONObject().put("host", computer.host).put("name", computer.name).put("user", login.user)
                    .putOpt("secret", login.password.takeIf { it.isNotEmpty() }?.let(safe::close))
            }.toString()
        }
    }
}

/** Uses a key that never leaves the part of the phone that is made for keys. */
private object PhoneSafe : Computers.Safe {
    private const val NAME = "computers"
    private const val STORE = "AndroidKeyStore"
    private const val WAY = "AES/GCM/NoPadding"
    private const val START_BYTES = 12

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(NAME, null) as? SecretKey)?.let { return it }
        val use = KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(use) }.generateKey()
    }

    override fun close(text: String): String? = attempt {
        val cipher = Cipher.getInstance(WAY).apply { init(Cipher.ENCRYPT_MODE, key()) }
        Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    override fun open(text: String): String? = attempt {
        val bytes = Base64.decode(text, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(WAY).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, START_BYTES)) }
        String(cipher.doFinal(bytes, START_BYTES, bytes.size - START_BYTES))
    }

    /** Then the password has to be typed again, which is better than writing it down as it is. */
    private fun attempt(action: () -> String): String? = try {
        action()
    } catch (e: GeneralSecurityException) {
        Log.w("Computers", "No key", e)
        null
    } catch (e: IllegalArgumentException) {
        Log.w("Computers", "Not readable", e)
        null
    }
}
