package com.tatarana.justpencilit.data

import androidx.compose.ui.graphics.Color

/**
 * Mesma paleta do iPad (NotebookColor.swift), com os MESMOS valores crus
 * ("red", "blue"…) — é esse texto que viaja na sincronização, então os dois
 * lados precisam concordar exatamente.
 */
enum class NotebookColor(val raw: String, val label: String, argb: Long) {
    RED("red", "Vermelho", 0xFFCC3D3D),
    ORANGE("orange", "Laranja", 0xFFE07D21),
    YELLOW("yellow", "Amarelo", 0xFFD6AB21),
    GREEN("green", "Verde", 0xFF339452),
    TEAL("teal", "Azul-petróleo", 0xFF268C8C),
    BLUE("blue", "Azul", 0xFF3873D4),
    PURPLE("purple", "Roxo", 0xFF8559C7),
    PINK("pink", "Rosa", 0xFFD4598C),
    GRAPHITE("graphite", "Grafite", 0xFF5C636E);

    val color: Color = Color(argb)

    companion object {
        /** Igual ao `forOrder` do iPad: variedade automática pela ordem de criação. */
        fun forOrder(order: Int): NotebookColor {
            val n = entries.size
            return entries[((order % n) + n) % n]
        }

        fun fromRaw(raw: String?): NotebookColor = entries.firstOrNull { it.raw == raw } ?: BLUE
    }
}
