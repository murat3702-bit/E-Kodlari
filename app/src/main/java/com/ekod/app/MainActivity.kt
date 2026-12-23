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
        items.forEach { (id, label) -> FilterChip(id == selected, { pick(id) }, { Text(label) }, shape = CircleShape) }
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
            .height(44.dp),
        shape = CircleShape,
        color = p.card,
        border = BorderStroke(1.dp, if (focused) p.accent else p.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 6.dp),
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
                    modifier = Modifier.size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("✕", color = p.body, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            IconButton(
                onClick = { onSearchClick?.invoke() },
                enabled = onSearchClick != null,
                modifier = Modifier.size(34.dp)
            ) {
                SearchMagnifierIcon(tint = if (onSearchClick != null) p.accent else p.body)
            }
        }
    }
}

@Composable
fun FilterDropdown(
    prefix: String,
    items: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalECodePalette.current
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = items.find { it.first == selected }?.second ?: ""
    val isActive = selected != items.firstOrNull()?.first

    Box(modifier) {
        Surface(
            onClick = { expanded = true },
            shape = CircleShape,
            color = if (isActive) p.accent.copy(alpha = 0.14f) else p.card,
            border = BorderStroke(1.dp, if (isActive) p.accent else p.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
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
                        text = currentLabel,
                        color = if (isActive) p.accent else p.title,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "▼",
                    color = if (isActive) p.accent else p.body,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(14.dp),
            containerColor = p.header
        ) {
            items.forEach { (id, label) ->
                val itemSelected = id == selected
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            color = if (itemSelected) p.accent else p.title,
                            fontWeight = if (itemSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        onSelect(id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun App(vm: MainVm) {
    var tab by rememberSaveable { mutableStateOf("kod") }
    var query by rememberSaveable { mutableStateOf("") }
    var quickFilter by rememberSaveable { mutableStateOf("all") }
    var block by rememberSaveable { mutableStateOf("100_199") }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var settings by remember { mutableStateOf(false) }
    var barcode by rememberSaveable { mutableStateOf("") }
    var scan by rememberSaveable { mutableStateOf(false) }
    var focusAsk by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusAsk) { if (focusAsk > 0) { delay(200); focus.requestFocus() } }
    val selected = vm.codes.find { it.kod == detail }

    BackHandler(enabled = selected != null) {
        detail = null
    }

    BackHandler(enabled = selected == null && !scan && !settings && tab == "barkod") {
        if (vm.product != null || vm.message != null) {
            vm.clearBarcodeResult()
        } else {
            tab = "kod"
        }
    }

    BackHandler(enabled = selected == null && !scan && !settings && tab == "kod" && (query.isNotEmpty() || quickFilter != "all")) {
        if (query.isNotEmpty()) {
            query = ""
        } else {
            quickFilter = "all"
        }
    }

    BackHandler(enabled = selected == null && !scan && !settings && tab == "kod" && query.isEmpty() && quickFilter == "all" && block != "100_199") {
        block = "100_199"
    }

    val filterOptions = listOf(
        "all" to "Tümü",
        "risky" to "Sadece Riskliler",
        "natural" to "Doğal",
        "synthetic" to "Sentetik",
        "animal" to "Hayvansal / Hassasiyet"
    )

    val blockOptions = remember(vm.blocks) {
        listOf("all_blocks" to "Tüm Aralıklar") + vm.blocks.map { it.id to "${it.aralik} (${it.title})" }
    }

    Scaffold { pad ->
        LazyColumn(Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize(),
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            vm.error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            if (selected != null) {
                item { TextButton({ detail = null }) { Text("Geri") } }
                item {
                    val p = LocalECodePalette.current
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ECodeBadge(selected.kod, badgeColorsFor(selected, p), borderColor = attentionBorder(selected))
                        WarningTagsRow(selected)
                        Text(selected.ad, color = p.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                item { QuickSummaryCard(selected) }
                item { Info("Kaynak", selected.kaynak) }
                item { Info("Kısa vade", selected.kisaVade, highlightRisk = true) }
                item { Info("Uzun vade", selected.uzunVade, highlightRisk = true) }
                item { Info("Alerji ve kanserojenlik", selected.alerji, highlightRisk = true) }
                if (tab == "barkod") vm.product?.takeIf { it.alerjen.isNotBlank() }?.let {
                    item { Info("Ürün alerjen uyarısı", it.alerjen, highlightRisk = true) }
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
                        IconButton(onClick = { settings = true }) {
                            ThreeDotsIcon(tint = p.accent)
                        }
                    }
                }
                if (tab == "kod") {
                    item {
                        CompactSearchBox(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = "Kod, ad, kaynak veya risk ara",
                            modifier = Modifier.focusRequester(focus),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterDropdown(
                                prefix = "Filtre",
                                items = filterOptions,
                                selected = quickFilter,
                                onSelect = { newFilter ->
                                    quickFilter = newFilter
                                    if (newFilter != "all" && block != "all_blocks") {
                                        block = "all_blocks"
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FilterDropdown(
                                prefix = "Kod Aralığı",
                                items = blockOptions,
                                selected = block,
                                onSelect = { newBlock ->
                                    block = newBlock
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (query.isBlank() && quickFilter == "all" && block != "all_blocks") {
                        vm.blocks.find { it.id == block }?.let { item { ECodeHeaderCard(it.title, it.note) } }
                    }

                    val baseList = if (query.isNotBlank()) {
                        searchCodes(query, vm.codes, vm.blocks)
                    } else if (block == "all_blocks") {
                        vm.codes
                    } else {
                        vm.codes.filter { it.blockId == block }
                    }

                    val list = when (quickFilter) {
                        "risky" -> baseList.filter { isRiskyCode(it) }
                        "natural" -> baseList.filter { isNaturalCode(it) }
                        "synthetic" -> baseList.filter { isSyntheticCode(it) }
                        "animal" -> baseList.filter { isAnimalSensitive(it) }
                        else -> baseList
                    }

                    if (list.isEmpty()) {
                        item { Text("Bu filtreye uygun E kodu bulunamadı.") }
                    }
                    items(list, key = { it.kod }) { ECodeRowCard(it, onClick = { detail = it.kod }) }
                } else {
                    item {
                        CompactSearchBox(
                            value = barcode,
                            onValueChange = { barcode = it.filter(Char::isDigit).take(14) },
                            placeholder = "Barkod numarası",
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
                    }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ vm.lookup(barcode) }, enabled = barcode.length >= 8 && !vm.loading) { Text("Sorgula") }
                        OutlinedButton({ scan = true }) { Text("Kamerayla tara") }
                    } }
                    if (vm.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    vm.message?.let { item { Text(it) } }
                    item { TextButton({ tab = "kod"; query = ""; focusAsk++ }) { Text("E kodu ile ara") } }
                    vm.product?.let { p ->
                        item { Info(p.ad.ifBlank { "Adsız ürün" }, "${p.marka}\nBarkod: ${p.barkod}") }
                        item { Info("Ürün alerjen uyarısı", p.alerjen.ifBlank { "Kayıtta alerjen bilgisi yok. Ambalajı kontrol edin." }, highlightRisk = p.alerjen.isNotBlank()) }
                        if (p.eslesme.isBlank()) item { Text("Kayıtta katkı etiketi yok. Bu, üründe katkı olmadığı anlamına gelmez.") }
                        p.eslesme.lines().filter { it.isNotBlank() }.forEach { line ->
                            val (tag, status, kods) = line.split("|")
                            val label = tag.substringAfter(':').uppercase(java.util.Locale.ROOT)
                            if (status == UNVERIFIED) item { Info(label, UNVERIFIED) }
                            else kods.split(";").forEach { k ->
                                vm.codes.find { it.kod == k }?.let { c ->
                                    item { ECodeRowCard(c, onClick = { detail = k }, note = if (status == "tam") "Etiket: $label" else "Etiket: $label (ana koddan yaklaşık eşleşme)") }
                                }
                            }
                        }
                        item { Text("Ürün verisi: Open Food Facts (ODbL)", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
    if (scan) Scanner(
        onCode = { scan = false; barcode = it; vm.lookup(it) },
        onClose = { scan = false; focusAsk++ })
    if (settings) AlertDialog({ settings = false }, confirmButton = { TextButton({ settings = false }) { Text("Kapat") } },
        title = { Text("Ayarlar") }, text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Chips(listOf("Açık", "Koyu", "OLED").map { it to it }, vm.theme) { vm.pickTheme(it) }
            Text(LEGAL)
        } })
}
