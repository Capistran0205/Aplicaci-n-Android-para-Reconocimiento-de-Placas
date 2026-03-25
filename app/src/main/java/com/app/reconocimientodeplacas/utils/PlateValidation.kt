package com.app.reconocimientodeplacas.utils

import java.util.regex.Pattern

/**
 * Toda la lógica de validación y corrección de placas.
 * Equivalente al código Python de correct_plate_format + regex.
 */
object PlateValidator {

    // Patrones de placa
    private val PATTERN_1 = Pattern.compile("^[A-Z]{3}-\\d{3}-[A-Z]\$")   // XXX-000-X
    private val PATTERN_2 = Pattern.compile("^[A-Z]-\\d{3}-[A-Z]{3}\$")   // X-000-XXX
    private val UNIVERSE  = Pattern.compile(
        "^([A-Z]{3}-\\d{3}-[A-Z]|[A-Z]-\\d{3}-[A-Z]{3})\$"
    )

    // Mapeos de caracteres similares
    private val NUM_TO_ALPHA = mapOf(
        '0' to 'O', '1' to 'I', '5' to 'S', '8' to 'B'
    )
    private val ALPHA_TO_NUM = mapOf(
        'O' to '0', 'I' to '1', 'Z' to '2', 'S' to '5', 'B' to '8'
    )

    fun isValid(text: String): Boolean = UNIVERSE.matcher(text).matches()

    /**
     * Intenta corregir un texto OCR al formato de placa correcto.
     * Retorna la placa corregida o null si no es posible.
     */
    fun correct(ocrText: String): String? {
        // Limpiar: mayúsculas, sin espacios, sin guiones
        val clean = ocrText.uppercase().trim()
            .replace("-", "")
            .replace(" ", "")
            .replace(".", "")

        if (clean.length != 7) return null

        val ch1 = clean[1]

        // Detectar formato por posición 1
        val (formato, letterPos, digitPos) = when {
            ch1.isLetter() || NUM_TO_ALPHA.containsKey(ch1) ->
                Triple(1, setOf(0, 1, 2, 6), setOf(3, 4, 5))
            ch1.isDigit() || ALPHA_TO_NUM.containsKey(ch1) ->
                Triple(2, setOf(0, 4, 5, 6), setOf(1, 2, 3))
            else -> return null
        }

        val corrected = StringBuilder()

        for ((i, ch) in clean.withIndex()) {
            when {
                i in letterPos -> when {
                    ch.isDigit() && NUM_TO_ALPHA.containsKey(ch) ->
                        corrected.append(NUM_TO_ALPHA[ch])
                    ch.isLetter() -> corrected.append(ch)
                    else -> return null
                }
                i in digitPos -> when {
                    ch.isLetter() && ALPHA_TO_NUM.containsKey(ch) ->
                        corrected.append(ALPHA_TO_NUM[ch])
                    ch.isDigit() -> corrected.append(ch)
                    else -> return null
                }
            }
        }

        if (corrected.length != 7) return null

        // Reconstruir con guiones
        return if (formato == 1) {
            "${corrected.substring(0, 3)}-${corrected.substring(3, 6)}-${corrected[6]}"
        } else {
            "${corrected[0]}-${corrected.substring(1, 4)}-${corrected.substring(4)}"
        }
    }

    /**
     * Dado una lista de textos detectados por ML Kit,
     * busca y retorna la primera placa válida encontrada.
     */
    fun findPlateInTexts(texts: List<String>): String? {
        for (raw in texts) {
            // Intentar el texto completo primero
            val candidate = correct(raw)
            if (candidate != null && isValid(candidate)) return candidate

            // Intentar substrings de 7 chars si el texto es más largo
            val clean = raw.uppercase().replace("-", "").replace(" ", "")
            if (clean.length > 7) {
                for (start in 0..clean.length - 7) {
                    val sub = clean.substring(start, start + 7)
                    val subCandidate = correct(sub)
                    if (subCandidate != null && isValid(subCandidate)) return subCandidate
                }
            }
        }
        return null
    }
}