package com.tatarana.justpencilit.ui.shelf

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import com.tatarana.justpencilit.data.ShelfRepository
import com.tatarana.justpencilit.data.SnapshotPage
import com.tatarana.justpencilit.ui.theme.Ink
import com.tatarana.justpencilit.ui.theme.Paper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private sealed interface Loaded {
    data object Loading : Loaded
    data object Offline : Loaded
    data class Ready(val bitmap: ImageBitmap) : Loaded
}

/**
 * A imagem de uma página, carregada do celular ou baixada do relay. Mantém a
 * proporção da página enquanto carrega, para a grade não pular.
 *
 * [maxSide] limita a decodificação: miniaturas não precisam da página inteira
 * na memória.
 */
@Composable
fun PageImage(page: SnapshotPage, shelf: ShelfRepository, maxSide: Int, modifier: Modifier = Modifier) {
    var state by remember(page.imageFileName, maxSide) { mutableStateOf<Loaded>(Loaded.Loading) }
    LaunchedEffect(page.imageFileName, maxSide) {
        val bitmap = withContext(Dispatchers.IO) { shelf.image(page)?.let { decode(it, maxSide) } }
        state = if (bitmap != null) Loaded.Ready(bitmap) else Loaded.Offline
    }
    val ratio = if (page.width > 0 && page.height > 0) page.width.toFloat() / page.height else 0.75f

    Box(
        modifier
            .aspectRatio(ratio)
            .background(Paper),
        contentAlignment = Alignment.Center,
    ) {
        when (val s = state) {
            Loaded.Loading -> CircularProgressIndicator(color = Ink.copy(alpha = 0.4f))
            Loaded.Offline -> Text(
                "Sem conexão pra baixar esta página",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = Ink.copy(alpha = 0.6f),
            )
            is Loaded.Ready -> Image(
                bitmap = s.bitmap,
                contentDescription = page.text?.take(200) ?: "Página",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun decode(file: File, maxSide: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
}
