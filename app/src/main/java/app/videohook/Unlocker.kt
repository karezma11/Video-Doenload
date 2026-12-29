package app.videohook

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi

/** Asks for the fingerprint or the face, or else for whatever else opens the phone. */
class Unlocker(private val activity: ComponentActivity) {
    private var waiting: (() -> Unit)? = null

    private val confirm = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val next = waiting
        waiting = null
        if (it.resultCode == Activity.RESULT_OK) next?.invoke()
    }

    private val keyguard get() = activity.getSystemService(KeyguardManager::class.java)

    /** Whether the phone has a lock at all. */
    val isPossible: Boolean get() = keyguard.isDeviceSecure

    fun ask(title: String, then: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            prompt(title, then)
        } else {
            waiting = then
            @Suppress("DEPRECATION")
            confirm.launch(keyguard.createConfirmDeviceCredentialIntent(title, null) ?: return)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun prompt(title: String, then: () -> Unit) {
        val prompt = BiometricPrompt.Builder(activity).setTitle(title)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            prompt.setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
        } else {
            @Suppress("DEPRECATION")
            prompt.setDeviceCredentialAllowed(true)
        }
        prompt.build().authenticate(
            CancellationSignal(), activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = then()
            },
        )
    }
}
