package com.tatarana.justpencilit.sync.relay

import com.tatarana.justpencilit.sync.InboxManifest
import com.tatarana.justpencilit.sync.PairingStore
import com.tatarana.justpencilit.sync.SnapshotDto
import com.tatarana.justpencilit.sync.SyncJson
import com.tatarana.justpencilit.sync.SyncTransport
import java.io.File

/**
 * Sincroniza pelo relay na Cloudflare, de qualquer rede. Tudo que sobe é
 * cifrado aqui com a chave do pareamento; o relay só vê bytes opacos.
 *
 * Organização da caixa (PROTOCOL.md §5 do repo justpencilit-relay):
 *   inbox/<memoId>.m4a                 áudio de uma fita nova
 *   inbox/<memoId>-<updatedAt>.json    dados da fita — sobe por último, é o "pronto"
 *   snapshot/manifest                  o que o iPad devolve (seções, transcrições)
 */
class RelaySyncTransport(private val pairing: PairingStore) : SyncTransport {

    override suspend fun isReachable(): Boolean = pairing.isPaired

    override suspend fun pushInbox(manifest: InboxManifest, files: Map<String, File>) {
        val session = session()
        for (item in manifest.items) {
            // Áudio antes dos dados: o iPad só olha uma fita quando o .json
            // existe, então nunca pega um áudio pela metade.
            if (item.isNew) {
                val name = requireNotNull(item.audioFileName) { "fita nova sem áudio: ${item.id}" }
                val file = requireNotNull(files[name]) { "arquivo de áudio ausente: $name" }
                val key = audioKey(item.id)
                session.client.put(key, file.length() + RelayCrypto.OVERHEAD) { out ->
                    RelayCrypto.sealTo(out, session.encKey, key) { plain ->
                        file.inputStream().use { it.copyTo(plain) }
                    }
                }
            }
            // Um .json por versão da fita: renomear uma fita que o iPad ainda
            // não importou não apaga o registro de que ela é nova.
            val key = itemKey(item.id, item.updatedAt)
            val json = SyncJson.encodeToString(InboxManifest.serializer(), manifest.copy(items = listOf(item)))
            val sealed = RelayCrypto.seal(session.encKey, key, json.encodeToByteArray())
            session.client.put(key, sealed.size.toLong()) { it.write(sealed) }
        }
    }

    override suspend fun pullSnapshot(since: Long?): SnapshotDto? {
        val session = session()
        val blob = session.client.get(SNAPSHOT_KEY) ?: return null // o iPad ainda não publicou nada
        val json = RelayCrypto.open(session.encKey, SNAPSHOT_KEY, blob).decodeToString()
        val snapshot = SyncJson.decodeFromString(SnapshotDto.serializer(), json)
        return snapshot.takeIf { since == null || it.generatedAt > since }
    }

    private class Session(val client: RelayClient, val encKey: ByteArray)

    private fun session(): Session {
        val creds = checkNotNull(pairing.credentials()) { "Caderneta não pareada" }
        val keys = RelayCrypto.deriveKeys(creds.masterKey, creds.mailboxId)
        return Session(RelayClient(creds.relayUrl, creds.mailboxId, keys.token), keys.encKey)
    }

    companion object {
        const val SNAPSHOT_KEY = "snapshot/manifest"
        fun audioKey(memoId: String) = "inbox/$memoId.m4a"
        fun itemKey(memoId: String, updatedAt: Long) = "inbox/$memoId-$updatedAt.json"
    }
}
