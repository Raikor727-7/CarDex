package com.example.cargo.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object DeviceLocation {
    fun hasFinePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun getFreshLocation(context: Context): android.location.Location {
        val fine = hasFinePermission(context)
        val coarse =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        check(fine || coarse) { "Permita o acesso à localização para registrar um veículo abandonado." }
        val client = LocationServices.getFusedLocationProviderClient(context)
        val priority = if (fine) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY
        val location = client.getCurrentLocation(priority, CancellationTokenSource().token).await()
            ?: error("Não foi possível obter sua localização. Ative a localização do aparelho e tente novamente.")
        val age = System.currentTimeMillis() - location.time
        require(kotlin.math.abs(age) <= 120_000L) { "A localização recebida está desatualizada. Tente novamente." }
        val maxAccuracyMeters = if (fine) 150f else 3_000f
        require(location.accuracy <= maxAccuracyMeters) {
            "A precisão da localização está baixa (${location.accuracy.toInt()} m). Tente novamente em local aberto."
        }
        return location
    }

    /** Arredonda coordenadas antes de armazená-las/publicá-las; nunca envia o ponto GPS exato ao mapa. */
    fun publicCoordinate(value: Double, decimalPlaces: Int = 3): Double {
        val factor = if (decimalPlaces >= 3) 1_000.0 else 100.0
        return kotlin.math.round(value * factor) / factor
    }

    @Suppress("DEPRECATION")
    suspend fun locality(context: Context, latitude: Double, longitude: Double): String = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext "Área aproximada"
        runCatching {
            val geocoder = Geocoder(context, Locale("pt", "BR"))
            val result = if (Build.VERSION.SDK_INT >= 33) {
                // A chamada síncrona permanece em IO para ser compatível com aparelhos antigos.
                geocoder.getFromLocation(latitude, longitude, 1)
            } else {
                geocoder.getFromLocation(latitude, longitude, 1)
            }
            val address = result?.firstOrNull()
            listOfNotNull(address?.subLocality, address?.locality, address?.subAdminArea, address?.adminArea)
                .distinct().take(2).joinToString(" - ").ifBlank { "Área aproximada" }
        }.getOrDefault("Área aproximada")
    }
}
