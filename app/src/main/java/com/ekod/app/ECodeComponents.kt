package com.ekod.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class BadgeColors(val container: Color, val content: Color)

data class ECodePalette(
    val card: Color, val header: Color, val border: Color, val accent: Color,
    val title: Color, val body: Color,
    val natural: BadgeColors, val synthetic: BadgeColors, val neutral: BadgeColors,
    val riskyText: Color
)

val DarkPalette = ECodePalette(
    card = Color(0xFF07090B), header = Color(0xFF0A0D10), border = Color(0xFF1E242B), accent = Color(0xFF38E8B0),
    title = Color(0xFFF4F6F8), body = Color(0xFF9AA4B0),
    natural = BadgeColors(Color(0xFF102A24), Color(0xFF5CF2C2)),
    synthetic = BadgeColors(Color(0xFF112238), Color(0xFF8CC4FF)),
    neutral = BadgeColors(Color(0xFF1C2127), Color(0xFFD0D7DF)),
    riskyText = Color(0xFFFF5252)
)

val LightPalette = ECodePalette(
    card = Color.White, header = Color(0xFFF3F7F6), border = Color(0xFFDCE3E8), accent = Color(0xFF00694F),
    title = Color(0xFF14181C), body = Color(0xFF52606D),
    natural = BadgeColors(Color(0xFFD9F5EA), Color(0xFF005941)),
    synthetic = BadgeColors(Color(0xFFDFEDFF), Color(0xFF0B4A8F)),
    neutral = BadgeColors(Color(0xFFE9EDF1), Color(0xFF33404C)),
    riskyText = Color(0xFFD32F2F)
)

val LocalECodePalette = staticCompositionLocalOf { DarkPalette }

private val FlaggedCodes = setOf("E555", "E559")

fun isRiskyCode(item: ECodeEntity): Boolean {
    val cleanAlerji = fold(item.alerji)
        .replace("kanserojen degil", "")
        .replace("kanserojenlik yok", "")
        .replace("kanserojen etki beklenmez", "")
        .replace("kanserojen riski yok", "")
    val allText = fold("${item.ad} ${item.kisaVade} ${item.uzunVade}") + " " + cleanAlerji

    val riskKeywords = listOf(
        "kanserojen",
        "yuksek risk",
        "yasakli",
        "yasaklanmis",
        "hiperaktivite",
        "aluminyum"
    )

    return item.kod in FlaggedCodes || riskKeywords.any { it in allText }
}

fun badgeColorsFor(item: ECodeEntity, p: ECodePalette): BadgeColors {
    val s = fold(item.kaynak).replace("dogal benzeri", "").replace("dogal iz", "")
    val synthetic = listOf("sentetik", "kimyasal", "petrokimya").any { it in s }
    val natural = listOf("dogal", "fermantasyon", "bitkisel", "mikrobiyal").any { it in s }
    val base = when {
        synthetic && !natural -> p.synthetic
        natural && !synthetic -> p.natural
        else -> p.neutral
    }
    return if (isRiskyCode(item)) base.copy(content = p.riskyText) else base
}

fun attentionBorder(item: ECodeEntity): Color? = null

@Composable
fun ECodeBadge(code: String, colors: BadgeColors, modifier: Modifier = Modifier,
    borderColor: Color? = null, borderWidth: Dp = 1.dp) =
    Surface(modifier, shape = RoundedCornerShape(8.dp), color = colors.container, contentColor = colors.content,
        border = borderColor?.let { BorderStroke(borderWidth, it) }) {
        Text(code, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), maxLines = 1, softWrap = false,
            fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }

@Composable
fun ECodeHeaderCard(title: String, subtitle: String, modifier: Modifier = Modifier) {
    val p = LocalECodePalette.current
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = p.header,
        border = BorderStroke(1.dp, p.accent.copy(alpha = 0.35f))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = p.accent, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, color = p.body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun ECodeRowCard(item: ECodeEntity, onClick: () -> Unit, modifier: Modifier = Modifier, note: String? = null) {
    val p = LocalECodePalette.current
    Surface(onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = p.card,
        border = BorderStroke(1.dp, p.border)) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ECodeBadge(item.kod, badgeColorsFor(item, p), Modifier.widthIn(min = 60.dp), borderColor = attentionBorder(item))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.ad, color = p.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text(item.kaynak, color = p.body, fontWeight = FontWeight.Normal, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                note?.let { Text(it, color = p.body, style = MaterialTheme.typography.labelMedium) }
            }
        }
    }
}

@Composable
fun Info(title: String, body: String) {
    val p = LocalECodePalette.current
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = p.card,
        border = BorderStroke(1.dp, p.border)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = p.accent, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
            Text(body, color = p.title, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
