package com.ekod.app

import android.app.Application
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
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
    var overrides by mutableStateOf<Map<String, BarcodeOverrideEntity>>(emptyMap()); private set
    var product by mutableStateOf<BarcodeProductEntity?>(null); private set
    var message by mutableStateOf<String?>(null); private set
    var backupStatus by mutableStateOf<String?>(null); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    private var job: Job? = null

    init {
        viewModelScope.launch {
            try {
                repo.importIfNeeded()
                codes = repo.dao.codes().sortedWith(compareBy({ it.number }, { it.codeNorm }))
                blocks = repo.dao.blocks()
                refreshOverrides()
            } catch (e: Exception) {
                error = "Veri yüklenemedi: ${e.message}"
            }
        }
    }

    private suspend fun refreshOverrides() {
        overrides = repo.dao.overrides().associateBy { it.barkod }
    }

    fun pickTheme(t: String) { theme = t; prefs.edit().putString("theme", t).apply() }
    fun pickFilter(f: String) { savedFilter = f; prefs.edit().putString("quick_filter", f).apply() }
    fun pickBlock(b: String) { savedBlock = b; prefs.edit().putString("block_id", b).apply() }
    fun clearBarcodeResult() { job?.cancel(); product = null; message = null; loading = false }
    fun clearBackupStatus() { backupStatus = null }

    fun lookup(b: String, forceRefresh: Boolean = false) {
        job?.cancel(); product = null; message = null
        job = viewModelScope.launch {
            loading = true
            try {
                product = repo.lookup(b, codes, forceRefresh = forceRefresh)
                if (product == null) message = "Bu barkod bulunamadı."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Sorgu yapılamadı. Bağlantınızı kontrol edin."
            }
            loading = false
        }
    }

    fun saveOverride(barcode: String, ad: String, icindekiler: String, alerjen: String) {
        viewModelScope.launch {
            val ov = repo.saveOverride(barcode, ad, icindekiler, alerjen)
            refreshOverrides()
            product?.takeIf { it.barkod == barcode }?.let { current ->
                product = applyOverride(current, ov)
            }
            backupStatus = "Yerel düzeltme kaydedildi ve yedeklendi."
        }
    }

    fun removeOverride(barcode: String) {
        viewModelScope.launch {
            repo.removeOverride(barcode)
            refreshOverrides()
            if (product?.barkod == barcode) {
                lookup(barcode)
            }
            backupStatus = "Yerel düzeltme kaldırıldı."
        }
    }

    fun exportOverridesToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val json = repo.exportOverridesJson()
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                backupStatus = "Düzeltmeler dışa aktarıldı (${overrides.size} kayıt)."
            } catch (_: Exception) {
                backupStatus = "Dışa aktarma başarısız oldu."
            }
        }
    }

    fun importOverridesFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val json = getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                    input.reader(Charsets.UTF_8).readText()
                }.orEmpty()
                val count = repo.importOverridesJson(json)
                refreshOverrides()
                product?.let { current ->
                    overrides[current.barkod]?.let { ov -> product = applyOverride(current, ov) }
                }
                backupStatus = if (count > 0) "$count düzeltme geri yüklendi." else "Yedek dosyasında kayıt bulunamadı."
            } catch (_: Exception) {
                backupStatus = "Geri yükleme başarısız oldu."
            }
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
            var colors = base.copy(
                primary = palette.accent, onPrimary = if (dark) Color(0xFF00251A) else Color.White,
                secondaryContainer = palette.natural.container, onSecondaryContainer = palette.natural.content,
                onSurface = palette.title, onSurfaceVariant = palette.body, outlineVariant = palette.border
            )
            if (vm.theme == "OLED") colors = colors.copy(
                background = Color.Black, surface = Color.Black,
                surfaceContainer = Color.Black, surfaceContainerLow = Color.Black,
                surfaceContainerHigh = palette.header, surfaceContainerHighest = palette.header
            )
            CompositionLocalProvider(LocalECodePalette provides palette) {
                MaterialTheme(colorScheme = colors) { App(vm) }
            }
        }
    }
}

private const val LEGAL = "Güncel mevzuat ve ADI/TWI değerleri için Türk Gıda Kodeksi ve EFSA kayıtları esas alınır. Bu uygulama bilgilendirme amaçlıdır, tıbbi tavsiye değildir."

@Composable
fun Chips(items: List<Pair<String, String>>, selected: String, pick: (String) -> Unit) {
    val p = LocalECodePalette.current
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { (id, label) ->
            val active = id == selected
            FilterChip(
                selected = active,
                onClick = { pick(id) },
                label = {
                    Text(
                        label,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                },
                shape = RoundedCornerShape(8.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = p.card,
                    labelColor = p.body.copy(alpha = 0.72f),
                    selectedContainerColor = p.accent.copy(alpha = 0.14f),
                    selectedLabelColor = p.accent
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = active,
                    borderColor = p.body.copy(alpha = 0.35f),
                    selectedBorderColor = p.accent,
                    borderWidth = 1.dp,
                    selectedBorderWidth = 1.2.dp
                )
            )
        }
    }
}

@Composable
fun SettingsGearIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(22.dp)) {
        val sw = 1.9.dp.toPx()
        val c = Offset(size.width / 2f, size.height / 2f)
        val outerR = size.minDimension * 0.31f
        val innerR = size.minDimension * 0.13f
        drawCircle(tint, radius = innerR, center = c, style = Stroke(width = sw))
        for (i in 0 until 6) {
            val angle = Math.toRadians((i * 60).toDouble())
            val cos = Math.cos(angle).toFloat()
            val sin = Math.sin(angle).toFloat()
            val p1 = Offset(c.x + cos * (outerR - 1.dp.toPx()), c.y + sin * (outerR - 1.dp.toPx()))
            val p2 = Offset(c.x + cos * (outerR + 2.4.dp.toPx()), c.y + sin * (outerR + 2.4.dp.toPx()))
            drawLine(tint, start = p1, end = p2, strokeWidth = sw * 1.4f, cap = StrokeCap.Round)
        }
        drawCircle(tint, radius = outerR, center = c, style = Stroke(width = sw * 0.85f))
    }
}

@Composable
fun HomeNavIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(22.dp)) {
        val sw = 2.dp.toPx()
        val w = size.width
        val h = size.height
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.18f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.18f)
            lineTo(w * 0.82f, h * 0.48f)
            lineTo(w * 0.82f, h * 0.82f)
            lineTo(w * 0.18f, h * 0.82f)
            close()
        }
        drawPath(path, color = tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawLine(
            tint,
            start = Offset(w * 0.50f, h * 0.62f),
            end = Offset(w * 0.50f, h * 0.78f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun BarcodeFrameIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(26.dp)) {
        val sw = 2.4.dp.toPx()
        val w = size.width
        val h = size.height
        val r = 5.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.14f, h * 0.16f),
            size = androidx.compose.ui.geometry.Size(w * 0.72f, h * 0.68f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
            style = Stroke(width = sw)
        )
        drawLine(
            tint,
            start = Offset(w * 0.24f, h * 0.50f),
            end = Offset(w * 0.76f, h * 0.50f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun FloatingBottomBar(
    activeTab: String,
    onHome: () -> Unit,
    onScan: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalECodePalette.current
    val isDark = p.card == DarkPalette.card
    val barColor = if (isDark) Color(0xFF141816) else Color(0xFFF4F6F5)
    val inactiveTint = p.body.copy(alpha = 0.72f)
    val activeTint = p.accent

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            shape = RoundedCornerShape(28.dp),
            color = barColor,
            border = BorderStroke(1.dp, p.border.copy(alpha = 0.85f)),
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val homeActive = activeTab == "kod"
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onHome)
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    HomeNavIcon(tint = if (homeActive) activeTint else inactiveTint)
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (homeActive) activeTint else Color.Transparent)
                    )
                }

                val scanActive = activeTab == "barkod"
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onScan)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = CircleShape,
                        color = activeTint
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            BarcodeFrameIcon(tint = if (isDark) Color(0xFF0A1410) else Color.White)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(if (scanActive) activeTint else Color.Transparent)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onSettings)
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SettingsGearIcon(tint = inactiveTint)
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color.Transparent)
                    )
                }
            }
        }
    }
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
                SearchMagnifierIcon(tint = if (onSearchClick != null) p.title else p.body)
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
        color = if (isActive) p.title.copy(alpha = 0.10f) else p.card,
        border = BorderStroke(1.dp, if (isActive) p.title.copy(alpha = 0.45f) else p.border),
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
                    color = p.title,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "▾",
                color = p.body,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    if (showSheet) {
        SelectorOptionSheet(
            title = sheetTitle,
            options = options,
            selectedId = selectedId,
            onSelect = onSelect,
            onDismiss = { showSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectorOptionSheet(
    title: String,
    options: List<SelectorOption>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalECodePalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                text = title,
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
                        onDismiss()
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
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            opt.subtitle?.let { sub ->
                                Text(
                                    text = sub,
                                    color = p.body,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        if (itemSelected) {
                            Text(
                                text = "✓",
                                color = p.title,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun App(vm: MainVm) {
    var tab by rememberSaveable { mutableStateOf("kod") }
    var query by rememberSaveable { mutableStateOf("") }
    val quickFilter = vm.savedFilter
    val block = vm.savedBlock
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var settings by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<BarcodeProductEntity?>(null) }
    var barcode by rememberSaveable { mutableStateOf("") }
    var scan by rememberSaveable { mutableStateOf(false) }
    var focusAsk by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusAsk) { if (focusAsk > 0) { delay(200); focus.requestFocus() } }
    val selected = vm.codes.find { it.kod == detail }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(vm::exportOverridesToUri) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(vm::importOverridesFromUri) }

    BackHandler(enabled = selected != null) {
        detail = null
        query = ""
    }

    BackHandler(enabled = selected == null && !scan && !settings && editTarget == null && tab == "barkod") {
        if (vm.product != null || vm.message != null) {
            vm.clearBarcodeResult()
        } else {
            tab = "kod"
        }
    }

    BackHandler(enabled = selected == null && !scan && !settings && editTarget == null && tab == "kod" && query.isNotEmpty()) {
        query = ""
    }

    val blockOptions = remember(vm.blocks) {
        listOf(
            SelectorOption("all_blocks", "Tümü", "Tümü", "E100 – E1599 arası tüm kodlar")
        ) + vm.blocks.map {
            SelectorOption(
                id = it.id,
                buttonLabel = it.aralik,
                title = it.aralik,
                subtitle = it.title
            )
        }
    }

    Scaffold(
        bottomBar = {
            if (selected == null && !scan) {
                FloatingBottomBar(
                    activeTab = tab,
                    onHome = { tab = "kod" },
                    onScan = { tab = "barkod"; scan = true },
                    onSettings = { vm.clearBackupStatus(); settings = true }
                )
            }
        }
    ) { pad ->
        val listState = rememberSaveable(query, saver = LazyListState.Saver) { LazyListState() }
        val detailState = rememberSaveable(detail, saver = LazyListState.Saver) { LazyListState() }
        LazyColumn(
            state = if (selected != null) detailState else listState,
            modifier = Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize(),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            vm.error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            if (selected != null) {
                item { TextButton({ detail = null; query = "" }) { Text("Geri") } }
                item {
                    val p = LocalECodePalette.current
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ECodeBadge(selected.kod, badgeColorsFor(selected, p), borderColor = attentionBorder(selected))
                        WarningTagsRow(selected)
                        Text(selected.ad, color = p.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                item { QuickSummaryCard(selected) }
                if (selected.mevzuat.isNotBlank()) item { Info("Yasak ve kısıtlamalar", selected.mevzuat) }
                if (selected.islev.isNotBlank()) item { Info("İşlevi", selected.islev) }
                item { Info("Kaynak", selected.kaynak) }
                if (selected.dosya.isNotBlank()) item { Info("Kullanım ve özellik (gidakodlari.json)", selected.dosya) }
                item { Info("Kısa vade", selected.kisaVade, highlightRisk = true) }
                item { Info("Uzun vade", selected.uzunVade, highlightRisk = true) }
                item { Info("Alerji ve kanserojenlik", selected.alerji, highlightRisk = true) }
                if (tab == "barkod") vm.product?.let { allergenSummary(it) }?.takeIf { it.isNotBlank() }?.let {
                    item { Info("Ürün alerjen uyarısı", it, highlightRisk = true) }
                }
                item { Text(LEGAL, style = MaterialTheme.typography.bodySmall) }
            } else {
                item {
                    val p = LocalECodePalette.current
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.weight(1f)) { Chips(listOf("kod" to "E kodları", "barkod" to "Barkod"), tab) { tab = it } }
                        IconButton(onClick = { vm.clearBackupStatus(); settings = true }) {
                            ThreeDotsIcon(tint = p.title)
                        }
                    }
                }
                if (tab == "kod") {
                    item {
                        val p = LocalECodePalette.current
                        var showBlockSheet by remember { mutableStateOf(false) }
                        val currentBlock = blockOptions.find { it.id == block } ?: blockOptions.firstOrNull()
                        val blockActive = block != "all_blocks"
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = p.card,
                            border = BorderStroke(1.dp, p.border.copy(alpha = 0.85f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SearchMagnifierIcon(tint = p.body, modifier = Modifier.size(18.dp))
                                Box(Modifier.weight(1f)) {
                                    BasicTextField(
                                        value = query,
                                        onValueChange = { query = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.title),
                                        cursorBrush = SolidColor(p.accent),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                                        decorationBox = { inner ->
                                            if (query.isEmpty()) {
                                                Text(
                                                    "Kod, ad veya kaynak ara",
                                                    color = p.body,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            inner()
                                        }
                                    )
                                }
                                if (query.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { query = "" }
                                            .padding(4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("✕", color = p.body, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                Surface(
                                    onClick = { showBlockSheet = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (blockActive) p.title.copy(alpha = 0.10f) else p.header,
                                    border = BorderStroke(1.dp, if (blockActive) p.title.copy(alpha = 0.45f) else p.border),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = currentBlock?.buttonLabel ?: "Tümü",
                                            color = p.title,
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "▾",
                                            color = p.body,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                        if (showBlockSheet) {
                            SelectorOptionSheet(
                                title = "Kod Aralığı Seçin",
                                options = blockOptions,
                                selectedId = block,
                                onSelect = { newBlock -> vm.pickBlock(newBlock) },
                                onDismiss = { showBlockSheet = false }
                            )
                        }
                    }

                    if (query.isBlank() && block != "all_blocks") {
                        vm.blocks.find { it.id == block }?.let { item { ECodeHeaderCard(it.title, it.note) } }
                    }

                    val list = if (query.isNotBlank()) {
                        searchCodes(query, vm.codes, vm.blocks)
                    } else if (block == "all_blocks") {
                        vm.codes
                    } else {
                        vm.codes.filter { it.blockId == block }
                    }

                    if (list.isEmpty()) {
                        item { Text("Bu filtreye uygun E kodu bulunamadı.") }
                    }
                    items(list, key = { it.kod }) { ECodeRowCard(it, onClick = { detail = it.kod }) }
                } else {
                    item {
                        val p = LocalECodePalette.current
                        val canSearch = barcode.length >= 8 && !vm.loading
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = p.card,
                            border = BorderStroke(1.dp, p.border)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CompactSearchBox(
                                    value = barcode,
                                    onValueChange = { barcode = it.filter(Char::isDigit).take(14) },
                                    placeholder = "Barkod numarası (8–14 hane)",
                                    modifier = Modifier.focusRequester(focus),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Search
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            if (barcode.length >= 8 && !vm.loading) vm.lookup(barcode)
                                        }
                                    ),
                                    onSearchClick = if (barcode.length >= 8 && !vm.loading) {
                                        { vm.lookup(barcode) }
                                    } else null
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = { if (canSearch) vm.lookup(barcode) },
                                            enabled = canSearch,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(
                                                if (canSearch) 1.2.dp else 1.dp,
                                                if (canSearch) p.accent else p.body.copy(alpha = 0.35f)
                                            ),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (canSearch) p.accent.copy(alpha = 0.14f) else p.card,
                                                contentColor = if (canSearch) p.accent else p.body.copy(alpha = 0.55f),
                                                disabledContainerColor = p.card,
                                                disabledContentColor = p.body.copy(alpha = 0.45f)
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                            modifier = Modifier.weight(1f).height(40.dp)
                                        ) {
                                            Text("Sorgula", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                                        }
                                        OutlinedButton(
                                            onClick = { scan = true },
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, p.body.copy(alpha = 0.35f)),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = p.card,
                                                contentColor = p.body.copy(alpha = 0.72f)
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                            modifier = Modifier.weight(1.35f).height(40.dp)
                                        ) {
                                            Text("Kamerayla tara", maxLines = 1, softWrap = false, fontWeight = FontWeight.Normal)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { tab = "kod"; query = ""; focusAsk++ },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, p.body.copy(alpha = 0.35f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = p.card,
                                            contentColor = p.body.copy(alpha = 0.72f)
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier.fillMaxWidth().height(36.dp)
                                    ) {
                                        Text("E kodu listesinde ara", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                    if (vm.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    vm.message?.let { item { Info("Bilgi", it) } }
                    if (vm.product == null && !vm.loading && vm.message == null) {
                        item {
                            Info(
                                "Barkod ile hızlı kontrol",
                                "8–14 haneli barkod girin veya kamerayla tarayın. Sorgulanan ürünler cihazda kalıcı saklanır ve yerel düzeltmeleriniz korunur."
                            )
                        }
                    }
                    vm.product?.let { p ->
                        val hasOverride = vm.overrides.containsKey(p.barkod)
                        item {
                            val sub = buildString {
                                if (p.marka.isNotBlank()) append(p.marka).append('\n')
                                append("Barkod: ").append(p.barkod)
                                if (hasOverride) append("\nYerel düzeltme aktif")
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Info(p.ad.ifBlank { "Adsız ürün" }, sub)
                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    TextButton(onClick = { editTarget = p }) { Text("Düzenle", maxLines = 1, softWrap = false) }
                                    TextButton(
                                        enabled = !vm.loading,
                                        onClick = { vm.lookup(p.barkod, forceRefresh = true) }
                                    ) { Text("Veriyi tazele", maxLines = 1, softWrap = false) }
                                    if (hasOverride) {
                                        TextButton(onClick = { vm.removeOverride(p.barkod) }) { Text("Orijinale dön", maxLines = 1, softWrap = false) }
                                    }
                                }
                            }
                        }
                        item {
                            val a = allergenSummary(p)
                            Info("Ürün alerjen uyarısı", a.ifBlank { "Kayıtta alerjen bilgisi yok. Ambalajı kontrol edin." }, highlightRisk = a.isNotBlank())
                        }
                        item { Info("İçindekiler", p.icindekiler.ifBlank { "Kayıtta içindekiler metni yok. Ambalajı kontrol edin." }) }
                        item { Info("Besin değerleri (100 g / 100 ml)", p.besin.ifBlank { "Kayıtta besin değeri yok." }) }
                        if (p.eslesme.isBlank()) item { Text("Kayıtta katkı etiketi yok. Bu, üründe katkı olmadığı anlamına gelmez.") }
                        val additives = groupAdditives(p.eslesme, vm.codes)
                        items(additives.cards, key = { "urun-${it.item.kod}" }) { card ->
                            val note = "Etiket: ${card.labels.joinToString(", ")}" +
                                if (card.exact) "" else " (ana koddan yaklaşık eşleşme)"
                            ECodeRowCard(card.item, onClick = { detail = card.item.kod }, note = note)
                        }
                        additives.ambiguous.forEach { (label, options) ->
                            item { Info("$label: tür belirtilmemiş", "Olası kayıtlar: ${options.joinToString(", ") { it.kod }}. Ambalajdan kontrol edin.") }
                        }
                        if (additives.unverified.isNotEmpty()) item {
                            Info("Doğrulanamayan katkılar", "Dikkat: ${additives.unverified.joinToString(", ")} uygulamadaki listede bulunamadı. Güvenli olduğu anlamına gelmez.", highlightRisk = true)
                        }
                        item { Text("Ürün verisi: Open Food Facts (ODbL)", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }

    editTarget?.let { target ->
        var editName by remember(target.barkod) { mutableStateOf(target.ad) }
        var editIngredients by remember(target.barkod) { mutableStateOf(target.icindekiler) }
        var editAllergens by remember(target.barkod) { mutableStateOf(target.alerjen) }
        AlertDialog(
            onDismissRequest = { editTarget = null },
            title = { Text("Ürünü Düzenle (${target.barkod})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Ad") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editIngredients,
                        onValueChange = { editIngredients = it },
                        label = { Text("İçindekiler") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editAllergens,
                        onValueChange = { editAllergens = it },
                        label = { Text("Alerjen") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.saveOverride(target.barkod, editName, editIngredients, editAllergens)
                        editTarget = null
                    }
                ) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { editTarget = null }) { Text("İptal") }
            }
        )
    }

    if (scan) Scanner(
        onCode = { scan = false; barcode = it; vm.lookup(it) },
        onClose = { scan = false; focusAsk++ }
    )

    if (settings) {
        val p = LocalECodePalette.current
        AlertDialog(
            onDismissRequest = { settings = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(20.dp),
            containerColor = p.header,
            title = {
                Text(
                    text = "Ayarlar",
                    color = p.title,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = p.card,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Görünüm",
                                color = p.title,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("Açık", "Koyu", "OLED").forEach { mode ->
                                    val selectedMode = vm.theme == mode
                                    FilterChip(
                                        selected = selectedMode,
                                        onClick = { vm.pickTheme(mode) },
                                        label = {
                                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = mode,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = if (selectedMode) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = p.card,
                                            labelColor = p.body.copy(alpha = 0.72f),
                                            selectedContainerColor = p.accent.copy(alpha = 0.14f),
                                            selectedLabelColor = p.accent
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selectedMode,
                                            borderColor = p.body.copy(alpha = 0.35f),
                                            selectedBorderColor = p.accent,
                                            borderWidth = 1.dp,
                                            selectedBorderWidth = 1.2.dp
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = p.card,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Yedekleme",
                                    color = p.title,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = p.title.copy(alpha = 0.10f)
                                ) {
                                    Text(
                                        text = "${vm.overrides.size} kayıt",
                                        color = p.title,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { exportLauncher.launch("ekod_overrides.json") },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, p.title.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth().height(44.dp)
                                ) {
                                    Text(
                                        text = "Düzeltmeleri Yedekle",
                                        color = p.title,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, p.border),
                                    modifier = Modifier.fillMaxWidth().height(44.dp)
                                ) {
                                    Text(
                                        text = "Geri Yükle",
                                        color = p.title,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            vm.backupStatus?.let { status ->
                                Text(
                                    text = status,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.title
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = p.card.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(LEGAL, style = MaterialTheme.typography.bodySmall, color = p.body, softWrap = true)
                                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Yapım Murat BOSTANCI®",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.body,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${BuildConfig.BUILD_YEAR} · Ver. ${BuildConfig.APP_VERSION_NAME}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.body,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { settings = false }) {
                    Text("Kapat", color = p.title, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}