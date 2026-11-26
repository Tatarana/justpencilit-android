package com.tatarana.justpencilit.sync

import android.content.Context
import java.util.UUID

/**
 * Estado do pareamento com o iPad. v0 sempre "não pareado": quando o
 * pareamento por QR existir, a chave compartilhada NÃO deve ficar aqui em
 * texto puro — vai pro Android Keystore.
 */
class PairingStore(context: Context) {
    private val prefs = context.getSharedPreferences("pairing", Context.MODE_PRIVATE)

    val isPaired: Boolean get() = prefs.getBoolean(KEY_PAIRED, false)
    val peerName: String? get() = prefs.getString(KEY_PEER_NAME, null)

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

    private companion object {
        const val KEY_PAIRED = "paired"
        const val KEY_PEER_NAME = "peerName"
        const val KEY_DEVICE_ID = "deviceId"
        const val KEY_LAST_SNAPSHOT = "lastSnapshotAt"
    }
}
