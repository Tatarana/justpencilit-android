package com.tatarana.justpencilit.sync

import java.io.File
import java.io.IOException

/**
 * Como os pacotes chegam ao iPad. Trocar o transporte não deve exigir mexer
 * em mais nada além disto. Hoje o único é o relay na Cloudflare
 * ([com.tatarana.justpencilit.sync.relay.RelaySyncTransport]).
 */
interface SyncTransport {
    /** Há um iPad pareado com quem tentar falar? (Não testa a rede.) */
    suspend fun isReachable(): Boolean

    /** Entrega a caixa de entrada. [files]: nome no pacote → arquivo local. Lança erro se falhar. */
    suspend fun pushInbox(manifest: InboxManifest, files: Map<String, File>)

    /** Pede o snapshot do iPad; [since] = último recebido (null = completo). */
    suspend fun pullSnapshot(since: Long?): SnapshotDto?
}

/**
 * Não deu para falar com o outro lado (sem internet, servidor fora do ar,
 * tempo esgotado). Não é erro de verdade: as fitas esperam a próxima vez.
 */
class TransportUnavailableException(cause: Throwable) : IOException(cause.message, cause)
