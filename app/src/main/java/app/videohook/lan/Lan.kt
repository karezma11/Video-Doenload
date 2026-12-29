package app.videohook.lan

import android.net.Uri
import android.util.Log
import app.videohook.engine.Links
import app.videohook.player.Track
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketException
import java.util.Properties
import jcifs.CIFSContext
import jcifs.SmbConstants
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbAuthException
import jcifs.smb.SmbException
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** The files that computers in the same network share. Windows, Macs, Linux and most routers with a disk speak the same language for that. */
class Lan(private val computers: Computers) {
    /** Something in a folder there. */
    data class Entry(val name: String, val isFolder: Boolean, val bytes: Long = 0)

    /** The computer wants to know who is asking. */
    class Refused : IOException()

    private val base: CIFSContext by lazy { BaseContext(rules()) }

    /** Guests can't sign what they say, so nothing may insist on that. */
    private val guests: CIFSContext by lazy { BaseContext(rules("jcifs.smb.client.ipcSigningEnforced" to "false")).withGuestCrendentials() }

    private fun rules(vararg more: Pair<String, String>) = PropertyConfiguration(
        Properties().apply {
            putAll(
                mapOf(
                    // The first version of the language has holes, and nobody needs it anymore.
                    "jcifs.smb.client.minVersion" to "SMB202", "jcifs.smb.client.maxVersion" to "SMB311",
                    "jcifs.smb.client.connTimeout" to "4000", "jcifs.smb.client.responseTimeout" to "10000", "jcifs.smb.client.soTimeout" to "20000",
                    "jcifs.smb.client.dfs.disabled" to "true", "jcifs.netbios.retryTimeout" to "500", "jcifs.netbios.retryCount" to "1",
                ) + more,
            )
        },
    )

    private fun context(host: String): CIFSContext {
        val login = computers.login(host)
        if (login.user.isEmpty()) return guests
        val domain = login.user.substringBefore('\\', "").ifEmpty { null }
        return base.withCredentials(NtlmPasswordAuthenticator(domain, login.user.substringAfter('\\'), login.password))
    }

    /** Built name by name, since names can hold signs that mean something else in an address. */
    private fun place(address: Uri, folder: Boolean): SmbFile {
        val host = address.host ?: throw IOException("No host")
        val path = address.pathSegments
        return path.foldIndexed(SmbFile("smb://$host/", context(host))) { index, place, name -> SmbFile(place, if (folder || index < path.lastIndex) "$name/" else name) }
    }

    fun file(address: Uri): SmbFile = place(address, folder = false)

    /** What is in the folder at [address], the folders first. */
    @Throws(IOException::class)
    fun list(address: Uri): List<Entry> = readable {
        val top = address.pathSegments.isEmpty()
        place(address, folder = true).listFiles().orEmpty()
            // Those with this sign are for the people who look after the computer.
            .filter { file -> if (top) file.type == SmbConstants.TYPE_SHARE && !file.name.trimEnd('/').endsWith('$') else !file.name.startsWith('.') }
            .map { file -> (top || file.isDirectory).let { Entry(file.name.trimEnd('/'), it, if (it) 0 else file.length()) } }
            .filter { it.isFolder || Links.isMedia(it.name) }
            .sortedWith(compareBy<Entry> { !it.isFolder }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    /** The subtitles that lie next to a video and have its name. */
    @Throws(IOException::class)
    fun beside(address: Uri): Pair<String, ByteArray>? = readable {
        val path = address.pathSegments
        val name = path.last().substringBeforeLast('.')
        val folder = place(folderOf(address), folder = true)
        val files = folder.listFiles { _, other -> other.startsWith(name, ignoreCase = true) && other.substringAfterLast('.').lowercase() in WORDS }.orEmpty()
        files.minByOrNull { it.name.length }?.takeIf { it.length() in 1..MOST_WORDS }?.let { file -> file.name to file.inputStream.use { it.readBytes() } }
    }

    private fun <T> readable(action: () -> T): T = try {
        action()
    } catch (e: SmbAuthException) {
        Log.w(TAG, "Refused", e)
        throw Refused()
    } catch (e: SmbException) {
        // A guest who may not look into a folder can still be somebody who may.
        if (e.ntStatus in NOT_ALLOWED) throw Refused()
        // It did answer, but in a way that nobody understands. Some do that to guests.
        if (generateSequence<Throwable>(e) { it.cause }.any { it is IndexOutOfBoundsException }) throw Refused()
        throw e
    } catch (e: RuntimeException) {
        // Some problems with the connection don't come as what they are.
        throw IOException(e)
    }

    /** Asks every address around whether it shares files, which takes two or three seconds. */
    suspend fun find(): List<Computer> = withContext(Dispatchers.IO) {
        val own = own()
        coroutineScope { own.flatMap { (address, prefix) -> neighbours(address, prefix) }.distinct().map { async { it.takeIf(::answers) } }.awaitAll() }
            .filterNotNull().map { host -> async { Computer(host, name(host)) } }.awaitAll()
    }

    private fun own(): List<Pair<Inet4Address, Int>> = try {
        NetworkInterface.getNetworkInterfaces().asSequence().filter { it.isUp && !it.isLoopback && !it.isPointToPoint }.flatMap { it.interfaceAddresses }
            .mapNotNull { found -> (found.address as? Inet4Address)?.takeIf { it.isSiteLocalAddress }?.let { it to found.networkPrefixLength.toInt() } }.toList()
    } catch (e: SocketException) {
        Log.w(TAG, "No network", e)
        emptyList()
    }

    private fun answers(host: String): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(host, PORT), 600) }
        true
    } catch (_: IOException) {
        false
    }

    private fun name(host: String): String = try {
        base.nameServiceClient.getNbtAllByAddress(host).firstOrNull { it.nameType == SHARES && !it.isGroupAddress(base) }?.name?.name
    } catch (_: IOException) {
        null
    } catch (e: RuntimeException) {
        Log.w(TAG, "No name", e)
        null
    } ?: InetAddress.getByName(host).hostName.substringBefore('.').takeIf { it.isNotEmpty() && !it.all(Char::isDigit) } ?: host

    companion object {
        private const val TAG = "Lan"
        const val SCHEME = "smb"
        private const val PORT = 445

        /** The kind of name that a computer has as one that shares files. */
        private const val SHARES = 0x20
        private const val MOST_WORDS = 2_000_000L
        private val SOUNDS = setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav")
        private val WORDS = setOf("srt", "vtt", "ass", "ssa")

        /** Access denied, and an account that is closed, or closed at this hour. */
        private val NOT_ALLOWED = setOf(0xC0000022.toInt(), 0xC0000072.toInt(), 0xC000006E.toInt())

        fun isSound(name: String): Boolean = name.substringAfterLast('.').lowercase() in SOUNDS

        fun address(host: String, path: List<String> = emptyList()): Uri = path.fold(Uri.Builder().scheme(SCHEME).authority(host)) { address, name -> address.appendPath(name) }.build()

        /** The same, without the last name. */
        fun folderOf(address: Uri): Uri = address(address.host.orEmpty(), address.pathSegments.dropLast(1))

        fun track(address: Uri, computer: String) = Track(address.toString(), address.toString(), stream = false, title = address.lastPathSegment.orEmpty().substringBeforeLast('.'), author = computer)

        /** All other addresses in the same network, but no more than 254, since some networks have millions. */
        fun neighbours(own: Inet4Address, prefix: Int): List<String> {
            val number = own.address.fold(0L) { sum, byte -> sum * 256 + (byte.toInt() and 0xFF) }
            val size = 1L shl (32 - prefix.coerceIn(24, 32))
            val first = number / size * size
            return (first + 1 until first + size - 1).filter { it != number }.map { address -> listOf(24, 16, 8, 0).joinToString(".") { (address shr it and 0xFF).toString() } }
        }

        /** What a person may type for a computer: its address or its name, with or without what stands before and after it. Null for anything else. */
        fun host(text: String): String? = text.trim().replace('\\', '/').removePrefix("smb:").trim('/').substringBefore('/')
            .takeIf { it.isNotEmpty() && it.all { sign -> sign.isLetterOrDigit() || sign in ".-_" } }
    }
}
