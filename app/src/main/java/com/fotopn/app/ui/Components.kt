package com.fotopn.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fotopn.app.data.Photo
import java.io.File

// ---------- marcas de registro (clase .blueprint del sistema de diseño) ----------

/** Borde fino y cruces de registro en las cuatro esquinas, dibujadas por fuera del recuadro. */
fun Modifier.blueprint(borderColor: Color = C.Divider, mark: Color = C.Mark): Modifier = this
    .border(1.dp, borderColor)
    .drawWithContent {
        drawContent()
        val half = 5.5.dp.toPx()
        val sw = 1.dp.toPx()
        listOf(
            Offset(0f, 0f), Offset(size.width, 0f),
            Offset(0f, size.height), Offset(size.width, size.height),
        ).forEach { c ->
            drawLine(mark, Offset(c.x - half, c.y), Offset(c.x + half, c.y), sw)
            drawLine(mark, Offset(c.x, c.y - half), Offset(c.x, c.y + half), sw)
        }
    }

/** Relleno a rayas diagonales que el prototipo usa como marcador de foto. */
fun Modifier.stripes(a: Color = C.StripeA, b: Color = C.StripeB, step: Float = 16f): Modifier = this
    .clipToBounds()
    .drawBehind {
        drawRect(b)
        val s = step.dp.toPx() / 2f
        val w = s * 0.75f
        var x = -size.height
        while (x < size.width + size.height) {
            drawLine(a, Offset(x, size.height), Offset(x + size.height, 0f), w)
            x += s * 2
        }
    }

// ---------- botones ----------

@Composable
fun FButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    blueprint: Boolean = false,
    dark: Boolean = false,
    textSize: Int = 17,
    contentPadding: Dp = 14.dp,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    content: @Composable RowScope.() -> Unit,
) {
    val bg = if (primary) C.Accent else Color.Transparent
    val fg = when {
        primary -> C.Bg
        dark -> C.OnDark
        else -> C.Text
    }
    val borderColor = when {
        primary -> C.Accent
        dark -> Color.White.copy(alpha = 0.3f)
        else -> C.Divider
    }
    Row(
        modifier = modifier
            .then(if (blueprint) Modifier.blueprint(borderColor = borderColor) else Modifier.border(1.dp, borderColor))
            .alpha(if (enabled) 1f else 0.45f)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = contentPadding),
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides fg,
            LocalTextStyle provides heading(textSize),
        ) { content() }
    }
}

@Composable
fun IconBox(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = C.Text,
    border: Color? = null,
    background: Color = Color.Transparent,
) {
    Box(
        modifier
            .size(48.dp)
            .then(if (border != null) Modifier.border(1.dp, border) else Modifier)
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(24.dp))
    }
}

// ---------- etiquetas ----------

enum class TagKind { ACCENT, NEUTRAL, OUTLINE }

@Composable
fun Tag(text: String, kind: TagKind, modifier: Modifier = Modifier) {
    val (bg, fg) = when (kind) {
        TagKind.ACCENT -> C.Accent100 to C.Accent800
        TagKind.NEUTRAL -> C.N100 to C.N800
        TagKind.OUTLINE -> Color.Transparent to C.Accent
    }
    Text(
        text,
        style = body(11f).copy(letterSpacing = 0.02.em),
        color = fg,
        maxLines = 1,
        modifier = modifier
            .then(if (kind == TagKind.OUTLINE) Modifier.border(1.dp, C.Accent) else Modifier)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@Composable
fun Kicker(text: String, color: Color = C.Accent700, size: Float = 11f) {
    Text(text.uppercase(), style = kicker(size), color = color)
}

// ---------- indicador de conexión ----------

@Composable
fun OnlineChip(online: Boolean, pending: Int, onClick: () -> Unit) {
    val label = if (online) {
        if (pending > 0) "Subiendo $pending" else "En línea"
    } else {
        if (pending > 0) "Sin conexión · $pending" else "Sin conexión"
    }
    FButton(onClick = onClick, modifier = Modifier.height(40.dp), textSize = 14, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).background(if (online) C.Online else C.Offline, CircleShape))
        Text(label)
    }
}

// ---------- miniaturas ----------

@Composable
fun PhotoThumb(
    photo: Photo?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    background: Color = C.StripeB,
) {
    val file = photo?.file?.takeIf { it.isNotEmpty() }?.let { File(it) }?.takeIf { it.exists() }
    if (file != null) {
        AsyncImage(model = file, contentDescription = photo?.fileName, contentScale = contentScale, modifier = modifier.background(background))
    } else {
        Box(modifier.stripes())
    }
}

// ---------- encabezado con atrás ----------

@Composable
fun BackHeader(title: String, subtitle: String, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawLine(C.Divider, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconBox(Icons.Back, "Atrás", onBack)
        Column(Modifier.weight(1f)) {
            Text(title, style = heading(22, lineHeight = (22 * 1.1).sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = body(13f), color = C.N700, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun HDivider(modifier: Modifier = Modifier) {
    Spacer(modifier.fillMaxWidth().height(1.dp).background(C.Divider))
}

@Composable
fun VSpace(h: Int) = Spacer(Modifier.height(h.dp))

@Composable
fun HSpace(w: Int) = Spacer(Modifier.width(w.dp))

@Composable
fun FillBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(modifier.fillMaxSize()) { content() }

// ---------- íconos (trazos de 1.5, igual que los SVG del lienzo) ----------

object Icons {
    private fun stroke(name: String, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        )
        paths.forEach { d ->
            b.addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    val Back = stroke("back", "M12 19L5 12L12 5", "M19 12H5")
    val Close = stroke("close", "M18 6L6 18", "M6 6L18 18")
    val Trash = stroke(
        "trash",
        "M3 6h18",
        "M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6",
        "M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2",
    )
    val Retake = stroke("retake", "M3 12a9 9 0 1 0 9-9a9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5")
    val Camera = stroke(
        "camera",
        "M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z",
        "M15 13a3 3 0 1 1-6 0a3 3 0 1 1 6 0z",
    )
    val User = stroke(
        "user",
        "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2",
        "M16 7a4 4 0 1 1-8 0a4 4 0 1 1 8 0z",
    )
}
