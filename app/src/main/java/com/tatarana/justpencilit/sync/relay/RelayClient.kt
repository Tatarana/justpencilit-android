package com.tatarana.justpencilit.sync.relay

import com.tatarana.justpencilit.sync.SyncJson
import com.tatarana.justpencilit.sync.TransportUnavailableException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Erro com resposta do relay (ele está no ar, mas recusou o pedido). */
class RelayHttpException(val status: Int, val code: String?) :
    IOException("Relay respondeu $status${code?.let { " ($it)" } ?: ""}") {
    /** A caixa sumiu ou o token não vale mais: o iPad desfez o pareamento. */
    val isPairingRevoked: Boolean get() = status == 403 || code == "mailbox_not_found"

    /** Passou do limite de pedidos por minuto: não é erro, é "espera um pouco". */
    val isRateLimited: Boolean get() = status == 429
}

@Serializable
data class RelayObject(val key: String, val size: Long, val etag: String, val uploaded: String)

@Serializable
private data class ListResponse(val objects: List<RelayObject>, val cursor: String? = null)

@Serializable
private data class ErrorResponse(val error: String? = null)

/**
 * HTTP cru com o relay (PROTOCOL.md §4). Não sabe nada de cifra: só leva e
 * traz bytes. `HttpURLConnection` em vez de OkHttp/Ktor porque são quatro
 * chamadas simples — não vale uma dependência.
 */
class RelayClient(baseUrl: String, mailboxId: String, private val token: String) {
    private val base = "${baseUrl.trimEnd('/')}/v1/mailboxes/$mailboxId"

    suspend fun list(prefix: String): List<RelayObject> {
        val all = mutableListOf<RelayObject>()
        var cursor: String? = null
        do {
            val query = buildString {
                append("?prefix=").append(URLEncoder.encode(prefix, "UTF-8"))
                cursor?.let { append("&cursor=").append(URLEncoder.encode(it, "UTF-8")) }
            }
            val page = SyncJson.decodeFromString<ListResponse>(request("GET", "$base/objects$query")!!.decodeToString())
            all += page.objects
            cursor = page.cursor
        } while (cursor != null)
        return all
    }

    /** `null` se o pacote não existe. */
    suspend fun get(key: String): ByteArray? = try {
        request("GET", "$base/objects/$key")
    } catch (e: RelayHttpException) {
        if (e.status == 404 && e.code == "object_not_found") null else throw e
    }

    class Fetched(val bytes: ByteArray, val etag: String?)

    /** `null` se o pacote não existe ou ainda está na versão [etag] (304). */
    suspend fun getIfChanged(key: String, etag: String?): Fetched? = try {
        var responseEtag: String? = null
        val bytes = request("GET", "$base/objects/$key", ifNoneMatch = etag, onEtag = { responseEtag = it })
        bytes?.let { Fetched(it, responseEtag) }
    } catch (e: RelayHttpException) {
        if (e.status == 404 && e.code == "object_not_found") null else throw e
    }

    suspend fun put(key: String, length: Long, writeBody: (OutputStream) -> Unit) {
        request("PUT", "$base/objects/$key", length, writeBody)
    }

    suspend fun delete(key: String) {
        request("DELETE", "$base/objects/$key")
    }

    /** Confere se a caixa existe e o token vale — usado logo depois de ler o QR. */
    suspend fun checkAccess() {
        request("GET", "$base/objects?limit=1")
    }

    private suspend fun request(
        method: String,
        url: String,
        length: Long? = null,
        writeBody: ((OutputStream) -> Unit)? = null,
        ifNoneMatch: String? = null,
        onEtag: (String?) -> Unit = {},
    ): ByteArray? = withContext(Dispatchers.IO) {
        val conn = try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 60_000
                useCaches = false
                setRequestProperty("Authorization", "Bearer $token")
                ifNoneMatch?.let { setRequestProperty("If-None-Match", it) }
                if (writeBody != null && length != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/octet-stream")
                    setFixedLengthStreamingMode(length)
                }
            }
        } catch (e: IOException) {
            throw TransportUnavailableException(e)
        }
        try {
            if (writeBody != null) conn.outputStream.use(writeBody)
            val status = conn.responseCode
            if (status == HttpURLConnection.HTTP_NOT_MODIFIED) return@withContext null
            if (status !in 200..299) {
                val body = conn.errorStream?.use { it.readBytes() }?.decodeToString()
                val code = body?.let { runCatching { SyncJson.decodeFromString<ErrorResponse>(it).error }.getOrNull() }
                throw RelayHttpException(status, code)
            }
            onEtag(conn.getHeaderField("ETag"))
            if (status == 204) null else conn.inputStream.use { it.readBytes() }
        } catch (e: RelayHttpException) {
            throw e
        } catch (e: IOException) {
            // Sem internet, DNS, tempo esgotado, conexão caída no meio.
            throw TransportUnavailableException(e)
        } finally {
            conn.disconnect()
        }
    }
}
