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

    /** Apresenta este celular ao iPad (nome e id). */
    suspend fun announce(info: DeviceInfoDto)

    /** Entrega a caixa de entrada. [files]: nome no pacote → arquivo local. Lança erro se falhar. */
    suspend fun pushInbox(manifest: InboxManifest, files: Map<String, File>)

    /**
     * Pede o snapshot do iPad. [knownVersion] = a versão que já temos (o ETag
     * do relay); `null` de volta quando não mudou ou o iPad ainda não publicou.
     */
    suspend fun pullSnapshot(knownVersion: String?): PulledSnapshot?

    /** Fase 3: sobe algo compartilhado ([image] antes do JSON, como as fitas). */
    suspend fun pushShare(item: ShareItemDto, image: File?)

    /** v2: a imagem de uma página da estante, já decifrada; `null` se não existe mais. */
    suspend fun fetchPageImage(imageKey: String): ByteArray?
}

/** O snapshot e a versão dele, para pedir "só se mudou" na próxima vez. */
class PulledSnapshot(val snapshot: SnapshotDto, val version: String?)

/**
 * Não deu para falar com o outro lado (sem internet, servidor fora do ar,
 * tempo esgotado). Não é erro de verdade: as fitas esperam a próxima vez.
 */
class TransportUnavailableException(cause: Throwable) : IOException(cause.message, cause)
