package com.tatarana.justpencilit.data

import android.content.Context
import java.io.File

/**
 * Arquivos `.m4a` das fitas, fora do banco (mesmo padrão do AudioStore do
 * iPad). Ficam em `filesDir`, que é privado do app e já criptografado pelo
 * próprio Android (File-Based Encryption, padrão desde o Android 10) — o
 * equivalente à Data Protection do iOS, sem criptografia caseira.
 */
class AudioStore(context: Context) {
    val directory: File = File(context.filesDir, "AudioMemos").apply { mkdirs() }

    fun file(fileName: String): File = File(directory, fileName)

    fun delete(fileName: String) {
        file(fileName).delete()
    }
}
