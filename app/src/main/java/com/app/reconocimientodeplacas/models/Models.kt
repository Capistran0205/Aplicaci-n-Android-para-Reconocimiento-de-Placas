package com.app.reconocimientodeplacas.models
// Clase para PlateResult
data class PlateResult(
    val plateText: String,
    val confidence: Float,
    val boundingBox: BoundingBox,
    val rawTexts: List<String>
)