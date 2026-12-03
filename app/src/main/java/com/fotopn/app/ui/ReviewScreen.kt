package com.fotopn.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fotopn.app.data.AppData
import com.fotopn.app.data.Photo
import com.fotopn.app.data.PhotoStatus
import com.fotopn.app.data.pad3

@Composable
fun ReviewScreen(vm: AppViewModel, data: AppData, online: Boolean) {
    val pn = vm.pn
    val locals = data.photos.filter { it.pn == pn && it.status == PhotoStatus.LOCAL }.sortedBy { it.seq }
    val viewer = vm.viewerId?.let { id -> data.photos.firstOrNull { it.id == id } }
    val n = locals.size

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            BackHeader(
                "Revisar · $pn",
                "$n ${if (n == 1) "foto" else "fotos"} sin guardar · ${if (online) "en línea" else "sin conexión"}",
            ) { vm.go(Screen.HOME) }

            if (locals.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No hay fotos sin guardar.", style = body(15f), color = C.N700)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(locals, key = { it.id }) { p ->
                        Column(
                            Modifier.clickable { vm.viewerId = p.id },
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).border(1.dp, C.Divider)) {
                                PhotoThumb(p, Modifier.fillMaxSize())
                                Text(
                                    "#${pad3(p.seq)}",
                                    style = heading(15).copy(fontFeatureSettings = "tnum"),
                                    color = C.Bg,
                                    modifier = Modifier.background(C.Accent900).padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            Text(p.fileName, style = body(12f, tabular = true), color = C.N800)
                        }
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .background(C.Bg)
                    .drawBehind { drawLine(C.Divider, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
                    .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FButton(onClick = { vm.openCamera() }, modifier = Modifier.weight(1f).height(58.dp)) { Text("Tomar más") }
                FButton(
                    onClick = { vm.saveAll() },
                    modifier = Modifier.weight(1.6f).height(58.dp),
                    primary = true,
                    blueprint = true,
                    enabled = locals.isNotEmpty(),
                ) { Text("Guardar en OneDrive") }
            }
        }

        if (viewer != null) Viewer(vm, viewer)
    }
}

@Composable
private fun Viewer(vm: AppViewModel, p: Photo) {
    Column(Modifier.fillMaxSize().background(C.ViewerBg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconBox(Icons.Close, "Cerrar", { vm.viewerId = null }, tint = C.OnDark)
            Column(Modifier.weight(1f)) {
                Text("#${pad3(p.seq)}", style = heading(22), color = C.OnDark)
                Text(p.fileName, style = body(12.5f, tabular = true), color = C.N400)
            }
        }
        PhotoThumb(
            p,
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            contentScale = ContentScale.Fit,
            background = Color.Black,
        )
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FButton(onClick = { vm.deletePhoto(p.id) }, modifier = Modifier.weight(1f).height(58.dp), dark = true) {
                Icon(Icons.Trash, contentDescription = null, modifier = Modifier.size(20.dp))
                Text("Eliminar")
            }
            FButton(onClick = { vm.openCamera(retake = p.id) }, modifier = Modifier.weight(1f).height(58.dp), primary = true) {
                Icon(Icons.Retake, contentDescription = null, modifier = Modifier.size(20.dp))
                Text("Retomar")
            }
        }
        Text(
            "Al eliminar, las fotos sin guardar se renumeran para no dejar huecos.",
            style = body(12.5f),
            color = C.N500,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        )
    }
}
