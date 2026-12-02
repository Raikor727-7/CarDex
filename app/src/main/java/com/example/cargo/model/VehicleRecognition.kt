package com.example.cargo.model

enum class RecognitionStatus { IDENTIFIED, BRAND_ONLY, UNKNOWN_VEHICLE, NOT_A_VEHICLE, BAD_PHOTO, NEEDS_REVIEW, MANUAL }
enum class RecognitionConfidence { LOW, MEDIUM, HIGH }
enum class AbandonmentLook { LIKELY, UNCLEAR, UNLIKELY }

data class VehicleRecognition(
    val isVehicle: Boolean,
    val brandId: String? = null,
    val carId: String? = null,
    val status: RecognitionStatus,
    val confidence: RecognitionConfidence,
    val explanation: String = "",
    val guessModel: String? = null,
    val abandonmentLook: AbandonmentLook? = null,
    val abandonmentNotes: String = ""
)
