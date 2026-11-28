package com.tatarana.justpencilit.sync.relay

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.URI
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.CipherOutputStream
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifra de ponta a ponta do relay — a mesma de `reference/crypto.ts` no repo
 * justpencilit-relay (PROTOCOL.md §3). Os testes conferem byte a byte com os
 * vetores de lá: se um lado mudar, o outro para de abrir os pacotes.
 *
 * Só usa `javax.crypto`, então roda igual no aparelho e nos testes da JVM.
 */
object RelayCrypto {
    const val BLOB_VERSION: Byte = 0x01
    const val NONCE_BYTES = 12
    const val TAG_BYTES = 16
    const val OVERHEAD = 1 + NONCE_BYTES + TAG_BYTES

    private val random = SecureRandom()

    class Keys(
        /** Vai no `Authorization: Bearer`. O relay guarda só o hash. */
        val token: String,
        /** AES-256-GCM. Nunca sai do aparelho. */
        val encKey: ByteArray,
    )

    fun deriveKeys(masterKey: ByteArray, mailboxId: String): Keys {
        require(masterKey.size == 32) { "masterKey precisa ter 32 bytes" }
        val salt = mailboxId.toByteArray(Charsets.UTF_8)
        val token = hkdfSha256(masterKey, salt, "justpencilit relay auth v1".toByteArray(), 32)
        val encKey = hkdfSha256(masterKey, salt, "justpencilit relay enc v1".toByteArray(), 32)
        return Keys(base64Url(token), encKey)
    }

    /** Cifra tudo em memória — para pacotes pequenos (JSON). */
    fun seal(encKey: ByteArray, objectKey: String, plaintext: ByteArray, nonce: ByteArray = newNonce()): ByteArray {
        val out = ByteArrayOutputStream(plaintext.size + OVERHEAD)
        sealTo(out, encKey, objectKey, nonce) { it.write(plaintext) }
        return out.toByteArray()
    }

    /**
     * Cifra em fluxo direto para [out] — para áudio, sem carregar o arquivo
     * inteiro na memória. O tamanho final é sempre `tamanho original + OVERHEAD`.
     */
    fun sealTo(
        out: OutputStream,
        encKey: ByteArray,
        objectKey: String,
        nonce: ByteArray = newNonce(),
        writePlaintext: (OutputStream) -> Unit,
    ) {
        require(nonce.size == NONCE_BYTES)
        out.write(BLOB_VERSION.toInt())
        out.write(nonce)
        val cipher = gcm(Cipher.ENCRYPT_MODE, encKey, nonce, objectKey)
        // CipherOutputStream fecharia o `out` junto; o embrulho evita isso.
        val cipherOut = CipherOutputStream(NonClosing(out), cipher)
        writePlaintext(cipherOut)
        cipherOut.close() // grava a tag
    }

    /** Abre um pacote lido de [objectKey]. Lança erro se foi adulterado ou trocado de lugar. */
    fun open(encKey: ByteArray, objectKey: String, blob: ByteArray): ByteArray {
        require(blob.size >= OVERHEAD) { "pacote curto demais" }
        require(blob[0] == BLOB_VERSION) { "versão de pacote desconhecida: ${blob[0]}" }
        val nonce = blob.copyOfRange(1, 1 + NONCE_BYTES)
        val cipher = gcm(Cipher.DECRYPT_MODE, encKey, nonce, objectKey)
        return cipher.doFinal(blob, 1 + NONCE_BYTES, blob.size - 1 - NONCE_BYTES)
    }

    private fun gcm(mode: Int, key: ByteArray, nonce: ByteArray, objectKey: String): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BYTES * 8, nonce))
            updateAAD(objectKey.toByteArray(Charsets.UTF_8))
        }

    private fun newNonce() = ByteArray(NONCE_BYTES).also(random::nextBytes)

    /** HKDF (RFC 5869) com HMAC-SHA256. */
    internal fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt.takeIf { it.isNotEmpty() } ?: ByteArray(32), "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val out = ByteArrayOutputStream()
        var block = ByteArray(0)
        var counter = 1
        while (out.size() < length) {
            mac.update(block)
            mac.update(info)
            mac.update(counter.toByte())
            block = mac.doFinal()
            out.write(block)
            counter++
        }
        return out.toByteArray().copyOf(length)
    }

    fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    fun fromBase64Url(text: String): ByteArray = Base64.getUrlDecoder().decode(text)

    private class NonClosing(private val target: OutputStream) : OutputStream() {
        override fun write(b: Int) = target.write(b)
        override fun write(b: ByteArray, off: Int, len: Int) = target.write(b, off, len)
        override fun flush() = target.flush()
        override fun close() = target.flush()
    }
}

/** O que o QR do iPad carrega (PROTOCOL.md §2). */
class PairingCode(
    val relayUrl: String,
    val mailboxId: String,
    val masterKey: ByteArray,
    /** Nome do iPad, para mostrar na tela. Opcional. */
    val peerName: String?,
) {
    companion object {
        private val MAILBOX_ID = Regex("^[A-Za-z0-9_-]{22}$")

        /** Endereços do relay local (o computador, visto do emulador ou dele mesmo). */
        private val LOCAL_HOSTS = setOf("10.0.2.2", "localhost", "127.0.0.1")

        /**
         * Lança [IllegalArgumentException] com uma mensagem legível se o código
         * não servir. [allowLocalHttp] (só na build de debug) aceita
         * `http://10.0.2.2` e afins, para testar com o relay no computador.
         */
        fun parse(text: String, allowLocalHttp: Boolean = false): PairingCode {
            val uri = runCatching { URI(text.trim()) }.getOrNull()
            require(uri != null && uri.scheme == "justpencilit" && uri.host == "pair") {
                "Isso não é um código de pareamento do JustPencilIt."
            }
            val params = (uri.rawQuery ?: "").split("&").filter { it.isNotEmpty() }.associate {
                val (k, v) = it.split("=", limit = 2).let { p -> p[0] to p.getOrElse(1) { "" } }
                URLDecoder.decode(k, "UTF-8") to URLDecoder.decode(v, "UTF-8")
            }
            require(params["v"] == "1") { "Código de uma versão mais nova do JustPencilIt. Atualize a Caderneta." }

            val relay = params["relay"]
            val mailbox = params["m"]
            val key = params["k"]
            require(!relay.isNullOrEmpty() && !mailbox.isNullOrEmpty() && !key.isNullOrEmpty()) {
                "Código de pareamento incompleto."
            }
            val relayUri = runCatching { URI(relay) }.getOrNull()
            val isLocalHttp = allowLocalHttp && relayUri?.scheme == "http" && relayUri.host in LOCAL_HOSTS
            require(relayUri?.scheme == "https" || isLocalHttp) {
                "O endereço do servidor precisa ser https."
            }
            require(MAILBOX_ID.matches(mailbox)) { "Código de pareamento inválido." }
            val masterKey = runCatching { RelayCrypto.fromBase64Url(key) }.getOrNull()
            require(masterKey != null && masterKey.size == 32) { "Código de pareamento inválido." }

            return PairingCode(relay.trimEnd('/'), mailbox, masterKey, params["n"]?.takeIf { it.isNotBlank() })
        }
    }
}
