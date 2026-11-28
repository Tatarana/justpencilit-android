package com.tatarana.justpencilit.sync.relay

import com.tatarana.justpencilit.sync.DeviceInfoDto
import com.tatarana.justpencilit.sync.InboxManifest
import com.tatarana.justpencilit.sync.PairingStore
import com.tatarana.justpencilit.sync.PulledSnapshot
import com.tatarana.justpencilit.sync.RelayCredentials
import com.tatarana.justpencilit.sync.ShareItemDto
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
 *   device/info                        nome e id deste celular, logo depois de parear
 *   share/<id>.jpg e share/<id>.json   algo compartilhado de outro app (fase 3)
 *   snapshot/manifest                  o que o iPad devolve (seções, transcrições, exclusões)
 */
class RelaySyncTransport(
    private val isPaired: () -> Boolean,
    /** As chaves do pareamento. Uma função (e não o PairingStore) para os
     *  testes da JVM rodarem este código de verdade, sem o Keystore. */
    private val credentials: () -> RelayCredentials?,
) : SyncTransport {

    constructor(pairing: PairingStore) : this(pairing::isPaired::get, pairing::credentials)

    override suspend fun isReachable(): Boolean = isPaired()

    override suspend fun announce(info: DeviceInfoDto) {
        val session = session()
        val json = SyncJson.encodeToString(DeviceInfoDto.serializer(), info)
        val sealed = RelayCrypto.seal(session.encKey, DEVICE_INFO_KEY, json.encodeToByteArray())
        session.client.put(DEVICE_INFO_KEY, sealed.size.toLong()) { it.write(sealed) }
    }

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

    override suspend fun pullSnapshot(knownVersion: String?): PulledSnapshot? {
        val session = session()
        // 304 (não mudou) ou 404 (o iPad ainda não publicou): nada a fazer.
        val fetched = session.client.getIfChanged(SNAPSHOT_KEY, knownVersion) ?: return null
        val json = RelayCrypto.open(session.encKey, SNAPSHOT_KEY, fetched.bytes).decodeToString()
        val snapshot = SyncJson.decodeFromString(SnapshotDto.serializer(), json)
        return PulledSnapshot(snapshot, fetched.etag)
    }

    override suspend fun pushShare(item: ShareItemDto, image: File?) {
        val session = session()
        if (image != null) {
            val key = requireNotNull(item.imageKey) { "foto sem imageKey: ${item.id}" }
            session.client.put(key, image.length() + RelayCrypto.OVERHEAD) { out ->
                RelayCrypto.sealTo(out, session.encKey, key) { plain -> image.inputStream().use { it.copyTo(plain) } }
            }
        }
        val key = shareKey(item.id)
        val sealed = RelayCrypto.seal(session.encKey, key, SyncJson.encodeToString(ShareItemDto.serializer(), item).encodeToByteArray())
        session.client.put(key, sealed.size.toLong()) { it.write(sealed) }
    }

    override suspend fun fetchPageImage(imageKey: String): ByteArray? {
        val session = session()
        val blob = session.client.get(imageKey) ?: return null
        return RelayCrypto.open(session.encKey, imageKey, blob)
    }

    private class Session(val client: RelayClient, val encKey: ByteArray)

    private fun session(): Session {
        val creds = checkNotNull(credentials()) { "Caderneta não pareada" }
        val keys = RelayCrypto.deriveKeys(creds.masterKey, creds.mailboxId)
        return Session(RelayClient(creds.relayUrl, creds.mailboxId, keys.token), keys.encKey)
    }

    companion object {
        const val SNAPSHOT_KEY = "snapshot/manifest"
        const val DEVICE_INFO_KEY = "device/info"
        fun audioKey(memoId: String) = "inbox/$memoId.m4a"
        fun itemKey(memoId: String, updatedAt: Long) = "inbox/$memoId-$updatedAt.json"
        fun shareKey(id: String) = "share/$id.json"
        fun shareImageKey(id: String) = "share/$id.jpg"
    }
}
