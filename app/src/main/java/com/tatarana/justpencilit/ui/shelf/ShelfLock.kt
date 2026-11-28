package com.tatarana.justpencilit.ui.shelf

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tatarana.justpencilit.appContainer
import com.tatarana.justpencilit.ui.components.MangaPanel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Trava opcional da estante: com ela ligada, abrir os cadernos pede a
 * digital/rosto ou a senha do celular — a mesma ideia dos cadernos protegidos
 * do iPad (que, esses, nem vêm pro celular). Destranca uma vez e vale até o
 * app sair da tela; aí tranca de novo.
 *
 * Só a estante: gravar e ouvir fitas continua sem trava, porque é o que a
 * Caderneta precisa fazer rápido.
 */
class ShelfLock(context: Context) {
    private val prefs = context.getSharedPreferences("shelf_lock", Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    fun setEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        _enabled.value = value
        // Quem acabou de ligar está com a estante aberta: não tranca na cara.
        if (value) _unlocked.value = true
    }

    fun markUnlocked() {
        _unlocked.value = true
    }

    /** Chamado quando o app sai da tela. */
    fun lock() {
        _unlocked.value = false
    }

    private companion object {
        const val KEY_ENABLED = "enabled"
    }
}

/**
 * Digital/rosto OU a senha/padrão do celular, como o Face ID com "Usar senha"
 * do iPad. No Android 10, a combinação com biometria forte não existe: usa a fraca.
 */
private val AUTHENTICATORS: Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_STRONG or DEVICE_CREDENTIAL
    else BIOMETRIC_WEAK or DEVICE_CREDENTIAL

/** O celular tem digital, rosto ou senha configurados? Sem isso, não dá pra trancar. */
fun canLockShelf(context: Context): Boolean =
    BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

private fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

private fun authenticate(activity: FragmentActivity, onSuccess: () -> Unit) {
    val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        },
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Abrir a estante")
        .setSubtitle("Os cadernos do iPad estão trancados neste celular")
        .setAllowedAuthenticators(AUTHENTICATORS)
        .build()
    prompt.authenticate(info)
}

/**
 * Envolve as telas da estante: com a trava ligada e o app recém-aberto, mostra
 * um painel trancado e pede a autenticação antes de mostrar [content].
 */
@Composable
fun ShelfGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val lock = context.appContainer.shelfLock
    val enabled by lock.enabled.collectAsStateWithLifecycle()
    val unlocked by lock.unlocked.collectAsStateWithLifecycle()

    if (!enabled || unlocked) {
        content()
        return
    }

    val activity = context.findFragmentActivity()
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Pede uma vez sozinho; se a pessoa cancelar, fica o botão.
        if (!asked && activity != null) {
            asked = true
            authenticate(activity, lock::markUnlocked)
        }
    }

    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        MangaPanel {
            Column(
                Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Estante trancada", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Use a digital, o rosto ou a senha do celular pra abrir os cadernos.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = { activity?.let { authenticate(it, lock::markUnlocked) } }, enabled = activity != null) {
                    Text("Destrancar")
                }
            }
        }
    }
}
