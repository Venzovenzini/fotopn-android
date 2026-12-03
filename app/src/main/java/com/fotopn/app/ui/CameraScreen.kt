package com.fotopn.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fotopn.app.data.AppData
import com.fotopn.app.data.PhotoStatus
import com.fotopn.app.data.pad3
import com.fotopn.app.data.remoteName
import com.fotopn.app.data.today
import kotlinx.coroutines.delay

/** Cámara del diseño 1a: número grande sobre el disparador, miniatura de la sesión y botón Listo. */
@Composable
fun CameraScreen(vm: AppViewModel, data: AppData) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val pn = vm.pn
    val retake = vm.retakeId?.let { id -> data.photos.firstOrNull { it.id == id } }
    val locals = data.photos.filter { it.pn == pn && it.status == PhotoStatus.LOCAL }.sortedBy { it.seq }
    val camSeq = retake?.seq ?: ((data.counters[pn] ?: 0) + 1)
    val camName = remoteName(pn, today(), camSeq)

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        asked = true
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val camController = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
        }
    }
    DisposableEffect(hasPermission, lifecycleOwner) {
        if (hasPermission) camController.bindToLifecycle(lifecycleOwner)
        onDispose { camController.unbind() }
    }

    var capturing by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(false) }
    LaunchedEffect(flash) {
        if (flash) {
            delay(110)
            flash = false
        }
    }

    fun capture() {
        if (capturing || !hasPermission) return
        capturing = true
        flash = true
        val file = vm.newPhotoFile()
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        camController.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    capturing = false
                    vm.onCaptured(file)
                }

                override fun onError(exception: ImageCaptureException) {
                    capturing = false
                    file.delete()
                    vm.showToast("No se pudo tomar la foto: ${exception.message ?: "error de cámara"}")
                }
            },
        )
    }

    Box(Modifier.fillMaxSize().background(C.CameraBg)) {
        // Fondo mientras abre la cámara (o si no hay permiso)
        Box(
            Modifier.fillMaxSize().stripes(Color(0xFF191C1F), Color(0xFF131518), 28f),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (hasPermission) "abriendo cámara…" else "visor de cámara (sin permiso de cámara)",
                style = body(13f, androidx.compose.ui.text.font.FontWeight.Medium),
                color = C.N500,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        if (hasPermission) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        controller = camController
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (flash) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.85f)))

        // Barra superior: salir, PN y nombre del archivo
        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent)))
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconBox(
                    Icons.Back, "Salir", { vm.back() },
                    tint = C.OnDark,
                    border = Color.White.copy(alpha = 0.3f),
                    background = Color.Black.copy(alpha = 0.35f),
                )
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        pn,
                        style = heading(20, letterSpacing = 0.02.em),
                        color = Color.White,
                        modifier = Modifier.background(C.Accent).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                    Text(
                        camName,
                        style = body(12.5f, tabular = true),
                        color = Color(0xFFE7E7EA),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (retake != null) {
                Row(
                    Modifier.fillMaxWidth().background(Color(0xEB1D2D3D)).padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Retomando #${pad3(camSeq)}", style = body(14f), color = C.OnDark)
                    Text("Reemplaza la foto anterior", style = body(14f), color = C.Accent300)
                }
            }
        }

        if (!hasPermission && asked) {
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 32.dp).offset(y = 60.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "FotoPN necesita la cámara para tomar las fotos.",
                    style = body(15f),
                    color = C.OnDark,
                    textAlign = TextAlign.Center,
                )
                FButton(
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                    modifier = Modifier.height(52.dp),
                    dark = true,
                    textSize = 16,
                ) { Text("Dar permiso en Ajustes") }
            }
        }

        // Parte inferior: número, miniatura, disparador y Listo
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Black.copy(alpha = 0.85f)))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 24.dp, end = 24.dp, top = 48.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                "#${pad3(camSeq)}",
                style = heading(64, lineHeight = 64.sp).copy(fontFeatureSettings = "tnum"),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Miniatura de la última foto de la sesión → Revisar
                Box(
                    Modifier
                        .size(60.dp)
                        .border(1.dp, Color.White.copy(alpha = 0.6f))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { vm.go(Screen.REVIEW) },
                ) {
                    if (locals.isNotEmpty()) {
                        PhotoThumb(locals.last(), Modifier.fillMaxSize())
                        Text(
                            "${locals.size}",
                            style = heading(14, lineHeight = 24.sp),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 10.dp, y = (-10).dp)
                                .widthIn(min = 24.dp)
                                .height(24.dp)
                                .background(C.Accent)
                                .padding(horizontal = 6.dp),
                        )
                    }
                }

                // Disparador
                val shutterSource = remember { MutableInteractionSource() }
                val pressed by shutterSource.collectIsPressedAsState()
                Box(
                    Modifier
                        .size(88.dp)
                        .border(4.dp, Color.White, CircleShape)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = shutterSource,
                            indication = null,
                            enabled = hasPermission && !capturing,
                        ) { capture() }
                        .padding(10.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val s = if (pressed) 0.88f else 1f
                                scaleX = s
                                scaleY = s
                            }
                            .background(if (capturing) Color.White.copy(alpha = 0.6f) else Color.White, CircleShape),
                    )
                }

                FButton(
                    onClick = { vm.go(Screen.REVIEW) },
                    modifier = Modifier.size(60.dp),
                    dark = true,
                    textSize = 15,
                    contentPadding = 0.dp,
                    horizontalArrangement = Arrangement.Center,
                ) { Text("Listo") }
            }
        }
    }
}
