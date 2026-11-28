package com.tatarana.justpencilit.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Fase 3: algo compartilhado de outro app (um texto, um link, uma foto) que
 * vai pro iPad. Fica aqui só até subir; depois o iPad é o dono.
 */
@Entity(tableName = "share_items")
data class ShareItem(
    @PrimaryKey val id: String,
    /** [ShareKind.raw]. */
    val kind: String,
    val text: String?,
    /** A foto já reduzida e sem metadados (EXIF), em `filesDir/Share`. */
    val imageFileName: String?,
    val width: Int,
    val height: Int,
    val sectionId: String?,
    val createdAt: Long,
)

enum class ShareKind(val raw: String) { NOTE("note"), PHOTO("photo") }

@Dao
interface ShareDao {
    @Query("SELECT * FROM share_items ORDER BY createdAt")
    suspend fun pending(): List<ShareItem>

    @Query("SELECT COUNT(*) FROM share_items")
    fun observeCount(): Flow<Int>

    @Insert
    suspend fun insert(item: ShareItem)

    @Delete
    suspend fun delete(item: ShareItem)
}

class ShareRepository(
    context: Context,
    private val dao: ShareDao,
    /** Agenda uma sincronização, como as fitas. */
    private val onLocalChange: () -> Unit = {},
) {
    private val resolver = context.contentResolver
    private val dir = File(context.filesDir, "Share").apply { mkdirs() }

    fun pendingCount(): Flow<Int> = dao.observeCount()
    suspend fun pending(): List<ShareItem> = dao.pending()
    fun imageFile(item: ShareItem): File? = item.imageFileName?.let { File(dir, it) }

    suspend fun enqueueText(text: String, sectionId: String?) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        dao.insert(
            ShareItem(
                id = newId(), kind = ShareKind.NOTE.raw, text = clean, imageFileName = null,
                width = 0, height = 0, sectionId = sectionId, createdAt = System.currentTimeMillis(),
            )
        )
        onLocalChange()
    }

    /**
     * Reduz a foto (no máximo [MAX_SIDE] px no lado maior) e regrava em JPEG.
     * Regravar também tira os metadados: a localização do GPS e o modelo da
     * câmera não vão junto. Devolve `false` se a imagem não pôde ser lida.
     */
    suspend fun enqueueImage(uri: Uri, caption: String?, sectionId: String?): Boolean = withContext(Dispatchers.IO) {
        val bitmap = decodeScaled(uri) ?: return@withContext false
        val id = newId()
        val name = "$id.jpg"
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        dao.insert(
            ShareItem(
                id = id, kind = ShareKind.PHOTO.raw, text = caption?.trim()?.ifEmpty { null }, imageFileName = name,
                width = bitmap.width, height = bitmap.height, sectionId = sectionId, createdAt = System.currentTimeMillis(),
            )
        )
        bitmap.recycle()
        onLocalChange()
        true
    }

    /** Depois de subir: o iPad é o dono, a cópia daqui sai. */
    suspend fun markSent(item: ShareItem) {
        imageFile(item)?.delete()
        dao.delete(item)
    }

    private fun decodeScaled(uri: Uri): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val side = max(info.size.width, info.size.height)
            if (side > MAX_SIDE) {
                val k = MAX_SIDE.toFloat() / side
                decoder.setTargetSize((info.size.width * k).roundToInt(), (info.size.height * k).roundToInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // para poder comprimir
        }
    }.getOrNull()

    private fun newId() = UUID.randomUUID().toString().uppercase()

    private companion object {
        const val MAX_SIDE = 2048
        const val JPEG_QUALITY = 85
    }
}
