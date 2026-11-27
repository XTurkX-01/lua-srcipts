package com.xpulse.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xpulse.app.ui.theme.XP

/** Arc gauge. [value] null means "not measurable": shows an em-dash, never a fake number. */
@Composable
fun Gauge(label: String, value: Float?, max: Float, unit: String, color: Color, modifier: Modifier = Modifier, size: Dp = 92.dp) {
    val frac by animateFloatAsState(
        targetValue = if (value == null) 0f else (value / max).coerceIn(0f, 1f),
        animationSpec = tween(600), label = "gauge"
    )
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 9.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
                drawArc(XP.Line, 150f, 240f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                if (value != null) {
                    drawArc(color, 150f, 240f * frac, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (value == null) "—" else if (max <= 100f && unit == "%") "%.0f".format(value) else "%.1f".format(value),
                    fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (value == null) XP.TextDim else XP.Text
                )
                if (value != null) Text(unit, fontSize = 10.sp, color = XP.TextDim)
            }
        }
        Text(label, style = MaterialTheme.typography.bodySmall, color = XP.TextDim)
    }
}

/** Line chart for live and stored series. Null points break the line instead of being invented. */
@Composable
fun LineChart(
    values: List<Float?>,
    modifier: Modifier = Modifier,
    color: Color = XP.Red,
    minY: Float? = null,
    maxY: Float? = null,
    height: Dp = 90.dp,
    unit: String = ""
) {
    val real = values.filterNotNull()
    Column(modifier) {
        if (real.size < 2) {
            Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
                Text("Yeterli veri yok", style = MaterialTheme.typography.bodySmall, color = XP.TextDim)
            }
            return
        }
        val lo = minY ?: real.min().let { if (it > 0f) 0f else it }
        val hi = (maxY ?: real.max()).let { if (it <= lo) lo + 1f else it }
        Canvas(Modifier.fillMaxWidth().height(height)) {
            for (i in 0..3) {
                val y = size.height * i / 3f
                drawLine(XP.Line, Offset(0f, y), Offset(size.width, y), 1f)
            }
            val n = values.size
            val path = Path()
            var pen = false
            values.forEachIndexed { i, v ->
                if (v == null) { pen = false; return@forEachIndexed }
                val x = if (n == 1) 0f else size.width * i / (n - 1f)
                val y = size.height - size.height * ((v - lo) / (hi - lo)).coerceIn(0f, 1f)
                if (!pen) { path.moveTo(x, y); pen = true } else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("%.0f$unit".format(lo), style = MaterialTheme.typography.bodySmall, color = XP.TextDim)
            Text("son: %.1f$unit".format(real.last()), style = MaterialTheme.typography.bodySmall, color = XP.Text)
            Text("%.0f$unit".format(hi), style = MaterialTheme.typography.bodySmall, color = XP.TextDim)
        }
    }
}

/** Tiny hand-drawn tab icons (avoids pulling in the icons library). */
@Composable
fun TabIcon(index: Int, color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val s = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
        when (index) {
            0 -> { // home
                val p = Path().apply { moveTo(w * .1f, h * .5f); lineTo(w * .5f, h * .12f); lineTo(w * .9f, h * .5f); moveTo(w * .22f, h * .45f); lineTo(w * .22f, h * .88f); lineTo(w * .78f, h * .88f); lineTo(w * .78f, h * .45f) }
                drawPath(p, color, style = s)
            }
            1 -> { // performance gauge
                drawArc(color, 150f, 240f, false, Offset(w * .08f, h * .08f), Size(w * .84f, h * .84f), style = s)
                drawLine(color, Offset(w * .5f, h * .55f), Offset(w * .72f, h * .32f), 2.dp.toPx(), StrokeCap.Round)
            }
            2 -> { // gaming pad
                drawRoundRect(color, Offset(w * .06f, h * .28f), Size(w * .88f, h * .46f), androidx.compose.ui.geometry.CornerRadius(w * .2f), style = s)
                drawLine(color, Offset(w * .28f, h * .42f), Offset(w * .28f, h * .6f), 2.dp.toPx(), StrokeCap.Round)
                drawLine(color, Offset(w * .2f, h * .51f), Offset(w * .36f, h * .51f), 2.dp.toPx(), StrokeCap.Round)
                drawCircle(color, 2.dp.toPx(), Offset(w * .7f, h * .5f))
            }
            3 -> { // music note
                drawCircle(color, w * .16f, Offset(w * .35f, h * .75f), style = s)
                drawLine(color, Offset(w * .51f, h * .75f), Offset(w * .51f, h * .16f), 2.dp.toPx(), StrokeCap.Round)
                drawLine(color, Offset(w * .51f, h * .16f), Offset(w * .82f, h * .28f), 2.dp.toPx(), StrokeCap.Round)
            }
            4 -> { // network bars
                for (i in 0..2) {
                    val x = w * (0.2f + i * 0.28f)
                    drawLine(color, Offset(x, h * .88f), Offset(x, h * (0.62f - i * 0.22f)), 3.dp.toPx(), StrokeCap.Round)
                }
            }
            5 -> { // history clock
                drawCircle(color, w * .42f, Offset(w * .5f, h * .5f), style = s)
                drawLine(color, Offset(w * .5f, h * .5f), Offset(w * .5f, h * .26f), 2.dp.toPx(), StrokeCap.Round)
                drawLine(color, Offset(w * .5f, h * .5f), Offset(w * .68f, h * .6f), 2.dp.toPx(), StrokeCap.Round)
            }
            else -> { // settings sliders
                for (i in 0..2) {
                    val y = h * (0.22f + i * 0.28f)
                    drawLine(color, Offset(w * .1f, y), Offset(w * .9f, y), 2.dp.toPx(), StrokeCap.Round)
                    drawCircle(color, 3.dp.toPx(), Offset(w * (0.3f + i * 0.25f), y))
                }
            }
        }
    }
}
