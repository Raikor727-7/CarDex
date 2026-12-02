package com.example.cargo.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.cargo.db.fb.readableError
import com.example.cargo.model.AbandonmentLook
import com.example.cargo.model.Car
import com.example.cargo.model.RecognitionConfidence
import com.example.cargo.model.RecognitionStatus
import com.example.cargo.model.VehicleRecognition
import com.example.cargo.util.decodePreview
import com.google.firebase.auth.FirebaseAuth
import java.io.File
import kotlinx.coroutines.launch

private enum class CaptureMode { CAR, ABANDONED }

@Composable
private fun ModeButton(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun CapturePage(modifier: Modifier = Modifier, viewModel: MainViewModel) {
    val pointsTotal = viewModel.user?.points ?: 0
    val catalog = viewModel.cars
    val loading = viewModel.initialLoading
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(CaptureMode.CAR) }
    var showCamera by remember { mutableStateOf(false) }
    var photoFile by remember { mutableStateOf<File?>(null) }
    var recognition by remember { mutableStateOf<VehicleRecognition?>(null) }
    var selectedModel by remember { mutableStateOf<Car?>(null) }
    var description by remember { mutableStateOf("") }
    var suggestionBrand by remember { mutableStateOf("") }
    var suggestionModel by remember { mutableStateOf("") }
    var suggestionSent by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var showAiConsent by remember { mutableStateOf(false) }
    var showAbandonedConsent by remember { mutableStateOf(false) }
    var showManualCatalog by remember { mutableStateOf(false) }
    var pendingAbandonedSave by remember { mutableStateOf(false) }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val preferences = remember { context.getSharedPreferences("cardex_privacy", 0) }
    val consentKey = "gemini_photo_consent_${FirebaseAuth.getInstance().currentUser?.uid.orEmpty()}"
    var aiConsent by remember(consentKey) { mutableStateOf(preferences.getBoolean(consentKey, false)) }
    val latestPhotoFile by rememberUpdatedState(photoFile)

    DisposableEffect(Unit) {
        onDispose { latestPhotoFile?.delete() }
    }

    fun discardCurrentPhoto() {
        photoFile?.delete()
        photoFile = null
        recognition = null
        selectedModel = null
        suggestionBrand = ""
        suggestionModel = ""
        suggestionSent = false
    }

    fun runRecognition(file: File) {
        scope.launch {
            isBusy = true
            error = null
            recognition = null
            try {
                recognition = viewModel.recognize(file, mode == CaptureMode.ABANDONED)
                val result = recognition
                selectedModel = result?.carId?.let { id -> catalog.firstOrNull { it.id == id } }
                suggestionBrand = result?.brandId.orEmpty()
                suggestionModel = if (selectedModel == null) result?.guessModel.orEmpty() else ""
            } catch (e: Exception) {
                error = "IA indisponível: ${e.localizedMessage ?: "verifique o Firebase AI Logic"}"
            } finally {
                isBusy = false
            }
        }
    }

    fun startRecognition() {
        val file = photoFile ?: return
        if (!aiConsent) {
            showAiConsent = true
            return
        }
        runRecognition(file)
    }

    val locationLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            hasLocationPermission =
                result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (hasLocationPermission && pendingAbandonedSave) {
                val file = photoFile
                if (file != null) {
                    scope.launch {
                        isBusy = true
                        error = null
                        try {
                            viewModel.submitAbandoned(file, description.trim(), selectedModel, recognition?.brandId)
                            message = "Relato enviado ao mapa."
                            photoFile = null
                            recognition = null
                            description = ""
                            selectedModel = null
                        } catch (e: Exception) {
                            error = readableError(e)
                        } finally {
                            isBusy = false
                            pendingAbandonedSave = false
                        }
                    }
                }
            } else if (pendingAbandonedSave) {
                error = "Sem localização não dá para colocar o relato no mapa."
                pendingAbandonedSave = false
            }
        }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (photoFile == null) Arrangement.Center else Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "$pointsTotal",
            fontSize = 56.sp,
            fontWeight = FontWeight.ExtraBold,
            fontStyle = FontStyle.Italic
        )
        Text("Pontos", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ModeButton("Carro", mode == CaptureMode.CAR) {
                if (mode != CaptureMode.CAR) discardCurrentPhoto()
                mode = CaptureMode.CAR
                error = null
                message = null
            }
            ModeButton("Abandonado", mode == CaptureMode.ABANDONED) {
                if (mode != CaptureMode.ABANDONED) discardCurrentPhoto()
                mode = CaptureMode.ABANDONED
                error = null
                message = null
            }
        }
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = { showCamera = true },
            enabled = !loading && !isBusy,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5E8C84), contentColor = Color.Black),
            modifier = Modifier.width(220.dp).height(48.dp)
        ) {
            Text(if (photoFile == null) "Tirar Foto" else "Tirar outra", fontWeight = FontWeight.ExtraBold)
        }
        Text(
            if (mode == CaptureMode.CAR) {
                "Carro inteiro, de perto, de lado ou em diagonal."
            } else {
                "Carro inteiro e com sinais de abandono."
            },
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "Fotografe da calçada. Nunca entre na rua.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.tertiary
        )

        photoFile?.let { file ->
            val bitmap = remember(file.absolutePath) { decodePreview(file, 1280) }
            if (bitmap != null) {
                Image(
                    bitmap.asImageBitmap(),
                    contentDescription = "Fotografia capturada",
                    modifier = Modifier.fillMaxWidth().height(190.dp)
                )
            }
            if (mode == CaptureMode.CAR) {
                Button(
                    onClick = ::startRecognition,
                    enabled = !isBusy && !loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Identificar")
                }
                recognition?.let { result ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (result.explanation.isNotBlank()) Text(result.explanation)
                            selectedModel?.let {
                                Text(it.name, style = MaterialTheme.typography.titleMedium)
                                val alreadyHave = it.id in viewModel.discoveredIds ||
                                    viewModel.localCaptures.any { c -> c.carId == it.id }
                                if (alreadyHave) {
                                    Text("Você já tem este modelo: sem pontos.")
                                }
                            }
                            when {
                                result.status == RecognitionStatus.NOT_A_VEHICLE -> Text(
                                    "Foto recusada: não parece um veículo real (nada de tela ou impressão).",
                                    color = MaterialTheme.colorScheme.error
                                )
                                result.status == RecognitionStatus.BAD_PHOTO -> Text(
                                    "Foto recusada: carro inteiro, de perto, de lado ou em diagonal.",
                                    color = MaterialTheme.colorScheme.error
                                )
                                selectedModel != null -> Button(
                                    onClick = {
                                        val chosen = selectedModel
                                        scope.launch {
                                            isBusy = true
                                            try {
                                                val chosenStatus = if (recognition?.status ==
                                                    RecognitionStatus.MANUAL
                                                ) {
                                                    RecognitionStatus.MANUAL
                                                } else {
                                                    RecognitionStatus.IDENTIFIED
                                                }
                                                val points = viewModel.saveDiscovery(
                                                    file,
                                                    chosen,
                                                    chosen?.brandId ?: result.brandId,
                                                    chosenStatus
                                                )
                                                message = if (points > 0) {
                                                    "${chosen?.name}: +$points pontos."
                                                } else {
                                                    "${chosen?.name} já está na coleção: sem pontos."
                                                }
                                                photoFile = null
                                                recognition = null
                                                selectedModel = null
                                            } catch (e: Exception) {
                                                error =
                                                    e.localizedMessage ?: "Não foi possível salvar a descoberta."
                                            } finally {
                                                isBusy = false
                                            }
                                        }
                                    },
                                    enabled = !isBusy
                                ) { Text("Confirmar") }
                                else -> Button(
                                    onClick = {
                                        scope.launch {
                                            isBusy = true
                                            try {
                                                viewModel.saveDiscovery(
                                                    file,
                                                    null,
                                                    result.brandId,
                                                    result.status
                                                )
                                                message =
                                                    "Salvo como desconhecido, sem pontos. Use Reanalisar na Coleção quando o modelo entrar no catálogo."
                                                photoFile = null
                                                recognition = null
                                            } catch (e: Exception) {
                                                error =
                                                    e.localizedMessage ?: "Não foi possível salvar."
                                            } finally {
                                                isBusy = false
                                            }
                                        }
                                    },
                                    enabled = result.isVehicle && !isBusy
                                ) { Text("Salvar como desconhecido") }
                            }
                        }
                    }
                }
                if (recognition != null && recognition?.isVehicle == true && selectedModel == null) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Modelo fora do catálogo?", style = MaterialTheme.typography.titleSmall)
                            OutlinedTextField(
                                value = suggestionBrand,
                                onValueChange = { suggestionBrand = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Marca") },
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = suggestionModel,
                                onValueChange = { suggestionModel = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Modelo") },
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    val fileToSend = photoFile ?: return@Button
                                    scope.launch {
                                        isBusy = true
                                        error = null
                                        try {
                                            viewModel.submitModelSuggestion(
                                                fileToSend,
                                                suggestionBrand.trim(),
                                                suggestionModel.trim()
                                            )
                                            message = "Sugestão enviada."
                                            suggestionSent = true
                                        } catch (e: Exception) {
                                            error = e.localizedMessage ?: "Não foi possível enviar a sugestão."
                                        } finally {
                                            isBusy = false
                                        }
                                    }
                                },
                                enabled =
                                !isBusy &&
                                    !suggestionSent &&
                                    suggestionBrand.isNotBlank() &&
                                    suggestionModel.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (suggestionSent) "Sugestão enviada" else "Sugerir novo modelo") }
                        }
                    }
                }
            } else {
                if (recognition == null) {
                    Button(
                        onClick = ::startRecognition,
                        enabled = !isBusy && !loading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Analisar foto")
                    }
                } else {
                    val r = recognition
                    if (r != null && r.isVehicle) {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    selectedModel?.name
                                        ?: r.brandId?.replace('-', ' ')?.replaceFirstChar { it.uppercase() }
                                        ?: "Veículo não identificado",
                                    fontWeight = FontWeight.Bold
                                )
                                if (r.abandonmentLook == AbandonmentLook.LIKELY) {
                                    Text("Parece abandonado. ${r.abandonmentNotes}", style = MaterialTheme.typography.bodySmall)
                                } else {
                                    Text(
                                        "Não parece abandonado. Pneus murchos, ferrugem, vidros quebrados ou mato em volta ajudam. ${r.abandonmentNotes}",
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Onde está / o que viu") },
                    placeholder = { Text("Ex.: parado há semanas perto da praça") }
                )
                Button(
                    onClick = { showAbandonedConsent = true },
                    enabled = !isBusy && !loading && description.isNotBlank() && recognition?.isVehicle == true &&
                        recognition?.abandonmentLook == AbandonmentLook.LIKELY,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Enviar relato (+40)") }
                if (recognition?.isVehicle == false) {
                    Text(
                        if (recognition?.status == RecognitionStatus.BAD_PHOTO) {
                            "Foto recusada: carro inteiro, de perto, de lado ou em diagonal. ${recognition?.explanation.orEmpty()}"
                        } else {
                            "Foto recusada: não parece um veículo real."
                        },
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (recognition?.isVehicle == true && selectedModel == null) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Modelo fora do catálogo?", style = MaterialTheme.typography.titleSmall)
                            OutlinedTextField(
                                value = suggestionBrand,
                                onValueChange = { suggestionBrand = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Marca") },
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = suggestionModel,
                                onValueChange = { suggestionModel = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Modelo") },
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    val fileToSend = photoFile ?: return@Button
                                    scope.launch {
                                        isBusy = true
                                        error = null
                                        try {
                                            viewModel.submitModelSuggestion(
                                                fileToSend,
                                                suggestionBrand.trim(),
                                                suggestionModel.trim()
                                            )
                                            suggestionSent = true
                                            message = "Sugestão enviada."
                                        } catch (e: Exception) {
                                            error = e.localizedMessage ?: "Não foi possível enviar a sugestão."
                                        } finally {
                                            isBusy = false
                                        }
                                    }
                                },
                                enabled =
                                !isBusy &&
                                    !suggestionSent &&
                                    suggestionBrand.isNotBlank() &&
                                    suggestionModel.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (suggestionSent) "Sugestão enviada" else "Sugerir novo modelo") }
                        }
                    }
                }
            }
        }

        if (isBusy ||
            loading
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator()
                Text("Processando…")
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.height(12.dp))
    }

    if (showCamera) {
        CameraCaptureDialog(
            onPhotoCaptured = { file ->
                photoFile?.takeIf { it != file }?.delete()
                photoFile = file
                recognition = null
                selectedModel = null
                suggestionModel = ""
                suggestionBrand = ""
                suggestionSent = false
                error = null
                message = null
                showCamera = false
            },
            onDismiss = { showCamera = false }
        )
    }

    if (showAiConsent) {
        AlertDialog(
            onDismissRequest = { showAiConsent = false },
            title = { Text("Enviar foto para análise por IA?") },
            text = {
                Text(
                    "A foto será enviada ao Gemini (Google) para identificar o veículo. No nível gratuito, o Google pode usá-la para melhorar seus produtos. Evite placas e rostos. A IA pode errar."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    aiConsent = true
                    preferences.edit().putBoolean(consentKey, true).apply()
                    showAiConsent = false
                    photoFile?.let(::runRecognition)
                }) { Text("Concordo e analisar") }
            },
            dismissButton = { TextButton(onClick = { showAiConsent = false }) { Text("Agora não") } }
        )
    }

    if (showAbandonedConsent) {
        AlertDialog(
            onDismissRequest = { showAbandonedConsent = false },
            title = { Text("Publicar no mapa?") },
            text = {
                Text(
                    "Uma miniatura da foto, a descrição e a localização aproximada ficarão visíveis para outros usuários do CarDex."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showAbandonedConsent = false
                    val fine =
                        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                            PackageManager.PERMISSION_GRANTED
                    val coarse =
                        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                            PackageManager.PERMISSION_GRANTED
                    if (!fine && !coarse) {
                        pendingAbandonedSave = true
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    } else {
                        val file = photoFile
                        if (file != null) {
                            scope.launch {
                                isBusy = true
                                error = null
                                try {
                                    viewModel.submitAbandoned(
                                        file,
                                        description.trim(),
                                        selectedModel,
                                        recognition?.brandId
                                    )
                                    message = "Relato enviado ao mapa."
                                    photoFile = null
                                    recognition = null
                                    selectedModel = null
                                    description = ""
                                } catch (e: Exception) {
                                    error = readableError(e)
                                } finally {
                                    isBusy = false
                                }
                            }
                        }
                    }
                }) { Text("Concordo e enviar") }
            },
            dismissButton = { TextButton(onClick = { showAbandonedConsent = false }) { Text("Cancelar") } }
        )
    }

    if (showManualCatalog) {
        AlertDialog(
            onDismissRequest = { showManualCatalog = false },
            title = { Text("Escolher modelo") },
            text = {
                LazyColumn(modifier = Modifier.height(360.dp)) {
                    items(catalog) { car ->
                        TextButton(
                            onClick = {
                                selectedModel = car
                                recognition =
                                    VehicleRecognition(
                                        true,
                                        car.brandId,
                                        car.id,
                                        RecognitionStatus.MANUAL,
                                        RecognitionConfidence.MEDIUM,
                                        "Escolha manual do usuário"
                                    )
                                showManualCatalog =
                                    false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(car.name)
                                Text(
                                    "${car.rarity.label} · ${car.points} pontos",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showManualCatalog = false }) { Text("Fechar") } }
        )
    }
}
