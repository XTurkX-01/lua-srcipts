package com.xpulse.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xpulse.app.ui.theme.XP

@Composable
fun XCard(title: String, modifier: Modifier = Modifier, hint: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(XP.Surface, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title.uppercase(), style = MaterialTheme.typography.titleMedium, color = XP.Red)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = XP.TextDim)
        content()
    }
}

@Composable
fun KV(label: String, value: String, valueColor: Color = XP.Text) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = XP.TextDim, modifier = Modifier.weight(0.45f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = valueColor, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.55f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

/** Red-bordered note explaining something that cannot be measured. Never hides a limitation. */
@Composable
fun Unavailable(text: String) {
    Text(
        "Kullanılamıyor: $text",
        style = MaterialTheme.typography.bodySmall,
        color = XP.Warn,
        modifier = Modifier
            .fillMaxWidth()
            .background(XP.SurfaceHi, RoundedCornerShape(8.dp))
            .padding(8.dp)
    )
}

@Composable
fun Text2(text: String, color: Color = XP.TextDim) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
}

@Composable
fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = XP.TextDim)
}

@Composable
fun StatusPill(text: String, color: Color) {
    Text(
        text,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .background(color.copy(alpha = 0.15f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
fun XButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true) {
    if (primary) {
        Button(onClick, modifier, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = XP.Red)) {
            Text(text, color = Color.White)
        }
    } else {
        OutlinedButton(onClick, modifier, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, XP.Line)) {
            Text(text, color = XP.Text)
        }
    }
}

@Composable
fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = XP.Text)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = XP.TextDim)
        }
        Switch(
            checked, onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = XP.Red, checkedThumbColor = Color.White)
        )
    }
}

fun tempColor(c: Float?, warn: Float, crit: Float): Color = when {
    c == null -> XP.TextDim
    c >= crit -> XP.Crit
    c >= warn -> XP.Warn
    else -> XP.Ok
}

fun fmtTime(ts: Long): String = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(ts))
fun fmtDateTime(ts: Long): String = java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ts))
fun fmtDur(ms: Long): String {
    val m = ms / 60_000L
    return if (m >= 60) "${m / 60} sa ${m % 60} dk" else "$m dk"
}
