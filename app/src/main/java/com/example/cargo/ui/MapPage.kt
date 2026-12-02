package com.example.cargo.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Centro inicial (região metropolitana do Recife) enquanto não há relatos.
private const val DEFAULT_LAT = -8.05
private const val DEFAULT_LON = -34.9

@Composable
fun MapPage(modifier: Modifier = Modifier, viewModel: MainViewModel) {
    val reports = viewModel.abandonedReports
    val currentUid = viewModel.user?.uid.orEmpty()
    val loading = viewModel.mapLoading
    val errorMessage = viewModel.mapError
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")) }
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Mapa de abandonados", style = MaterialTheme.typography.headlineMedium)
            TextButton(onClick = { viewModel.refreshReports() }, enabled = !loading) { Text("Atualizar") }
        }
        Text(
            "Relatos colaborativos de possíveis veículos abandonados. Os marcadores usam localização aproximada; não são denúncias oficiais.",
            style = MaterialTheme.typography.bodySmall
        )
        if (loading) Text("Carregando relatos…")
        errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        val cameraPositionState = rememberCameraPositionState {
            position = CameraPosition.fromLatLngZoom(LatLng(DEFAULT_LAT, DEFAULT_LON), 10f)
        }
        // Quando os relatos chegam, leva a câmera para o centro deles.
        LaunchedEffect(reports) {
            if (reports.isNotEmpty()) {
                val lat = reports.map { it.latitude }.average()
                val lon = reports.map { it.longitude }.average()
                cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), 12f))
            }
        }
        GoogleMap(
            modifier = Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(12.dp)),
            cameraPositionState = cameraPositionState
        ) {
            reports.forEach { report ->
                key(report.id) {
                    Marker(
                        state = rememberMarkerState(position = LatLng(report.latitude, report.longitude)),
                        title = report.carName
                            ?: report.brandId?.replace('-', ' ')?.replaceFirstChar { it.uppercase() }
                            ?: "Veículo não identificado",
                        snippet = "${report.locality} - ${report.description}"
                    )
                }
            }
        }
        if (reports.isEmpty() && !loading) {
            Text("Nenhum relato ativo encontrado. Seja o primeiro a registrar um possível abandono.")
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { Text("Relatos ativos no mapa", style = MaterialTheme.typography.titleLarge) }
            items(reports, key = { it.id }) { report ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val bitmap = remember(report.thumbnailJpegBase64) {
                            report.thumbnailJpegBase64?.let { encoded ->
                                runCatching {
                                    val bytes = Base64.decode(encoded, Base64.DEFAULT)
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                }.getOrNull()
                            }
                        }
                        if (bitmap != null) {
                            Image(
                                bitmap,
                                contentDescription = "Miniatura do veículo relatado",
                                modifier = Modifier.height(78.dp).weight(0.35f).clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Column(Modifier.weight(0.65f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                report.carName ?: report.brandId?.replace('-', ' ')?.replaceFirstChar { it.uppercase() }
                                    ?: "Veículo não identificado",
                                fontWeight = FontWeight.Bold
                            )
                            Text(report.description, style = MaterialTheme.typography.bodySmall)
                            Text(report.locality, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Por @${report.username} · ${dateFormat.format(Date(report.createdAt))}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Relato comunitário não verificado",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            if (report.userId == currentUid) {
                                TextButton(onClick = {
                                    viewModel.markResolved(report.id)
                                }) { Text("Marcar como resolvido") }
                            }
                        }
                    }
                }
            }
        }
    }
}
