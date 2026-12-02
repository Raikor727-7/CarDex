package com.example.cargo.db.local

import android.content.Context
import com.example.cargo.model.Capture
import com.example.cargo.model.RecognitionStatus
import java.io.File
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

// Fotos completas e histórico visual ficam só no aparelho (um diretório por usuário).
class LocalDatabase(context: Context, userId: String) {

    private val userDir = File(
        context.filesDir,
        "usuarios/${userId.replace(Regex("[^A-Za-z0-9_-]"), "_")}"
    ).apply { mkdirs() }

    private val photosDir = File(userDir, "fotos").apply { mkdirs() }

    private val file = File(userDir, "registros.json")

    fun load(): List<Capture> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                if (o.optString("tipo", "CARRO") == "ABANDONADO") return@mapNotNull null
                Capture(
                    id = o.getLong("id"),
                    description = o.optString("description", o.optString("descricao", "")),
                    photoPath = o.optString("photoPath", o.optString("fotoPath", "")),
                    points = o.optInt("points", o.optInt("pontos", 0)),
                    capturedAt = o.optLong("capturedAt", o.optLong("dataMillis", o.optLong("id", 0L))),
                    carId = o.optString("carId", "").takeIf { it.isNotBlank() },
                    brandId = o.optString("brandId", "").takeIf { it.isNotBlank() },
                    identificationStatus = runCatching {
                        RecognitionStatus.valueOf(o.optString("identificationStatus", "IDENTIFIED"))
                    }.getOrDefault(RecognitionStatus.IDENTIFIED),
                    captureId = o.optString("captureId", "").takeIf { it.isNotBlank() }
                )
            }
        }.getOrElse { emptyList() }
    }

    fun save(list: List<Capture>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("description", c.description)
                    put("photoPath", c.photoPath)
                    put("points", c.points)
                    put("capturedAt", c.capturedAt)
                    if (c.carId != null) put("carId", c.carId)
                    if (c.brandId != null) put("brandId", c.brandId)
                    put("identificationStatus", c.identificationStatus.name)
                    if (c.captureId != null) put("captureId", c.captureId)
                }
            )
        }
        file.writeText(arr.toString())
    }

    fun importPhoto(origin: File): String {
        val target = File(photosDir, "${System.currentTimeMillis()}_${UUID.randomUUID()}.jpg")
        origin.inputStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        return target.absolutePath
    }
}
