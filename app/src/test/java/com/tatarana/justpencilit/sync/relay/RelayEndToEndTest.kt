package com.tatarana.justpencilit.sync.relay

import com.tatarana.justpencilit.sync.DeviceInfoDto
import com.tatarana.justpencilit.sync.InboxItemDto
import com.tatarana.justpencilit.sync.InboxManifest
import com.tatarana.justpencilit.sync.RelayCredentials
import com.tatarana.justpencilit.sync.ShareItemDto
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * O código Kotlin DE VERDADE do celular (RelaySyncTransport, RelayClient,
 * RelayCrypto, PairingCode) conversando com o relay de verdade (wrangler dev,
 * com o R2 do Miniflare) e com o simulador do iPad (tools/ipad-sim).
 *
 * Precisa do repositório justpencilit-relay ao lado, com `npm install` feito:
 *   ./gradlew testDebugUnitTest -PrelayRepo=../justpencilit-relay
 * Sem a propriedade, o teste é pulado.
 */
class RelayEndToEndTest {

    companion object {
        private const val PORT = 8799
        private val relayRepo: File? = System.getProperty("relayRepo")
            ?.takeIf { it.isNotBlank() }
            // O Gradle roda os testes dentro de app/: caminhos relativos partem da raiz.
            ?.let { path -> File(path).takeIf { it.isAbsolute } ?: File(File("..").canonicalFile, path) }
            ?.canonicalFile
        private var relay: Process? = null
        private lateinit var simDir: File

        @BeforeClass
        @JvmStatic
        fun startRelay() {
            assumeTrue("Sem -PrelayRepo: teste de ponta a ponta pulado", relayRepo != null)
            val repo = relayRepo!!
            simDir = File(repo, ".ipad-sim-e2e").apply { deleteRecursively(); mkdirs() }
            relay = ProcessBuilder(
                "node", "node_modules/wrangler/bin/wrangler.js", "dev",
                "--port", "$PORT", "--persist-to", File(simDir, "wrangler").path,
            ).directory(repo).redirectErrorStream(true)
                .redirectOutput(File(simDir, "wrangler.log"))
                .start()
            waitForRelay()
        }

        @AfterClass
        @JvmStatic
        fun stopRelay() {
            relay?.let { p ->
                killDescendants(p)
                p.destroyForcibly().waitFor(10, TimeUnit.SECONDS)
            }
        }

        /**
         * O wrangler sobe um processo `workerd` filho, que sobreviveria ao pai.
         * `Process.descendants()` é do Java 9 e não aparece no android.jar com
         * que os testes compilam — por isso via reflexão (roda na JVM 17).
         */
        private fun killDescendants(process: Process) {
            runCatching {
                val stream = Process::class.java.getMethod("descendants").invoke(process) as java.util.stream.Stream<*>
                stream.forEach { handle -> handle!!.javaClass.getMethod("destroyForcibly").apply { isAccessible = true }.invoke(handle) }
            }
        }

        private fun waitForRelay() {
            val deadline = System.currentTimeMillis() + 90_000
            while (System.currentTimeMillis() < deadline) {
                val up = runCatching {
                    (URL("http://localhost:$PORT/v1/ping").openConnection() as HttpURLConnection).run {
                        connectTimeout = 1000
                        responseCode // 404 = está no ar
                    }
                }.isSuccess
                if (up) return
                Thread.sleep(500)
            }
            error("O relay não subiu em 90 s (veja ${File(simDir, "wrangler.log")})")
        }

        /** Roda o simulador do iPad com o estado em [simDir]; devolve a saída. */
        fun sim(vararg args: String): String {
            val process = ProcessBuilder(listOf("node", "../tools/ipad-sim/cli.ts") + args + listOf("--relay", "http://localhost:$PORT"))
                .directory(simDir)
                .redirectErrorStream(true)
                .start()
            val out = process.inputStream.bufferedReader().readText()
            check(process.waitFor(60, TimeUnit.SECONDS) && process.exitValue() == 0) { "ipad-sim ${args.toList()} falhou:\n$out" }
            return out
        }
    }

    @Test
    fun `celular real, relay real e iPad simulado de ponta a ponta`() = runBlocking {
        // 1. O "iPad" cria a caixa e mostra o código; o celular lê.
        val code = sim("pair").lineSequence().first { it.startsWith("justpencilit://") }.trim()
        val pairing = PairingCode.parse(code, allowLocalHttp = true)
        assertEquals("iPad simulado", pairing.peerName)
        val creds = RelayCredentials(pairing.relayUrl, pairing.mailboxId, pairing.masterKey)
        val transport = RelaySyncTransport(isPaired = { true }, credentials = { creds })

        // 2. O celular se apresenta e manda uma fita, como o SyncManager faz.
        transport.announce(DeviceInfoDto(deviceId = "PIXEL-E2E", deviceName = "Pixel de teste"))
        val memoId = UUID.randomUUID().toString().uppercase()
        val audio = File.createTempFile("fita", ".m4a").apply { writeBytes(ByteArray(64 * 1024) { (it % 251).toByte() }) }
        val item = InboxItemDto(
            id = memoId, isNew = true, title = "Ideia do teste", createdAt = 1_000, updatedAt = 2_000,
            durationMs = 41_000, audioFileName = "$memoId.m4a", coverColor = "teal", sectionId = null,
        )
        val manifest = InboxManifest(deviceId = "PIXEL-E2E", deviceName = "Pixel de teste", sentAt = 3_000, items = listOf(item))
        transport.pushInbox(manifest, mapOf("$memoId.m4a" to audio))

        // 3. O "iPad" importa (e guarda exatamente o áudio que saiu daqui).
        assertTrue(sim("sync").contains("1 importada(s)"))
        assertArrayEquals(audio.readBytes(), File(simDir, ".ipad-sim/audio/$memoId.m4a").readBytes())
        assertTrue(sim("list").contains("Pixel de teste"))

        // 4. Depois da "transcrição", o texto volta, junto com as seções e as páginas.
        Thread.sleep(3_500)
        sim("sync")
        val pulled = assertNotNull(transport.pullSnapshot(knownVersion = null))
        val update = pulled!!.snapshot.memoUpdates.single { it.id == memoId }
        assertEquals("done", update.transcriptionStatus)
        assertTrue(update.transcript!!.startsWith("[simulado]"))
        assertEquals(2, pulled.snapshot.protocolVersion)
        assertEquals(4, pulled.snapshot.pages.size)

        // 5. A imagem de uma página da estante abre (PNG decifrado).
        val png = assertNotNull(transport.fetchPageImage(pulled.snapshot.pages.first().imageKey))!!
        assertArrayEquals(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()), png.copyOf(4))

        // 6. Nada mudou: o relay responde 304 e o celular não baixa nada.
        assertNull(transport.pullSnapshot(knownVersion = pulled.version))

        // 7. Fase 3: um link e uma foto compartilhados de outros apps.
        transport.pushShare(
            ShareItemDto(kind = "note", id = "NOTA-E2E", createdAt = 5_000, deviceId = "PIXEL-E2E", deviceName = "Pixel de teste", text = "https://exemplo.com"),
            image = null,
        )
        val foto = File.createTempFile("foto", ".jpg").apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)) }
        transport.pushShare(
            ShareItemDto(
                kind = "photo", id = "FOTO-E2E", createdAt = 6_000, deviceId = "PIXEL-E2E", deviceName = "Pixel de teste",
                text = "lousa", imageKey = RelaySyncTransport.shareImageKey("FOTO-E2E"), width = 3, height = 2,
            ),
            image = foto,
        )
        assertTrue(sim("sync").contains("2 compartilhado(s)"))
        assertArrayEquals(foto.readBytes(), File(simDir, ".ipad-sim/share/FOTO-E2E.jpg").readBytes())
        assertTrue(sim("list").contains("https://exemplo.com"))

        // 8. Apagar no celular apaga no "iPad".
        transport.pushInbox(manifest.copy(items = listOf(item.copy(isNew = false, updatedAt = 4_000, isDeleted = true))), emptyMap())
        assertTrue(sim("sync").contains("1 apagada(s) pelo celular"))
        assertTrue(sim("list").contains("Nenhuma fita"))

        sim("unpair")
        Unit
    }

    private fun <T> assertNotNull(value: T?): T? {
        org.junit.Assert.assertNotNull(value)
        return value
    }
}
