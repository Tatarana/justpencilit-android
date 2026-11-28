package com.tatarana.justpencilit.sync

import com.tatarana.justpencilit.data.AudioMemo
import com.tatarana.justpencilit.data.SyncState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Formato dos "pacotes" trocados com o iPad — o contrato entre os dois
 * apps, independente do transporte (hoje, o relay na Cloudflare). Descrição
 * completa em docs/SYNC_PROTOCOL.md: mudou aqui, muda lá.
 *
 * Datas em milissegundos desde 1970 (UTC). Ids são UUIDs em maiúsculas.
 */
/**
 * Versão do que o celular ESCREVE (caixa de entrada e `device/info`).
 * v1: exclusões nos dois sentidos (`isDeleted`, `deletedMemoIds`).
 *
 * A versão é por tipo de pacote: cada lado lê pacotes de versão menor ou igual
 * à que conhece; de versão maior, para e pede pra atualizar o app. Por isso o
 * snapshot pode subir de versão sem obrigar o iPad a entender um celular novo.
 */
const val SYNC_PROTOCOL_VERSION = 1

/**
 * Maior versão de snapshot que o celular sabe ler.
 * v2: `pages` — a estante de leitura (fase 2).
 */
const val SNAPSHOT_MAX_VERSION = 2
const val KIND_AUDIO_MEMO = "audio_memo"

val SyncJson = Json {
    ignoreUnknownKeys = true // o iPad pode mandar campos novos antes de nós sabermos ler
    encodeDefaults = true
}

/** Celular → iPad: o que está na caixa de entrada. */
@Serializable
data class InboxManifest(
    val protocolVersion: Int = SYNC_PROTOCOL_VERSION,
    val deviceId: String,
    val deviceName: String,
    val sentAt: Long,
    val items: List<InboxItemDto>,
)

@Serializable
data class InboxItemDto(
    val kind: String = KIND_AUDIO_MEMO,
    val id: String,
    /** true = fita nova (o áudio vai junto); false = só título/etiqueta mudaram. */
    val isNew: Boolean,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val durationMs: Long,
    /** Nome do arquivo anexado no pacote; null quando [isNew] = false. */
    val audioFileName: String?,
    val coverColor: String,
    val sectionId: String?,
    /** v1: a fita foi apagada no celular — o iPad apaga a dele. */
    val isDeleted: Boolean = false,
)

/**
 * Celular → iPad, em `device/info`: como este celular se apresenta. Sobe uma
 * vez logo depois de parear, para o iPad mostrar o nome antes da primeira fita.
 */
@Serializable
data class DeviceInfoDto(
    val protocolVersion: Int = SYNC_PROTOCOL_VERSION,
    val deviceId: String,
    val deviceName: String,
)

/**
 * Fase 3, em `share/<id>.json` (e a foto em `share/<id>.jpg`): algo
 * compartilhado de outro app. Fica fora de `inbox/` de propósito: um iPad que
 * ainda não sabe ler isto nem olha para lá, e as fitas seguem normais.
 */
const val SHARE_PROTOCOL_VERSION = 1

@Serializable
data class ShareItemDto(
    val protocolVersion: Int = SHARE_PROTOCOL_VERSION,
    /** "note" (texto/link → post-it) ou "photo" (foto → página). */
    val kind: String,
    val id: String,
    val createdAt: Long,
    val deviceId: String,
    val deviceName: String,
    /** O texto do post-it, ou a legenda da foto. */
    val text: String? = null,
    /** Só em "photo": onde está a imagem (JPEG, cifrada com essa chave como AAD). */
    val imageKey: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    /** Seção do iPad escolhida no celular; `null` = caixa de entrada do iPad. */
    val sectionId: String? = null,
)

/** iPad → celular: cópia de leitura + retorno do que o iPad processou. */
@Serializable
data class SnapshotDto(
    val protocolVersion: Int,
    val generatedAt: Long,
    /** Só seções de cadernos NÃO protegidos, a menos que o usuário libere no iPad. */
    val sections: List<SectionDto>,
    val memoUpdates: List<MemoUpdateDto>,
    /** v1: fitas deste celular que foram apagadas no iPad. */
    val deletedMemoIds: List<String> = emptyList(),
    /** v2: páginas dos cadernos não protegidos, para a estante de leitura. */
    val pages: List<PageDto> = emptyList(),
)

/**
 * v2: uma página de caderno, só para ler. A imagem fica no relay em
 * [imageKey] (cifrada com essa chave como AAD) e só é baixada quando a página
 * é aberta, ou antes se o caderno estiver guardado offline.
 */
@Serializable
data class PageDto(
    val id: String,
    val notebookId: String,
    val sectionId: String,
    val order: Int,
    /** Muda a cada edição no iPad. A imagem de cada revisão tem chave própria. */
    val rev: Long,
    val imageKey: String,
    val width: Int,
    val height: Int,
    /** Texto reconhecido pelo iPad (Live Text), para a busca. */
    val text: String? = null,
)

@Serializable
data class SectionDto(
    val id: String,
    val notebookId: String,
    val notebookTitle: String,
    val title: String,
    val order: Int,
    val notebookColor: String,
)

@Serializable
data class MemoUpdateDto(
    val id: String,
    val title: String? = null,
    val transcript: String? = null,
    val transcriptionStatus: String,
)

fun AudioMemo.toInboxItem(): InboxItemDto {
    val isNew = syncState == SyncState.LOCAL_ONLY
    return InboxItemDto(
        id = id,
        isNew = isNew,
        title = title,
        createdAt = createdAt,
        updatedAt = updatedAt,
        durationMs = durationMs,
        audioFileName = if (isNew) audioFileName else null,
        coverColor = coverColor.raw,
        sectionId = sectionId,
        isDeleted = deletedAt != null,
    )
}
