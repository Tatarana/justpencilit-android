package com.tatarana.justpencilit.sync

import java.io.File

/** Transporte falso: guarda o que subiu e devolve o snapshot que o teste mandar. */
class FakeTransport : SyncTransport {
    var reachable = true
    val announced = mutableListOf<DeviceInfoDto>()
    val pushed = mutableListOf<InboxManifest>()
    val pushedFiles = mutableListOf<String>()
    var snapshot: PulledSnapshot? = null
    var lastKnownVersion: String? = "nunca pedido"
    var failNextWith: Exception? = null
    val images = mutableMapOf<String, ByteArray>()

    override suspend fun isReachable() = reachable

    override suspend fun announce(info: DeviceInfoDto) {
        failNextWith?.let { failNextWith = null; throw it }
        announced += info
    }

    override suspend fun pushInbox(manifest: InboxManifest, files: Map<String, File>) {
        failNextWith?.let { failNextWith = null; throw it }
        pushed += manifest
        pushedFiles += files.keys
    }

    override suspend fun pullSnapshot(knownVersion: String?): PulledSnapshot? {
        lastKnownVersion = knownVersion
        val current = snapshot ?: return null
        return if (current.version != null && current.version == knownVersion) null else current
    }

    val shares = mutableListOf<ShareItemDto>()
    val shareImages = mutableListOf<ByteArray>()

    override suspend fun pushShare(item: ShareItemDto, image: File?) {
        failNextWith?.let { failNextWith = null; throw it }
        shares += item
        image?.let { shareImages += it.readBytes() }
    }

    override suspend fun fetchPageImage(imageKey: String): ByteArray? = images[imageKey]
}
