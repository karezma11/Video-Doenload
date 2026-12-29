package app.videohook.data

import android.Manifest
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.net.toUri

/** Files on the phone that other apps made. Android only lets this app change them after asking the person. */
object PhoneFiles {
    /** Android 10 and older allow it once for all files. */
    const val PERMISSION = Manifest.permission.WRITE_EXTERNAL_STORAGE

    /** How many files Android takes in one question. */
    const val MOST = 1_000

    val asksEachTime = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun mayChange(context: Context) = ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Android's own question. It deletes the files by itself when the answer is yes. */
    fun askToDelete(context: Context, addresses: List<String>): IntentSender? =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) null else MediaStore.createDeleteRequest(context.contentResolver, addresses.map { it.toUri() }).intentSender

    /** Android's question whether the app may write into files, or take them somewhere else. */
    fun askToChange(context: Context, addresses: List<String>): IntentSender? =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) null else MediaStore.createWriteRequest(context.contentResolver, addresses.take(MOST).map { it.toUri() }).intentSender

    /** For the older versions, which don't do it themselves. Tells which are gone. */
    fun delete(context: Context, addresses: List<String>): List<String> = addresses.filter { address ->
        try {
            context.contentResolver.delete(address.toUri(), null, null) > 0
        } catch (e: RuntimeException) {
            Log.w("PhoneFiles", "Can't delete $address", e)
            false
        }
    }
}
