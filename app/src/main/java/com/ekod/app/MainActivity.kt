package com.ekod.app

import android.app.Application
import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.*

class MainVm(app: Application) : AndroidViewModel(app) {
    private val repo = Repo(app)
    private val prefs = app.getSharedPreferences("ui", 0)
    var theme by mutableStateOf(prefs.getString("theme", "Açık")!!); private set
    var savedFilter by mutableStateOf(prefs.getString("quick_filter", "all")!!); private set
    var savedBlock by mutableStateOf(prefs.getString("block_id", "100_199")!!); private set
    var codes by mutableStateOf(emptyList<ECodeEntity>()); private set
    var blocks by mutableStateOf(emptyList<BlockEntity>()); private set
    var product by mutableStateOf<BarcodeProductEntity?>(null); private set
    var message by mutableStateOf<String?>(null); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    private var job: Job? = null
    init { viewModelScope.launch {
        try { repo.importIfNeeded(); codes = repo.dao.codes().sortedWith(compareBy({ it.number }, { it.codeNorm })); blocks = repo.dao.blocks() }
        catch (e: Exception) { error = "Veri yüklenemedi: ${e.message}" }
    } }
    fun pickTheme(t: String) { theme = t; prefs.edit().putString("theme", t).apply() }
    fun pickFilter(f: String) { savedFilter = f; prefs.edit().putString("quick_filter", f).apply() }
    fun pickBlock(b: String) { savedBlock = b; prefs.edit().putString("block_id", b).apply() }
    fun clearBarcodeResult() { job?.cancel(); product = null; message = null; loading = false }
    fun lookup(b: String) {
        job?.cancel(); product = null; message = null
        job = viewModelScope.launch {
            loading = true
            try { product = repo.lookup(b, codes); if (product == null) message = "Bu barkod bulunamadı." }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = "Sorgu yapılamadı. Bağlantınızı kontrol edin." }
            loading = false
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MainVm = viewModel()
            val dark = vm.theme != "Açık"
            LaunchedEffect(dark) {
                val bar = if (dark) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
                enableEdgeToEdge(bar, bar)
            }
            val palette = if (dark) DarkPalette else LightPalette
            val base = if (dark) darkColorScheme() else lightColorScheme()
            var colors = base.copy(primary = palette.accent, onPrimary = if (dark) Color(0xFF00251A) else Color.White,
                secondaryContainer = palette.natural.container, onSecondaryContainer = palette.natural.content,
                onSurface = palette.title, onSurfaceVariant = palette.body, outlineVariant = palette.border)
            if (vm.theme == "OLED") colors = colors.copy(background = Color.Black, surface = Color.Black,
                surfaceContainer = Color.Black, surfaceContainerLow = Color.Black,
                surfaceContainerHigh = palette.header, surfaceContainerHighest = palette.header)
            CompositionLocalProvider(LocalECodePalette provides palette) {
                MaterialTheme(colorScheme = colors) { App(vm) }
            }
        }
    }
}

private const val LEGAL = "Güncel mevzuat ve ADI/TWI değerleri için Türk Gıda Kodeksi ve EFSA kayıtları esas alınır. Bu uygulama bilgilendirme amaçlıdır, tıbbi tavsiye değildir."

@Composable
fun Chips(items: List<Pair<String, String>>, selected: String, pick: (String) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (id, label) -> FilterChip(id == selected, { pick(id) }, { Text(label) }, shape = RoundedCornerShape(8.dp)) }
    }

@Composable
fun ThreeDotsIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(22.dp)) {
        val r = 2.dp.toPx()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val gap = 6.dp.toPx()
        drawCircle(tint, radius = r, center = Offset(cx, cy - gap))
        drawCircle(tint, radius = r, center = Offset(cx, cy))
        drawCircle(tint, radius = r, center = Offset(cx, cy + gap))
    }
}

@Composable
fun SearchMagnifierIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(18.dp)) {
        val sw = 1.8.dp.toPx()
        val r = size.minDimension * 0.32f
        val center = Offset(size.width * 0.42f, size.height * 0.42f)
        drawCircle(tint, radius = r, center = center, style = Stroke(width = sw))
        val start = Offset(center.x + r * 0.72f, center.y + r * 0.72f)
        val end = Offset(size.width * 0.88f, size.height * 0.88f)
        drawLine(tint, start = start, end = end, strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
fun CompactSearchBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    onSearchClick: (() -> Unit)? = null
) {
    val p = LocalECodePalette.current
    var focused by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp),
        shape = RoundedCornerShape(8.dp),
        color = p.card,
        border = BorderStroke(1.dp, if (focused) p.accent else p.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.title),
                cursorBrush = SolidColor(p.accent),
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                color = p.body,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                }
            )

            if (value.isNotEmpty()) {
                Surface(
                    onClick = { onValueChange("") },
                    shape = CircleShape,
                    color = p.body.copy(alpha = 0.14f),
                    modifier = Modifier.size(22.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("✕", color = p.body, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            IconButton(
                onClick = { onSearchClick?.invoke() },
                enabled = onSearchClick != null,
                modifier = Modifier.size(32.dp)
            ) {
                SearchMagnifierIcon(tint = if (onSearchClick != null) p.accent else p.body)
            }
        }
    }
}

data class SelectorOption(
    val id: String,
    val buttonLabel: String,
    val title: String,
    val subtitle: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheetButton(
    prefix: String,
    sheetTitle: String,
    options: List<SelectorOption>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalECodePalette.current
    var showSheet by remember { mutableStateOf(false) }
    val current = options.find { it.id == selectedId } ?: options.firstOrNull()
    val isActive = selectedId != options.firstOrNull()?.id

    Surface(
        onClick = { showSheet = true },
        shape = RoundedCornerShape(8.dp),
        color = if (isActive) p.accent.copy(alpha = 0.14f) else p.card,
        border = BorderStroke(1.dp, if (isActive) p.accent else p.border),
        modifier = modifier.height(44.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = prefix,
                    color = p.body,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
                Text(
                    text = current?.buttonLabel ?: "",
                    color = if (isActive) p.accent else p.title,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "▾",
                color = if (isActive) p.accent else p.body,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            containerColor = p.header,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = sheetTitle,
                    color = p.title,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
                options.forEach { opt ->
                    val itemSelected = opt.id == selectedId
                    Surface(
                        onClick = {
                            onSelect(opt.id)
                            showSheet = false
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = if (itemSelected) p.accent.copy(alpha = 0.14f) else p.card,
                        border = BorderStroke(1.dp, if (itemSelected) p.accent else p.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = opt.title,
                                    color = if (itemSelected) p.accent else p.title,