package com.example.cargo.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.cargo.model.Capture
import com.example.cargo.util.AiConsent
import com.example.cargo.util.loadPhoto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun CardexPage(modifier: Modifier = Modifier, viewModel: MainViewModel) {
    val catalog = viewModel.cars
    val discoveredCarIds = viewModel.discoveredIds
    val localCaptures = viewModel.localCaptures
    val discovered = discoveredCarIds + localCaptures.mapNotNull { it.carId }
    val unknownRecords = localCaptures.filter { it.carId == null }
    val knownIds = catalog.map { it.id }.toSet()
    val foundCount = discovered.intersect(knownIds).size
    // Modelos já descobertos vêm primeiro; dentro de cada grupo vale a ordem do catálogo.
    val sortedCatalog = catalog.sortedByDescending { it.id in discovered }
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uid = viewModel.user?.uid.orEmpty()
    var reanalyzingId by remember { mutableStateOf<Long?>(null) }
    var reanalysisMessage by remember { mutableStateOf<String?>(null) }
    var pendingConsent by remember { mutableStateOf<Capture?>(null) }

    fun runReanalysis(record: Capture) {
        scope.launch {
            reanalyzingId = record.id
            reanalysisMessage = null
            reanalysisMessage = try {
                viewModel.reanalyze(record)
            } catch (e: Exception) {
                "Não foi possível reanalisar: ${e.localizedMessage ?: "verifique o Firebase AI Logic"}"
            }
            reanalyzingId = null
        }
    }

    fun startReanalysis(record: Capture) {
        if (!AiConsent.has(context, uid)) {
            pendingConsent = record
            return
        }
        runReanalysis(record)
    }

    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("Minha coleção", style = MaterialTheme.typography.headlineMedium)
        if (catalog.isEmpty()) {
            Text("Nenhum carro no catálogo ainda. Os modelos aparecem aqui assim que forem publicados.")
        }
        Text("$foundCount / ${catalog.size} modelos descobertos")
        LinearProgressIndicator(
            progress = { if (catalog.isEmpty()) 0f else foundCount / catalog.size.toFloat() },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
        reanalysisMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 4.dp))
        }

        LazyVerticalGrid(
            modifier = Modifier.weight(1f),
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(sortedCatalog, key = { it.id }) { model ->
                val record = localCaptures.firstOrNull { it.carId == model.id }
                val found = model.id in discovered
                Card(
                    Modifier.fillMaxWidth().height(170.dp).then(
                        if (found) Modifier.border(2.dp, model.rarity.color, RoundedCornerShape(12.dp)) else Modifier
                    )
                ) {
                    Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            val image = remember(record?.photoPath) { record?.let { loadPhoto(it.photoPath) } }
                            if (image != null) {
                                Image(
                                    image,
                                    contentDescription = model.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                                )
                            } else {
                                Text(if (found) "✓" else "?", style = MaterialTheme.typography.displayMedium)
                            }
                        }
                        Text(if (found) model.name else "???", fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(
                            if (found) "${model.rarity.label} · ${model.points} pts" else "Não descoberto",
                            color = if (found) model.rarity.color else Color.Gray,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            if (unknownRecords.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "Veículos ainda não identificados neste aparelho",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    Text(
                        "Se o modelo já entrou no catálogo, toque em Reanalisar para tentar de novo com a foto salva.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                items(unknownRecords, key = { "unknown-${it.id}" }) { record ->
                    Card(Modifier.fillMaxWidth().height(215.dp)) {
                        Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val image = remember(record.photoPath) { loadPhoto(record.photoPath) }
                            if (image != null) {
                                Image(
                                    image,
                                    contentDescription = "Veículo não identificado",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp))
                                )
                            } else {
                                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                    Text("?", style = MaterialTheme.typography.displayMedium)
                                }
                            }
                            Text(
                                record.description.ifBlank {
                                    "Veículo não identificado"
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                dateFormat.format(Date(record.capturedAt)),
                                style = MaterialTheme.typography.labelSmall
                            )
                            TextButton(
                                onClick = { startReanalysis(record) },
                                enabled = reanalyzingId == null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (reanalyzingId == record.id) "Analisando…" else "Reanalisar")
                            }
                        }
                    }
                }
            }
        }
    }

    pendingConsent?.let { record ->
        AlertDialog(
            onDismissRequest = { pendingConsent = null },
            title = { Text("Enviar foto para análise por IA?") },
            text = {
                Text(
                    "A fotografia será enviada ao serviço Gemini do Google para tentar identificar o veículo. No nível gratuito, o conteúdo enviado pode ser usado para melhorar os produtos Google. A IA pode errar."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    AiConsent.grant(context, uid)
                    pendingConsent = null
                    runReanalysis(record)
                }) { Text("Concordo e analisar") }
            },
            dismissButton = { TextButton(onClick = { pendingConsent = null }) { Text("Agora não") } }
        )
    }
}
