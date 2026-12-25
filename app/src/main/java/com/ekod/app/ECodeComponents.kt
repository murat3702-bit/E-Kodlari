package com.ekod.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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

enum class WarningIconType {
    BIOHAZARD, FLAME, DROPLET, LEAF, ALERT
}

data class WarningTag(
    val label: String,
    val icon: WarningIconType,
    val isHighRisk: Boolean
)

enum class RiskLevel { LOW, MODERATE, HIGH }

data class QuickSummary(
    val riskLevel: RiskLevel,
    val riskText: String,
    val sourceText: String,
    val cautionGroups: String
)

private val FlaggedCodes = setOf("E555", "E559")

private fun cleanNegativePhrases(text: String): String =
    fold(text)
        .replace("kanserojen degil", "")
        .replace("kanserojenlik yok", "")
        .replace("kanserojen etki beklenmez", "")
        .replace("kanserojen riski yok", "")
        .replace("yan etki beklenmez", "")
        .replace("yan etkisi yok", "")
        .replace("bilinen yan etkisi yoktur", "")
        .replace("risk tasimaz", "")
        .replace("riski yoktur", "")

fun extractWarningTags(item: ECodeEntity): List<WarningTag> {
    val cleanAlerji = cleanNegativePhrases(item.alerji)
    val full = cleanNegativePhrases("${item.ad} ${item.kaynak} ${item.kisaVade} ${item.uzunVade}") + " " + cleanAlerji
    val tags = mutableListOf<WarningTag>()

    if ("kanserojen" in cleanAlerji || "kanserojen" in cleanNegativePhrases(item.uzunVade)) {
        tags += WarningTag("Kanserojen Riski", WarningIconType.BIOHAZARD, true)
    }
    if ("yasakli" in full || "yasaklanmis" in full) {
        tags += WarningTag("Yasaklı", WarningIconType.ALERT, true)
    }
    if ("hiperaktivite" in full) {
        tags += WarningTag("Hiperaktivite", WarningIconType.ALERT, true)
    }
    if ("azo boya" in full || "azo" in fold(item.kaynak)) {
        tags += WarningTag("Azo Boya", WarningIconType.DROPLET, true)
    }
    if ("sulfit" in full || "kukurt dioksit" in full) {
        tags += WarningTag("Sülfit", WarningIconType.ALERT, true)
    }
    if ("nitrit" in full || "nitrat" in full) {
        tags += WarningTag("Nitrit/Nitrat", WarningIconType.FLAME, true)
    }
    if ("aluminyum" in full || item.kod in FlaggedCodes) {
        tags += WarningTag("Alüminyum", WarningIconType.ALERT, true)
    }
    if ("gdo" in full || "genetigi degistirilmis" in full || "transgenik" in full) {
        tags += WarningTag("GDO", WarningIconType.BIOHAZARD, false)
    }
    if ("palm" in full || "palmiye" in full) {
        tags += WarningTag("Palm Yağı", WarningIconType.LEAF, false)
    }
    if (isAnimalSensitive(item)) {
        tags += WarningTag("Hayvansal Kaynak", WarningIconType.ALERT, false)
    }
    if ("yuksek risk" in full && tags.none { it.isHighRisk }) {
        tags += WarningTag("Yüksek Risk", WarningIconType.ALERT, true)
    }

    return tags.distinctBy { it.label }
}

fun isRiskyCode(item: ECodeEntity): Boolean =
    extractWarningTags(item).any { it.isHighRisk }

fun isNaturalCode(item: ECodeEntity): Boolean {
    val s = fold(item.kaynak).replace("dogal benzeri", "").replace("dogal iz", "")
    val synthetic = listOf("sentetik", "kimyasal", "petrokimya").any { it in s }
    val natural = listOf("dogal", "fermantasyon", "bitkisel", "mikrobiyal").any { it in s }
    return natural && !synthetic
}

fun isSyntheticCode(item: ECodeEntity): Boolean {
    val s = fold(item.kaynak).replace("dogal benzeri", "").replace("dogal iz", "")
    val synthetic = listOf("sentetik", "kimyasal", "petrokimya").any { it in s }
    val natural = listOf("dogal", "fermantasyon", "bitkisel", "mikrobiyal").any { it in s }
    return synthetic && !natural
}

fun isAnimalSensitive(item: ECodeEntity): Boolean {
    val full = fold("${item.ad} ${item.kaynak}")
    return listOf("domuz", "jelatin", "karmin", "hayvansal", "bocek", "kosnil", "sellak", "balmumu", "yag asitleri").any { it in full }
}

fun buildQuickSummary(item: ECodeEntity): QuickSummary {
    val tags = extractWarningTags(item)
    val highRisk = tags.any { it.isHighRisk }
    val allText = cleanNegativePhrases("${item.kisaVade} ${item.uzunVade} ${item.alerji}")
    val moderateRisk = !highRisk && (
        tags.isNotEmpty() ||
        listOf("asiri tuketim", "hassas", "alerji", "sindirim", "ishal", "mide", "sinirli", "dikkat").any { it in allText }
    )

    val level = when {
        highRisk -> RiskLevel.HIGH
        moderateRisk -> RiskLevel.MODERATE
        else -> RiskLevel.LOW
    }

    val riskDesc = when (level) {
        RiskLevel.HIGH -> "Yüksek Dikkat / Riskli Katkı Maddesi"
        RiskLevel.MODERATE -> "Orta Seviye (Aşırı Tüketimde / Hassas Kişilerde Dikkat)"
        RiskLevel.LOW -> "Düşük Risk (Genel Tüketimde Güvenli Kabul Edilir)"
    }

    val sourceDesc = when {
        isAnimalSensitive(item) -> "Hayvansal / Karma Kaynaklı Olabilir (Helal/Vegan Hassasiyeti)"
        isNaturalCode(item) -> "Doğal / Bitkisel veya Fermantasyon Kaynaklı"
        isSyntheticCode(item) -> "Sentetik / Kimyasal Üretim"
        else -> item.kaynak.take(65).let { if (item.kaynak.length > 65) "$it..." else it }
    }

    val groups = mutableListOf<String>()
    val rawFull = fold("${item.kisaVade} ${item.uzunVade} ${item.alerji}")
    if ("cocuk" in rawFull || "hiperaktivite" in rawFull || "bebek" in rawFull) groups += "Çocuklar ve bebekler"
    if ("hamile" in rawFull || "gebe" in rawFull || "emziren" in rawFull) groups += "Hamile ve emzirenler"
    if ("astim" in rawFull || "alerji" in cleanNegativePhrases(item.alerji) || "sulfit" in rawFull) groups += "Alerji ve astım hastaları"
    if ("bobrek" in rawFull || "karaciger" in rawFull || "tansiyon" in rawFull) groups += "Kronik rahatsızlığı olanlar"

    val cautionText = if (groups.isEmpty()) {
        if (level == RiskLevel.LOW) "Özel bir risk grubu belirtilmemiş" else "Aşırı ve sık tüketimden kaçınılmalı"
    } else {
        groups.distinct().joinToString(", ")
    }

    return QuickSummary(level, riskDesc, sourceDesc, cautionText)
}

fun badgeColorsFor(item: ECodeEntity, p: ECodePalette): BadgeColors {
    val base = when {
        isSyntheticCode(item) -> p.synthetic
        isNaturalCode(item) -> p.natural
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
fun WarningTagChip(tag: WarningTag, modifier: Modifier = Modifier) {
    val p = LocalECodePalette.current
    val isDark = p.card == DarkPalette.card
    val containerColor = if (tag.isHighRisk) {
        if (isDark) Color(0xFF2B1215) else Color(0xFFFFEBEE)
    } else {
        if (isDark) Color(0xFF2A2112) else Color(0xFFFFF8E1)
    }
    val contentColor = if (tag.isHighRisk) {
        if (isDark) Color(0xFFFF6B6B) else Color(0xFFC62828)
    } else {
        if (isDark) Color(0xFFFFB74D) else Color(0xFFEF6C00)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
        border = BorderStroke(0.8.dp, contentColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            WarningVectorIcon(type = tag.icon, tint = contentColor, modifier = Modifier.size(12.dp))
            Text(
                text = tag.label,
                color = contentColor,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WarningTagsRow(item: ECodeEntity, modifier: Modifier = Modifier) {
    val tags = remember(item.kod) { extractWarningTags(item) }
    if (tags.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        tags.forEach { tag ->
            WarningTagChip(tag)
        }
    }
}

@Composable
fun QuickSummaryCard(item: ECodeEntity, modifier: Modifier = Modifier) {
    val p = LocalECodePalette.current
    val isDark = p.card == DarkPalette.card
    val summary = remember(item.kod) { buildQuickSummary(item) }

    val (accentColor, bgColor) = when (summary.riskLevel) {
        RiskLevel.HIGH -> (if (isDark) Color(0xFFFF5252) else Color(0xFFC62828)) to (if (isDark) Color(0xFF1F0D10) else Color(0xFFFFF5F5))
        RiskLevel.MODERATE -> (if (isDark) Color(0xFFFFB74D) else Color(0xFFEF6C00)) to (if (isDark) Color(0xFF1F180D) else Color(0xFFFFFBF0))
        RiskLevel.LOW -> (if (isDark) Color(0xFF38E8B0) else Color(0xFF00694F)) to (if (isDark) Color(0xFF0B1F19) else Color(0xFFF2FBF8))
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WarningVectorIcon(
                    type = if (summary.riskLevel == RiskLevel.LOW) WarningIconType.LEAF else WarningIconType.ALERT,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Hızlı Özet",
                    color = accentColor,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            SummaryRow("Durum:", summary.riskText, accentColor, p.title)
            SummaryRow("Kaynak:", summary.sourceText, p.body, p.title)
            SummaryRow("Dikkat:", summary.cautionGroups, p.body, p.title)
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, labelColor: Color, valueColor: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = labelColor, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
        Text(value, color = valueColor, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun WarningVectorIcon(type: WarningIconType, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = 1.4.dp.toPx()
        when (type) {
            WarningIconType.ALERT -> {
                val tri = Path().apply {
                    moveTo(w * 0.5f, h * 0.1f)
                    lineTo(w * 0.92f, h * 0.88f)
                    lineTo(w * 0.08f, h * 0.88f)
                    close()
                }
                drawPath(tri, tint, style = Stroke(width = sw, join = StrokeJoin.Round))
                drawLine(tint, Offset(w * 0.5f, h * 0.38f), Offset(w * 0.5f, h * 0.62f), sw, StrokeCap.Round)
                drawCircle(tint, radius = sw * 0.65f, center = Offset(w * 0.5f, h * 0.74f))
            }
            WarningIconType.DROPLET -> {
                val drop = Path().apply {
                    moveTo(w * 0.5f, h * 0.1f)
                    cubicTo(w * 0.5f, h * 0.1f, w * 0.86f, h * 0.5f, w * 0.86f, h * 0.68f)
                    cubicTo(w * 0.86f, h * 0.86f, w * 0.7f, h * 0.94f, w * 0.5f, h * 0.94f)
                    cubicTo(w * 0.3f, h * 0.94f, w * 0.14f, h * 0.86f, w * 0.14f, h * 0.68f)
                    cubicTo(w * 0.14f, h * 0.5f, w * 0.5f, h * 0.1f, w * 0.5f, h * 0.1f)
                    close()
                }
                drawPath(drop, tint, style = Stroke(width = sw, join = StrokeJoin.Round))
            }
            WarningIconType.LEAF -> {
                val leaf = Path().apply {
                    moveTo(w * 0.85f, h * 0.15f)
                    cubicTo(w * 0.35f, h * 0.15f, w * 0.15f, h * 0.45f, w * 0.2f, h * 0.8f)
                    cubicTo(w * 0.55f, h * 0.85f, w * 0.85f, h * 0.65f, w * 0.85f, h * 0.15f)
                    close()
                }
                drawPath(leaf, tint, style = Stroke(width = sw, join = StrokeJoin.Round))
                drawLine(tint, Offset(w * 0.16f, h * 0.84f), Offset(w * 0.65f, h * 0.35f), sw, StrokeCap.Round)
            }
            WarningIconType.FLAME -> {
                val flame = Path().apply {
                    moveTo(w * 0.52f, h * 0.08f)
                    cubicTo(w * 0.75f, h * 0.32f, w * 0.85f, h * 0.52f, w * 0.82f, h * 0.72f)
                    cubicTo(w * 0.78f, h * 0.88f, w * 0.64f, h * 0.94f, w * 0.5f, h * 0.94f)
                    cubicTo(w * 0.32f, h * 0.94f, w * 0.18f, h * 0.82f, w * 0.2f, h * 0.62f)
                    cubicTo(w * 0.22f, h * 0.45f, w * 0.38f, h * 0.3f, w * 0.52f, h * 0.08f)
                    close()
                }
                drawPath(flame, tint, style = Stroke(width = sw, join = StrokeJoin.Round))
            }
            WarningIconType.BIOHAZARD -> {
                drawCircle(tint, radius = w * 0.36f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(width = sw))
                drawCircle(tint, radius = w * 0.12f, center = Offset(w * 0.5f, h * 0.5f))
                drawLine(tint, Offset(w * 0.5f, h * 0.08f), Offset(w * 0.5f, h * 0.25f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.14f, h * 0.72f), Offset(w * 0.28f, h * 0.63f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.86f, h * 0.72f), Offset(w * 0.72f, h * 0.63f), sw, StrokeCap.Round)
            }
        }
    }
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

fun riskStripColor(item: ECodeEntity): Color = when (buildQuickSummary(item).riskLevel) {
    RiskLevel.HIGH -> Color(0xFFFF5252)
    RiskLevel.MODERATE -> Color(0xFFFFA726)
    RiskLevel.LOW -> Color(0xFF2ECC71)
}

@Composable
fun ECodeRowCard(item: ECodeEntity, onClick: () -> Unit, modifier: Modifier = Modifier, note: String? = null) {
    val p = LocalECodePalette.current
    val stripColor = riskStripColor(item)
    Surface(onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = p.card,
        border = BorderStroke(1.dp, p.border)) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(stripColor)
            )
            Row(
                Modifier
                    .weight(1f)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ECodeBadge(item.kod, badgeColorsFor(item, p), Modifier.widthIn(min = 60.dp), borderColor = attentionBorder(item))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(item.ad, color = p.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                    if (item.islev.isNotBlank()) Text(item.islev, color = p.accent, style = MaterialTheme.typography.labelLarge)
                    if (item.mevzuat.isNotBlank()) Text("Yasak / kısıt bilgisi var", color = Color(0xFFE07A1F), style = MaterialTheme.typography.labelMedium)
                    Text(item.kaynak, color = p.body, fontWeight = FontWeight.Normal, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    WarningTagsRow(item)
                    note?.let { Text(it, color = p.body, style = MaterialTheme.typography.labelMedium) }
                }
            }
        }
    }
}

@Composable
fun Info(title: String, body: String, highlightRisk: Boolean = false) {
    val p = LocalECodePalette.current
    val isDark = p.card == DarkPalette.card
    val cleaned = cleanNegativePhrases(body)
    val hasWarning = highlightRisk && listOf(
        "kanserojen", "yasak", "hiperaktivite", "aluminyum", "sulfit", "nitrit", "nitrat",
        "risk", "alerji", "astim", "toksik", "zarar", "uyari", "dikkat", "sinirli"
    ).any { it in cleaned }
    val isSafe = highlightRisk && !hasWarning && listOf(
        "bilinen bir yan etkisi", "yan etkisi yoktur", "guvenli", "sorun bildirilmemis", "riski yoktur", "yoktur"
    ).any { it in fold(body) }

    val borderColor = when {
        hasWarning -> if (isDark) Color(0xFFFF5252).copy(alpha = 0.5f) else Color(0xFFD32F2F).copy(alpha = 0.45f)
        isSafe -> if (isDark) Color(0xFF38E8B0).copy(alpha = 0.45f) else Color(0xFF00694F).copy(alpha = 0.4f)
        else -> p.border
    }
    val titleColor = when {
        hasWarning -> if (isDark) Color(0xFFFF6B6B) else Color(0xFFC62828)
        else -> p.accent
    }

    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = p.card,
        border = BorderStroke(1.dp, borderColor)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = titleColor, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
            Text(body, color = p.title, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
