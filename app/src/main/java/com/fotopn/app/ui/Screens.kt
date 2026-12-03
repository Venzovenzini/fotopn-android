package com.fotopn.app.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.fotopn.app.BuildConfig
import com.fotopn.app.data.AppData
import com.fotopn.app.data.Destination
import com.fotopn.app.data.PN_BAD_CHARS
import com.fotopn.app.data.PN_REGEX
import com.fotopn.app.data.Photo
import com.fotopn.app.data.PhotoStatus
import com.fotopn.app.data.PnGroup
import com.fotopn.app.data.ROOT_FOLDER
import com.fotopn.app.data.folderLabel
import com.fotopn.app.data.friendlyDate
import com.fotopn.app.data.groupsOf
import com.fotopn.app.data.pad3
import com.fotopn.app.data.remoteName
import com.fotopn.app.data.today
import com.fotopn.app.net.AuthManager

private fun Modifier.bottomRule() = drawBehind {
    drawLine(C.Divider, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
}

private fun Modifier.topRule() = drawBehind {
    drawLine(C.Divider, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
}

private val screenInsets = Modifier.fillMaxSize()

@Composable
private fun ScreenColumn(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(screenInsets.windowInsetsPadding(WindowInsets.safeDrawing), content = content)
}

@Composable
private fun SectionTitle(text: String) {
    Text(text.uppercase(), style = heading(13, letterSpacing = 0.08.em), color = C.N700)
}

// ======================= LOGIN =======================

@Composable
fun LoginScreen(vm: AppViewModel, activity: Activity) {
    ScreenColumn {
        Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 28.dp)) {
            Text("FOTOPN", style = heading(20, letterSpacing = 0.02.em))
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterVertically),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Fotos numeradas por Part Number", style = heading(44, lineHeight = 44.sp))
                    Text(
                        "Escribe el PN, toma las fotos y se guardan en tu OneDrive con nombre y consecutivo.",
                        style = body(16f),
                        color = C.N700,
                    )
                }
                Column(Modifier.fillMaxWidth().blueprint()) {
                    Column(Modifier.fillMaxWidth().bottomRule().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Kicker("Archivo")
                        Text(remoteName("PN-10482-B", today(), 13), style = body(16f, FontWeight.Medium, tabular = true))
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Kicker("Carpeta")
                        Text("OneDrive / $ROOT_FOLDER / PN-10482-B", style = body(16f, FontWeight.Medium))
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FButton(
                    onClick = { vm.signIn(activity) },
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                    primary = true,
                    blueprint = true,
                    enabled = !vm.signingIn,
                    textSize = 19,
                ) { Text(if (vm.signingIn) "Conectando…" else "Iniciar sesión con Microsoft") }
                Text(
                    "Cuenta Microsoft de trabajo o personal",
                    style = body(13f),
                    color = C.N700,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!AuthManager.isConfigured) {
                    Text(
                        "Esta compilación no tiene el Client ID de Microsoft. Revisa el README del proyecto.",
                        style = body(13f),
                        color = C.Error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

// ======================= INICIO (CAPTURAR) =======================

@Composable
fun HomeScreen(vm: AppViewModel, data: AppData, online: Boolean, activity: Activity) {
    val pn = vm.pn
    val pnValid = PN_REGEX.matches(pn)
    val bad = pn.isNotEmpty() && PN_BAD_CHARS.containsMatchIn(pn)
    val last = data.counters[pn] ?: 0
    val next = last + 1
    val locals = data.photos.count { it.pn == pn && it.status == PhotoStatus.LOCAL }
    val pending = data.photos.count { it.isPending }
    val groups = remember(data.photos) { groupsOf(data.photos) }

    ScreenColumn {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("FOTOPN", style = heading(20, letterSpacing = 0.02.em))
            Spacer(Modifier.weight(1f))
            IconBox(Icons.User, "Cuenta y destino", { vm.go(Screen.SETTINGS) }, tint = C.N700)
            OnlineChip(online, pending) { vm.retryUploads() }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (data.authProblem) {
                FButton(
                    onClick = { vm.reauthenticate(activity) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    textSize = 16,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("La sesión venció", color = C.Error)
                    Text("Entrar de nuevo →", color = C.Accent700)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker("Part Number", color = C.Text.copy(alpha = 0.7f), size = 12f)
                PnField(pn, vm::onPnChange)
                if (bad) Text("Solo letras, números, guion, punto o guion bajo.", style = body(14f), color = C.Error)
            }

            if (pnValid) {
                val note = when {
                    last > 0 -> "Última foto: #${pad3(last)}. El consecutivo continúa."
                    pn in data.checkedPn -> "PN nuevo: se creará la carpeta."
                    else -> "Sin fotos de este PN en el teléfono."
                }
                val check = when {
                    vm.checkingPn -> "Verificando en OneDrive…"
                    pn in data.checkedPn -> "Verificado en OneDrive."
                    !online -> "Sin conexión: se verificará al subir."
                    else -> null
                }
                Column(Modifier.fillMaxWidth().blueprint()) {
                    Row(
                        Modifier.fillMaxWidth().bottomRule().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Kicker("Siguiente foto")
                        Text("#${pad3(next)}", style = heading(26).copy(fontFeatureSettings = "tnum"), color = C.Accent700)
                    }
                    Column(Modifier.fillMaxWidth().bottomRule().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Kicker("Archivo")
                        Text(remoteName(pn, today(), next), style = body(15f, FontWeight.Medium, tabular = true))
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Kicker("Carpeta")
                        Text(folderLabel(data.destination, pn), style = body(15f, FontWeight.Medium))
                        Text(note, style = body(13f), color = C.N700)
                        if (check != null) Text(check, style = body(13f), color = C.N700)
                    }
                }
            }

            if (pnValid && locals > 0) {
                FButton(
                    onClick = { vm.go(Screen.REVIEW) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    textSize = 16,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("$locals ${if (locals == 1) "foto" else "fotos"} sin guardar")
                    Text("Revisar →", color = C.Accent700)
                }
            }

            FButton(
                onClick = { vm.openCamera() },
                modifier = Modifier.fillMaxWidth().height(64.dp),
                primary = true,
                blueprint = true,
                enabled = pnValid,
                textSize = 20,
            ) {
                Icon(Icons.Camera, contentDescription = null, modifier = Modifier.size(24.dp))
                Text("Abrir cámara")
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Recientes")
                if (groups.isEmpty()) {
                    Text("Todavía no hay fotos. Escribe un PN y abre la cámara.", style = body(14f), color = C.N700)
                }
                groups.take(4).forEach { g ->
                    RecentRow(g, next = (data.counters[g.pn] ?: 0) + 1) { vm.selectPn(g.pn) }
                }
            }
        }
        BottomNav(vm, data)
    }
}

@Composable
private fun PnField(value: String, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val style = heading(28, letterSpacing = 0.02.em)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = style.copy(color = C.Text),
        cursorBrush = SolidColor(C.Accent),
        interactionSource = source,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(C.Surface)
            .border(1.dp, if (focused) C.Accent else C.Divider),
        decorationBox = { inner ->
            Box(Modifier.fillMaxSize().padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text("Ej. PN-10482-B", style = style, color = C.N500)
                inner()
            }
        },
    )
}

@Composable
private fun RecentRow(g: PnGroup, next: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .bottomRule()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(g.pn, style = heading(19), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${g.count} ${if (g.count == 1) "foto" else "fotos"} · ${friendlyDate(g.lastDate)}", style = body(13f), color = C.N700)
        }
        Text("sig. #${pad3(next)}", style = body(13f, tabular = true), color = C.Accent700)
    }
}

// ======================= NAVEGACIÓN INFERIOR =======================

@Composable
fun BottomNav(vm: AppViewModel, data: AppData) {
    val pending = data.photos.count { it.isPending }
    val pnCount = data.photos.map { it.pn }.distinct().size
    Row(Modifier.fillMaxWidth().height(72.dp).background(C.Bg).topRule()) {
        NavItem("Capturar", "Ingresar PN", vm.screen == Screen.HOME, Modifier.weight(1f)) { vm.go(Screen.HOME) }
        NavItem(
            "Historial",
            if (pending > 0) "$pending en cola" else "$pnCount PN",
            vm.screen == Screen.HISTORY,
            Modifier.weight(1f),
        ) { vm.go(Screen.HISTORY) }
    }
}

@Composable
private fun NavItem(label: String, sub: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .drawBehind { if (active) drawRect(C.Accent, size = Size(size.width, 2.dp.toPx())) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(label.uppercase(), style = heading(16, letterSpacing = 0.04.em), color = if (active) C.Accent700 else C.N700)
        Text(sub, style = body(12f), color = C.N700)
    }
}

// ======================= HISTORIAL =======================

@Composable
fun HistoryScreen(vm: AppViewModel, data: AppData, online: Boolean) {
    val groups = remember(data.photos) { groupsOf(data.photos) }
    val pending = data.photos.count { it.isPending }
    ScreenColumn {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Historial", style = heading(30))
            Spacer(Modifier.weight(1f))
            OnlineChip(online, pending) { vm.retryUploads() }
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (groups.isEmpty()) {
                item { Text("Todavía no hay fotos.", style = body(15f), color = C.N700) }
            }
            items(groups, key = { it.pn }) { g -> GroupRow(g) { vm.openDetail(g.pn) } }
        }
        BottomNav(vm, data)
    }
}

@Composable
private fun GroupRow(g: PnGroup, onClick: () -> Unit) {
    val (status, kind) = when {
        g.local > 0 -> "${g.local} sin guardar" to TagKind.OUTLINE
        g.pending > 0 -> "${g.pending} en cola" to TagKind.NEUTRAL
        else -> "En OneDrive" to TagKind.ACCENT
    }
    Row(
        Modifier
            .fillMaxWidth()
            .blueprint()
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PhotoThumb(g.lastPhoto, Modifier.size(56.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(g.pn, style = heading(20, lineHeight = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${g.count} ${if (g.count == 1) "foto" else "fotos"} · última ${friendlyDate(g.lastDate)}", style = body(13f), color = C.N700)
        }
        Tag(status, kind)
    }
}

// ======================= DETALLE DE UN PN =======================

@Composable
fun DetailScreen(vm: AppViewModel, data: AppData, online: Boolean) {
    val pn = vm.detailPn.orEmpty()
    val photos = data.photos.filter { it.pn == pn }.sortedByDescending { it.seq }
    val next = (data.counters[pn] ?: 0) + 1
    ScreenColumn {
        BackHeader(pn, folderLabel(data.destination, pn)) { vm.go(Screen.HISTORY) }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
            items(photos, key = { it.id }) { p -> DetailRow(p, online) }
        }
        Box(Modifier.fillMaxWidth().background(C.Bg).topRule().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp)) {
            FButton(
                onClick = { vm.addToDetail() },
                modifier = Modifier.fillMaxWidth().height(58.dp),
                primary = true,
                blueprint = true,
                textSize = 18,
            ) { Text("Agregar fotos · sig. #${pad3(next)}") }
        }
    }
}

@Composable
private fun DetailRow(p: Photo, online: Boolean) {
    val (status, kind) = when (p.status) {
        PhotoStatus.DONE -> "En OneDrive" to TagKind.ACCENT
        PhotoStatus.UPLOADING -> "${p.progress}%" to TagKind.NEUTRAL
        PhotoStatus.QUEUED -> (if (online) "En cola" else "Esperando red") to TagKind.NEUTRAL
        PhotoStatus.LOCAL -> "Sin guardar" to TagKind.OUTLINE
    }
    Row(
        Modifier.fillMaxWidth().bottomRule().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PhotoThumb(p, Modifier.width(42.dp).height(56.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(p.fileName, style = body(14f, FontWeight.Medium, tabular = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p.status == PhotoStatus.UPLOADING) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(C.N200)) {
                    Box(Modifier.fillMaxWidth(p.progress / 100f).fillMaxHeight().background(C.Accent))
                }
            }
            p.error?.let { Text(it, style = body(12f), color = C.Error, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        Tag(status, kind)
    }
}

// ======================= CUENTA Y DESTINO =======================

@Composable
fun SettingsScreen(vm: AppViewModel, data: AppData) {
    val shared = data.destination as? Destination.Shared
    var link by rememberSaveable { mutableStateOf(shared?.link.orEmpty()) }
    ScreenColumn {
        BackHeader("Cuenta y destino", vm.accountName ?: "Sin sesión") { vm.go(Screen.HOME) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Dónde se guardan las fotos")
                DestOption(
                    selected = data.destination is Destination.MyDrive,
                    title = "Mi OneDrive",
                    subtitle = "OneDrive / $ROOT_FOLDER / <PN>",
                ) { vm.useMyDrive() }
                DestOption(
                    selected = shared != null,
                    title = "Carpeta compartida",
                    subtitle = shared?.let { "${it.name} / <PN>" } ?: "Pega abajo el enlace de la carpeta",
                ) { if (link.isNotBlank()) vm.useSharedLink(link) }
                Text(
                    "Para que todo el equipo guarde en la misma carpeta: crea una carpeta en OneDrive o SharePoint, " +
                        "compártela con los técnicos con permiso de edición y pega aquí el enlace. " +
                        "Así los consecutivos no se repiten entre teléfonos.",
                    style = body(13f),
                    color = C.N700,
                )
                LinkField(link) { link = it }
                FButton(
                    onClick = { vm.useSharedLink(link) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    enabled = link.isNotBlank() && !vm.resolvingLink,
                    textSize = 16,
                ) { Text(if (vm.resolvingLink) "Verificando enlace…" else "Usar esta carpeta") }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Cola de subida")
                FButton(
                    onClick = { vm.retryUploads() },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    textSize = 16,
                ) { Text("Subir pendientes ahora") }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Sesión")
                Text(vm.accountName ?: "Sin sesión", style = body(15f, FontWeight.Medium))
                FButton(
                    onClick = { vm.signOut() },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    textSize = 16,
                ) { Text("Cerrar sesión") }
                Text(
                    "Las fotos pendientes se conservan y se suben al volver a iniciar sesión.",
                    style = body(13f),
                    color = C.N700,
                )
            }

            Text("FotoPN ${BuildConfig.VERSION_NAME}", style = body(12f), color = C.N500)
        }
    }
}

@Composable
private fun DestOption(selected: Boolean, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .border(1.dp, if (selected) C.Accent else C.Divider)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(18.dp)
                .border(1.5.dp, if (selected) C.Accent else C.Divider, CircleShape)
                .padding(4.dp)
                .background(if (selected) C.Accent else C.Bg, CircleShape),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = heading(18))
            Text(subtitle, style = body(13f), color = C.N700, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LinkField(value: String, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val style: TextStyle = body(14f)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = style.copy(color = C.Text),
        cursorBrush = SolidColor(C.Accent),
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(C.Surface)
            .border(1.dp, C.Divider),
        decorationBox = { inner ->
            Box(Modifier.fillMaxSize().padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text("https://…sharepoint.com/… o https://1drv.ms/…", style = style, color = C.N500)
                inner()
            }
        },
    )
}
