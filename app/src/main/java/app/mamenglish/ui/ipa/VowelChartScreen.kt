package app.mamenglish.ui.ipa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import app.mamenglish.data.content.VowelPoint
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Vowel quadrilateral: front–back across, close–open down. Monophthongs are dots (outlined ring =
 * rounded lips), diphthongs arrows from start to end quality. Tap a vowel to open its lesson.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VowelChartScreen(
    onBack: () -> Unit,
    onOpenPhoneme: (String) -> Unit,
    vm: IpaViewModel = viewModel(factory = IpaViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var diphthongs by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.vowel_chart_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        val set = state.diagrams
        val chart = state.chart
        if (set == null || chart == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val points = set.vowelChart.filterValues { (it.h2 != null) == diphthongs }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.vowel_chart_body), style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.vowel_chart_diphthongs), modifier = Modifier.weight(1f))
                Switch(checked = diphthongs, onCheckedChange = { diphthongs = it })
            }
            QuadrilateralChart(points, onOpenPhoneme, statusOf = { state.status(it) })
            Text(stringResource(R.string.vowel_chart_legend), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Same vowels as a plain list, for accessibility and precise tapping.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                points.keys.forEach { s -> AssistChip(onClick = { onOpenPhoneme(s) }, label = { Text("/$s/") }) }
            }
        }
    }
}

@Composable
private fun QuadrilateralChart(
    points: Map<String, VowelPoint>,
    onOpen: (String) -> Unit,
    statusOf: (String) -> app.mamenglish.domain.phonics.PhonemeStatus,
) {
    val measurer = rememberTextMeasurer()
    val line = MaterialTheme.colorScheme.outline
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val symStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = primary)
    val statusColors = points.keys.associateWith { statusColor(statusOf(it)) }
    val front = stringResource(R.string.vowel_front)
    val central = stringResource(R.string.vowel_central)
    val back = stringResource(R.string.vowel_back)
    val close = stringResource(R.string.vowel_close)
    val open = stringResource(R.string.vowel_open)
    val desc = stringResource(R.string.vowel_chart_title)

    // Chart geometry in fractions of the canvas: top edge full width, front edge slanting inwards.
    fun pos(w: Float, h: Float, height: Float, backness: Float): Offset {
        val left = 0.12f * w + 0.28f * w * height
        val right = 0.94f * w
        val x = left + (right - left) * backness
        val y = 0.08f * h + 0.80f * h * height
        return Offset(x, y)
    }

    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1.25f)
            .semantics { contentDescription = desc }
            .pointerInput(points) {
                detectTapGestures { tap ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    points.minByOrNull { (_, v) ->
                        val o = pos(w, h, v.h, v.b)
                        hypot(o.x - tap.x, o.y - tap.y)
                    }?.let { (s, v) ->
                        val o = pos(w, h, v.h, v.b)
                        if (hypot(o.x - tap.x, o.y - tap.y) < 64.dp.toPx()) onOpen(s)
                    }
                }
            },
    ) {
        val w = size.width
        val h = size.height
        val corners = listOf(pos(w, h, 0f, 0f), pos(w, h, 0f, 1f), pos(w, h, 1f, 1f), pos(w, h, 1f, 0f))
        val outline = Path().apply { moveTo(corners[0].x, corners[0].y); corners.drop(1).forEach { lineTo(it.x, it.y) }; close() }
        drawPath(outline, line, style = Stroke(width = 2f))
        // Guide lines: close-mid and open-mid heights, central column.
        listOf(0.33f, 0.66f).forEach { hh -> drawLine(line.copy(alpha = 0.4f), pos(w, h, hh, 0f), pos(w, h, hh, 1f), strokeWidth = 1f) }
        drawLine(line.copy(alpha = 0.4f), pos(w, h, 0f, 0.5f), pos(w, h, 1f, 0.5f), strokeWidth = 1f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        // Axis labels.
        drawText(measurer, front, Offset(corners[0].x - 8f, 0f), axisStyle)
        drawText(measurer, central, Offset(pos(w, h, 0f, 0.5f).x - 16f, 0f), axisStyle)
        drawText(measurer, back, Offset(corners[1].x - 40f, 0f), axisStyle)
        drawText(measurer, close, Offset(0f, corners[0].y + 4f), axisStyle)
        drawText(measurer, open, Offset(0f, corners[3].y - 28f), axisStyle)

        points.forEach { (sym, v) ->
            val a = pos(w, h, v.h, v.b)
            if (v.h2 != null && v.b2 != null) {
                val b = pos(w, h, v.h2, v.b2)
                drawLine(primary, a, b, strokeWidth = 3f)
                val ang = atan2(b.y - a.y, b.x - a.x)
                val head = Path().apply {
                    moveTo(b.x, b.y)
                    lineTo(b.x - 18f * cos(ang - 0.45f), b.y - 18f * sin(ang - 0.45f))
                    lineTo(b.x - 18f * cos(ang + 0.45f), b.y - 18f * sin(ang + 0.45f))
                    close()
                }
                drawPath(head, primary)
            }
            val c = statusColors[sym] ?: line
            drawCircle(c, radius = 9f, center = a)
            if (v.round) drawCircle(onSurface, radius = 14f, center = a, style = Stroke(width = 2f))
        }
        // Vowels sharing a position (e.g. /ə/ /ɚ/ /ɝː/) get one combined label.
        points.entries.groupBy { (_, v) -> v.h to v.b }.forEach { (_, group) ->
            val v = group.first().value
            val a = pos(w, h, v.h, v.b)
            val layout = measurer.measure(group.joinToString(" ") { "/${it.key}/" }, symStyle)
            val x = (a.x - layout.size.width / 2f).coerceIn(0f, w - layout.size.width)
            drawText(layout, topLeft = Offset(x, a.y - layout.size.height - 12f))
        }
    }
}
