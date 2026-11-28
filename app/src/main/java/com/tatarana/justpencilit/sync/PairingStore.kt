package com.tatarana.justpencilit.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.tatarana.justpencilit.sync.relay.PairingCode
import com.tatarana.justpencilit.sync.relay.RelayCrypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** O que dá para mostrar na tela sobre o pareamento — sem a chave. */
data class PairingInfo(val peerName: String?, val relayHost: String, val pairedAt: Long)

/** Tudo que a sincronização precisa. Só existe em memória, pelo tempo de uma rodada. */
class RelayCredentials(val relayUrl: String, val mailboxId: String, val masterKey: ByteArray)

/**
 * Pareamento com o iPad. A chave-mestra fica cifrada por uma chave do
 * Android Keystore, que não sai do chip de segurança do aparelho: copiar os
 * arquivos do app não basta para ler a caixa no relay.
 */
class PairingStore(context: Context) {
    private val prefs = context.getSharedPreferences("pairing", Context.MODE_PRIVATE)

    private val _info = MutableStateFlow(loadInfo())
    val info: StateFlow<PairingInfo?> = _info.asStateFlow()

    val isPaired: Boolean get() = _info.value != null
    val peerName: String? get() = _info.value?.peerName

    /** Identifica este celular para o iPad; gerado uma vez. */
    val deviceId: String
        get() = prefs.getString(KEY_DEVICE_ID, null) ?: UUID.randomUUID().toString().uppercase().also {
            prefs.edit().putString(KEY_DEVICE_ID, it).apply()
        }

    var lastSnapshotAt: Long?
        get() = prefs.getLong(KEY_LAST_SNAPSHOT, -1L).takeIf { it >= 0 }
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(KEY_LAST_SNAPSHOT) else putLong(KEY_LAST_SNAPSHOT, value)
            }.apply()
        }

    /** Este celular já se apresentou ao iPad desta caixa (`device/info`)? */
    var announced: Boolean
        get() = prefs.getBoolean(KEY_ANNOUNCED, false)
        set(value) = prefs.edit().putBoolean(KEY_ANNOUNCED, value).apply()

    /** ETag do último snapshot aplicado — para o relay responder 304 se não mudou. */
    var lastSnapshotVersion: String?
        get() = prefs.getString(KEY_LAST_SNAPSHOT_VERSION, null)
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(KEY_LAST_SNAPSHOT_VERSION) else putString(KEY_LAST_SNAPSHOT_VERSION, value)
            }.apply()
        }

    fun save(code: PairingCode) {
        val cipher = Cipher.getInstance(WRAP_TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, wrappingKey()) }
        val wrapped = cipher.iv + cipher.doFinal(code.masterKey)
        prefs.edit()
            .putString(KEY_RELAY_URL, code.relayUrl)
            .putString(KEY_MAILBOX, code.mailboxId)
            .putString(KEY_WRAPPED_MASTER, RelayCrypto.base64Url(wrapped))
            .putString(KEY_PEER_NAME, code.peerName)
            .putLong(KEY_PAIRED_AT, System.currentTimeMillis())
            .remove(KEY_LAST_SNAPSHOT) // caixa nova: começa do zero
            .remove(KEY_LAST_SNAPSHOT_VERSION)
            .remove(KEY_ANNOUNCED)
            .apply()
        _info.value = loadInfo()
    }

    /** Esquece o iPad neste celular. A caixa no relay é do iPad: quem apaga é ele. */
    fun clear() {
        prefs.edit()
            .remove(KEY_RELAY_URL).remove(KEY_MAILBOX).remove(KEY_WRAPPED_MASTER)
            .remove(KEY_PEER_NAME).remove(KEY_PAIRED_AT).remove(KEY_LAST_SNAPSHOT)
            .remove(KEY_LAST_SNAPSHOT_VERSION).remove(KEY_ANNOUNCED)
            .apply()
        runCatching { keyStore().deleteEntry(KEY_ALIAS) }
        _info.value = null
    }

    fun credentials(): RelayCredentials? {
        val url = prefs.getString(KEY_RELAY_URL, null) ?: return null
        val mailbox = prefs.getString(KEY_MAILBOX, null) ?: return null
        val wrapped = prefs.getString(KEY_WRAPPED_MASTER, null)?.let(RelayCrypto::fromBase64Url) ?: return null
        val key = keyStore().getKey(KEY_ALIAS, null) as? SecretKey ?: return null
        val cipher = Cipher.getInstance(WRAP_TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, wrapped, 0, WRAP_IV_BYTES))
        }
        val master = cipher.doFinal(wrapped, WRAP_IV_BYTES, wrapped.size - WRAP_IV_BYTES)
        return RelayCredentials(url, mailbox, master)
    }

    private fun loadInfo(): PairingInfo? {
        val url = prefs.getString(KEY_RELAY_URL, null) ?: return null
        if (!prefs.contains(KEY_WRAPPED_MASTER)) return null
        return PairingInfo(
            peerName = prefs.getString(KEY_PEER_NAME, null),
            relayHost = runCatching { java.net.URI(url).host }.getOrNull() ?: url,
            pairedAt = prefs.getLong(KEY_PAIRED_AT, 0L),
        )
    }

    private fun keyStore() = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun wrappingKey(): SecretKey {
        (keyStore().getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "relay-master-key-wrap"
        const val WRAP_TRANSFORMATION = "AES/GCM/NoPadding"
        const val WRAP_IV_BYTES = 12

        const val KEY_DEVICE_ID = "deviceId"
        const val KEY_LAST_SNAPSHOT = "lastSnapshotAt"
        const val KEY_LAST_SNAPSHOT_VERSION = "lastSnapshotVersion"
        const val KEY_ANNOUNCED = "announced"
        const val KEY_RELAY_URL = "relayUrl"
        const val KEY_MAILBOX = "mailboxId"
        const val KEY_WRAPPED_MASTER = "wrappedMasterKey"
        const val KEY_PEER_NAME = "peerName"
        const val KEY_PAIRED_AT = "pairedAt"
    }
}
