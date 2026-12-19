package app.mamenglish.ui.ipa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import app.mamenglish.data.content.DiagramLabel
import app.mamenglish.data.content.Shape

/** Theme-aware colours for diagram roles; anatomical tissue colours stay fixed so they read in both themes. */
private data class Palette(
    val outline: Color, val bone: Color, val boneStroke: Color, val air: Color, val nasalAir: Color,
    val accent: Color, val highlight: Color,
)

private val Teeth = Color(0xFFF4F1E8)
private val TeethStroke = Color(0xFF8D8578)
private val Lips = Color(0xFFD98C8C)
private val LipsStroke = Color(0xFFA65B5B)
private val Tongue = Color(0xFFE8A3A3)
private val TongueStroke = Color(0xFFB35F5F)
private val Velum = Color(0xFFC98A8A)
private val Mouth = Color(0xFF3A1E24)

@Composable
private fun palette() = MaterialTheme.colorScheme.let {
    Palette(
        outline = it.onSurfaceVariant.copy(alpha = 0.75f),
        bone = it.surfaceVariant,
        boneStroke = it.outline,
        air = it.primary,
        nasalAir = it.tertiary,
        accent = it.error,
        highlight = it.primary,
    )
}

private class ParsedShape(val shape: Shape, val path: Path)

private fun parse(shapes: List<Shape>): List<ParsedShape> =
    shapes.map { ParsedShape(it, PathParser().parsePathString(it.d).toPath()) }

/**
 * Renders an articulation diagram from vector path data. [viewBox] is the data coordinate space;
 * [highlight] outlines shapes of those anatomical parts; [labels] (if given) are drawn on top.
 */
@Composable
fun DiagramCanvas(
    shapes: List<Shape>,
    viewBox: List<Float>,
    description: String,
    modifier: Modifier = Modifier,
    highlight: Set<String> = emptySet(),
    labels: Map<String, DiagramLabel> = emptyMap(),
) {
    val parsed = remember(shapes) { parse(shapes) }
    val p = palette()
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)
    val labelBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
    val labelColor = MaterialTheme.colorScheme.onSurface
    val texts = labels.mapValues { (k, l) -> partLabel(k, l.vi) }
    val vw = viewBox[0]
    val vh = viewBox[1]
    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(vw / vh)
            .semantics { contentDescription = description },
    ) {
        val s = size.width / vw
        scale(s, s, pivot = Offset.Zero) {
            parsed.forEach { drawShape(it, p) }
            parsed.filter { it.shape.part != null && it.shape.part in highlight }.forEach {
                drawPath(it.path, p.highlight, style = Stroke(width = 2.4f, join = StrokeJoin.Round))
            }
        }
        labels.forEach { (key, l) ->
            val on = key in highlight
            val style = labelStyle.copy(color = if (on) p.highlight else labelColor, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
            drawLabel(measurer, texts.getValue(key), Offset(l.x * s, l.y * s), style, labelBg, if (on) p.highlight else p.outline)
        }
    }
}

private fun DrawScope.drawShape(ps: ParsedShape, p: Palette) {
    val path = ps.path
    val thin = Stroke(width = 1f, join = StrokeJoin.Round)
    when (ps.shape.role) {
        "outline" -> drawPath(path, p.outline, style = Stroke(width = 1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        "bone" -> { drawPath(path, p.bone, style = Fill); drawPath(path, p.boneStroke, style = thin) }
        "teeth" -> { drawPath(path, Teeth, style = Fill); drawPath(path, TeethStroke, style = Stroke(width = 0.9f)) }
        "lips" -> { drawPath(path, Lips, style = Fill); drawPath(path, LipsStroke, style = thin) }
        "tongue" -> { drawPath(path, Tongue, style = Fill); drawPath(path, TongueStroke, style = Stroke(width = 1.2f)) }
        "ghost" -> drawPath(path, TongueStroke, style = Stroke(width = 1.3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 2f))))
        "velum" -> { drawPath(path, Velum, style = Fill); drawPath(path, LipsStroke, style = thin) }
        "mouth" -> drawPath(path, Mouth, style = Fill)
        "air" -> drawPath(path, p.air, style = Stroke(width = 1.8f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f))))
        "airHead", "glideHead" -> drawPath(path, p.air, style = Fill)
        "nasalAir" -> drawPath(path, p.nasalAir, style = Stroke(width = 1.8f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f))))
        "nasalAirHead" -> drawPath(path, p.nasalAir, style = Fill)
        "glide" -> drawPath(path, p.air, style = Stroke(width = 1.8f, cap = StrokeCap.Round))
        "turb" -> drawPath(path, p.air, style = Stroke(width = 1.2f, cap = StrokeCap.Round))
        "block", "glottis", "contact" -> drawPath(path, p.accent, style = Stroke(width = if (ps.shape.role == "block") 2.2f else 1.6f, cap = StrokeCap.Round))
        else -> drawPath(path, p.outline, style = thin)
    }
}

private fun DrawScope.drawLabel(
    measurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    at: Offset,
    style: TextStyle,
    bg: Color,
    dot: Color,
) {
    val layout = measurer.measure(text, style)
    val w = layout.size.width.toFloat()
    val h = layout.size.height.toFloat()
    // Keep labels inside the canvas.
    val x = (at.x - w / 2).coerceIn(2f, size.width - w - 2f)
    val y = (at.y - h - 6f).coerceIn(2f, size.height - h - 2f)
    drawCircle(dot, radius = 3f, center = at)
    drawRoundRect(bg, topLeft = Offset(x - 4f, y - 1f), size = Size(w + 8f, h + 2f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f))
    translate(x, y) { drawText(layout) }
}
