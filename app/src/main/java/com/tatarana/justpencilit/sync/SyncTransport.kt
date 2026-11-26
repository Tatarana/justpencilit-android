package com.tatarana.justpencilit.sync

import java.io.File

/**
 * Como os pacotes chegam ao iPad. Trocar o transporte (Wi-Fi local → Google
 * Drive, por exemplo) não deve exigir mexer em mais nada além disto.
 */
interface SyncTransport {
    /** O iPad pareado está alcançável agora (mesma rede, app aberto)? */
    suspend fun isReachable(): Boolean

    /** Entrega a caixa de entrada. [files]: nome no pacote → arquivo local. Lança erro se falhar. */
    suspend fun pushInbox(manifest: InboxManifest, files: Map<String, File>)

    /** Pede o snapshot do iPad; [since] = último recebido (null = completo). */
    suspend fun pullSnapshot(since: Long?): SnapshotDto?
}

/**
 * v0: ainda não existe o lado do iPad (servidor local + pareamento por QR),
 * então o transporte sempre diz "iPad fora de alcance". As fitas ficam
 * guardadas como pendentes, que é exatamente o comportamento final quando
 * o iPad não está por perto.
 */
object NoopSyncTransport : SyncTransport {
    override suspend fun isReachable(): Boolean = false

    override suspend fun pushInbox(manifest: InboxManifest, files: Map<String, File>) {
        error("Transporte de sincronização ainda não implementado")
    }

    override suspend fun pullSnapshot(since: Long?): SnapshotDto? = null
}
