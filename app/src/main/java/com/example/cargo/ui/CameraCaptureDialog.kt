package com.example.cargo.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.util.UUID

@Composable
fun CameraCaptureDialog(onPhotoCaptured: (File) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var zoom by remember { mutableStateOf(0f) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        permissionDenied = !granted
    }

    val latestCameraProvider by rememberUpdatedState(cameraProvider)
    DisposableEffect(lifecycleOwner) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
        onDispose { latestCameraProvider?.unbindAll() }
    }

    if (!hasPermission) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Permissão da câmera") },
            text = {
                Text(
                    if (permissionDenied) "A câmera é necessária para registrar uma fotografia feita agora. Habilite a permissão nas configurações do Android." else "O CarDex precisa acessar a câmera para fotografar o veículo."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                }) { Text("Permitir câmera") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Voltar") } }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fotografar veículo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(340.dp),
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            startCamera(
                                ctx,
                                lifecycleOwner,
                                this,
                                onReady = { provider, capture, boundCamera ->
                                    cameraProvider = provider
                                    imageCapture = capture
                                    camera = boundCamera
                                },
                                onError = { cameraError = it }
                            )
                        }
                    }
                )
                Text("Zoom: use o controle abaixo em vez de se aproximar do carro.", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = zoom,
                    onValueChange = {
                        zoom = it
                        camera?.cameraControl?.setLinearZoom(it)
                    },
                    valueRange = 0f..1f,
                    enabled = camera != null
                )
                cameraError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text(
                    "Fotografe de um local seguro (calçada). Nunca entre na rua nem se aproxime de carro em movimento. Não há seleção de imagens da galeria neste fluxo.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(
                enabled = imageCapture != null && !capturing,
                onClick = {
                    val capture = imageCapture ?: return@Button
                    val file =
                        File(context.filesDir, "cardex_capture_${System.currentTimeMillis()}_${UUID.randomUUID()}.jpg")
                    val options = ImageCapture.OutputFileOptions.Builder(file).build()
                    capturing = true
                    capture.takePicture(
                        options,
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                capturing = false
                                onPhotoCaptured(file)
                            }
                            override fun onError(exception: ImageCaptureException) {
                                capturing = false
                                cameraError = "Falha ao capturar a fotografia: ${exception.message}"
                                file.delete()
                            }
                        }
                    )
                }
            ) {
                if (capturing) CircularProgressIndicator() else Text("Capturar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

private fun startCamera(
    context: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    onReady: (ProcessCameraProvider, ImageCapture, Camera) -> Unit,
    onError: (String) -> Unit
) {
    val future = ProcessCameraProvider.getInstance(context)
    future.addListener({
        runCatching {
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setTargetRotation(previewView.display?.rotation ?: Surface.ROTATION_0)
                .build()
            provider.unbindAll()
            val boundCamera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
            onReady(provider, capture, boundCamera)
        }.onFailure { onError("Não foi possível iniciar a câmera: ${it.localizedMessage}") }
    }, ContextCompat.getMainExecutor(context))
}
