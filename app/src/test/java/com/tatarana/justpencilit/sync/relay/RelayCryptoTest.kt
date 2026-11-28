package com.tatarana.justpencilit.sync.relay

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * Os vetores vêm de PROTOCOL.md §3.4 no repo justpencilit-relay, gerados pela
 * implementação de referência em TypeScript. Bater com eles é o que garante
 * que o celular, o iPad e o relay falam a mesma língua.
 */
class RelayCryptoTest {
    private val master = ByteArray(32) { it.toByte() }
    private val mailbox = "AAECAwQFBgcICQoLDA0ODw"
    private val nonce = ByteArray(12) { (0xa0 + it).toByte() }
    private val objectKey = "snapshot/manifest"
    private val plaintext = "JustPencilIt".toByteArray()

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun unhex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    @Test
    fun `deriva o mesmo token e a mesma chave da referência`() {
        val keys = RelayCrypto.deriveKeys(master, mailbox)
        assertEquals("ZtymvVeYTWbnvYBV08ixgR8JhCpWVe8dhvwzUGYkkyE", keys.token)
        assertEquals("fa1170c6737887a0dd37398ea281947f7049750ac51fb9e8b3d605c1ac5234b3", hex(keys.encKey))
    }

    @Test
    fun `sela byte a byte igual à referência`() {
        val keys = RelayCrypto.deriveKeys(master, mailbox)
        val blob = RelayCrypto.seal(keys.encKey, objectKey, plaintext, nonce)
        assertEquals(
            "01a0a1a2a3a4a5a6a7a8a9aaaba6695da556fcbd10c3d126883263b5f59be18e14816d7994d0ddf0ea",
            hex(blob),
        )
    }

    @Test
    fun `abre um pacote selado pela referência`() {
        val keys = RelayCrypto.deriveKeys(master, mailbox)
        val blob = unhex("01a0a1a2a3a4a5a6a7a8a9aaaba6695da556fcbd10c3d126883263b5f59be18e14816d7994d0ddf0ea")
        assertArrayEquals(plaintext, RelayCrypto.open(keys.encKey, objectKey, blob))
    }

    @Test
    fun `pacote movido para outra chave não abre`() {
        val keys = RelayCrypto.deriveKeys(master, mailbox)
        val blob = RelayCrypto.seal(keys.encKey, objectKey, plaintext)
        assertThrows(Exception::class.java) { RelayCrypto.open(keys.encKey, "inbox/outra", blob) }
    }

    @Test
    fun `pacote adulterado não abre`() {
        val keys = RelayCrypto.deriveKeys(master, mailbox)
        val blob = RelayCrypto.seal(keys.encKey, objectKey, plaintext)
        blob[blob.size - 1] = (blob.last().toInt() xor 1).toByte()
        assertThrows(Exception::class.java) { RelayCrypto.open(keys.encKey, objectKey, blob) }
    }

    @Test
    fun `cifra em fluxo tem o tamanho anunciado e abre igual`() {
        val keys = RelayCrypto.deriveKeys(master, mailbox)
        val audio = ByteArray(200_000) { (it * 31).toByte() }
        val out = ByteArrayOutputStream()
        RelayCrypto.sealTo(out, keys.encKey, "inbox/X.m4a") { it.write(audio) }
        assertEquals(audio.size + RelayCrypto.OVERHEAD, out.size())
        assertArrayEquals(audio, RelayCrypto.open(keys.encKey, "inbox/X.m4a", out.toByteArray()))
    }

    @Test
    fun `HKDF confere com o caso 1 da RFC 5869`() {
        val okm = RelayCrypto.hkdfSha256(
            ikm = unhex("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b"),
            salt = unhex("000102030405060708090a0b0c"),
            info = unhex("f0f1f2f3f4f5f6f7f8f9"),
            length = 42,
        )
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            hex(okm),
        )
    }
}

class PairingCodeTest {
    private val key = RelayCrypto.base64Url(ByteArray(32) { it.toByte() })

    @Test
    fun `lê o QR do iPad`() {
        val code = PairingCode.parse(
            "justpencilit://pair?v=1&relay=https%3A%2F%2Frelay.example.com%2F&m=AAECAwQFBgcICQoLDA0ODw&k=$key&n=iPad%20do%20Fer"
        )
        assertEquals("https://relay.example.com", code.relayUrl)
        assertEquals("AAECAwQFBgcICQoLDA0ODw", code.mailboxId)
        assertArrayEquals(ByteArray(32) { it.toByte() }, code.masterKey)
        assertEquals("iPad do Fer", code.peerName)
    }

    @Test
    fun `nome do iPad é opcional`() {
        val code = PairingCode.parse("justpencilit://pair?v=1&relay=https://r.example&m=AAECAwQFBgcICQoLDA0ODw&k=$key")
        assertNull(code.peerName)
    }

    @Test
    fun `http só para o relay local, e só quando permitido`() {
        val local = "justpencilit://pair?v=1&relay=http%3A%2F%2F10.0.2.2%3A8787&m=AAECAwQFBgcICQoLDA0ODw&k=$key"
        assertEquals("http://10.0.2.2:8787", PairingCode.parse(local, allowLocalHttp = true).relayUrl)
        assertThrows(IllegalArgumentException::class.java) { PairingCode.parse(local) }

        val remote = "justpencilit://pair?v=1&relay=http%3A%2F%2Fexample.com&m=AAECAwQFBgcICQoLDA0ODw&k=$key"
        assertThrows(IllegalArgumentException::class.java) { PairingCode.parse(remote, allowLocalHttp = true) }
    }

    @Test
    fun `recusa códigos ruins`() {
        val bad = listOf(
            "https://example.com",
            "justpencilit://pair?v=2&relay=https://r.example&m=AAECAwQFBgcICQoLDA0ODw&k=$key",
            "justpencilit://pair?v=1&relay=http://r.example&m=AAECAwQFBgcICQoLDA0ODw&k=$key",
            "justpencilit://pair?v=1&relay=https://r.example&m=curto&k=$key",
            "justpencilit://pair?v=1&relay=https://r.example&m=AAECAwQFBgcICQoLDA0ODw&k=AAAA",
            "justpencilit://pair?v=1&relay=https://r.example&m=AAECAwQFBgcICQoLDA0ODw",
            "",
        )
        for (text in bad) {
            assertThrows(text, IllegalArgumentException::class.java) { PairingCode.parse(text) }
        }
    }
}
