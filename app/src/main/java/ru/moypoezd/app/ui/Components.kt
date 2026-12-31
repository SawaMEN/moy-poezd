package ru.moypoezd.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ru.moypoezd.app.ui.theme.AccentBrush
import ru.moypoezd.app.ui.theme.C
import ru.moypoezd.app.util.TimeFmt

/** Текущее время, обновляется каждые несколько секунд — для обратного отсчёта. */
@Composable
fun rememberNow(periodMs: Long = 5_000): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(periodMs)
            value = System.currentTimeMillis()
        }
    }
    return now
}

fun kindLabel(kind: String) = if (kind == "suburban") "Электричка" else "Поезд"

@Composable
fun TopBar(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = C.Text)
        }
        Column(Modifier.weight(1f)) {
            Text(
                title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle, style = MaterialTheme.typography.bodySmall, color = C.Sub,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

@Composable
fun NumberBadge(number: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .widthIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(AccentBrush)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            number.ifBlank { "—" }, color = C.OnAccent, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge, maxLines = 1,
        )
    }
}

@Composable
fun NoteBanner(text: String, icon: ImageVector = Icons.Filled.CloudOff, color: Color = C.Yellow) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = C.Text)
    }
}

@Composable
fun GradientButton(text: String, icon: ImageVector?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AccentBrush)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = C.OnAccent)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = C.OnAccent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun CenterLoading(text: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = C.Yellow)
        Spacer(Modifier.height(16.dp))
        Text(text, color = C.Sub, textAlign = TextAlign.Center)
    }
}

/** «14:32» крупно + «МСК 10:32» мелко (или просто «МСК», если пояс московский). */
@Composable
fun TimePair(
    t: Long,
    offset: Int,
    modifier: Modifier = Modifier,
    big: Boolean = true,
    align: Alignment.Horizontal = Alignment.Start,
) {
    Column(modifier, horizontalAlignment = align) {
        Text(
            TimeFmt.hm(t, offset),
            style = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            if (offset == TimeFmt.MSK) "местное = МСК"
            else "МСК ${TimeFmt.hm(t, TimeFmt.MSK)} · ${TimeFmt.offsetLabel(offset)}",
            style = MaterialTheme.typography.labelSmall,
            color = C.Sub,
        )
    }
}
