package com.example.cargo.model

enum class ReportStatus { REPORTED, RESOLVED }

data class AbandonedReport(
    val id: String,
    val userId: String,
    val username: String,
    val brandId: String?,
    val carId: String?,
    val carName: String?,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    val locality: String,
    val createdAt: Long,
    val status: ReportStatus,
    val thumbnailJpegBase64: String?
)
