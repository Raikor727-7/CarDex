package com.example.cargo.model

data class Capture(
    val id: Long,
    val description: String,
    val photoPath: String,
    val points: Int,
    val capturedAt: Long,
    val carId: String? = null,
    val brandId: String? = null,
    val identificationStatus: RecognitionStatus = RecognitionStatus.IDENTIFIED,
    val captureId: String? = null
)
