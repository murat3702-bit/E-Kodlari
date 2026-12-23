package com.ekod.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode

@Composable
fun Scanner(onCode: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val p = LocalECodePalette.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) granted = true else onClose() }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
    if (!granted) return

    var torchOn by remember { mutableStateOf(false) }
    var manualBarcode by remember { mutableStateOf("") }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        val owner = LocalLifecycleOwner.current
        val controller = remember { LifecycleCameraController(ctx) }

        LaunchedEffect(torchOn) {
            controller.enableTorch(torchOn)
        }

        DisposableEffect(owner) {
            val scanner = BarcodeScanning.getClient(
                BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(
                        Barcode.FORMAT_EAN_13,
                        Barcode.FORMAT_EAN_8,
                        Barcode.FORMAT_UPC_A,
                        Barcode.FORMAT_UPC_E,
                        Barcode.FORMAT_QR_CODE,
                        Barcode.FORMAT_DATA_MATRIX
                    )
                    .build()
            )
            val main = ContextCompat.getMainExecutor(ctx)
            var done = false
            controller.setImageAnalysisAnalyzer(main, MlKitAnalyzer(listOf(scanner), ImageAnalysis.COORDINATE_SYSTEM_ORIGINAL, main) { result ->
                val code = result.getValue(scanner)?.firstNotNullOfOrNull { it.rawValue }
                if (code != null && !done) {
                    done = true
                    controller.enableTorch(false)
                    onCode(code)
                }
            })
            controller.bindToLifecycle(owner)
            onDispose {
                controller.enableTorch(false)
                controller.clearImageAnalysisAnalyzer()
                controller.unbind()
                scanner.close()
            }
        }

        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Column(Modifier.fillMaxSize()) {
                // Üst Bölüm: Tam Genişlik Kamera Önizleme + Köşe Çizgileri + Merkez Barkod İkonu + Flaş Butonu
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.58f)
                ) {
                    AndroidView(
                        factory = { PreviewView(it).apply { this.controller = controller } },
                        modifier = Modifier.fillMaxSize()
                    )

                    // 4 Köşeli Yuvarlatılmış Çerçeve ve Ortadaki Barkod Kılavuzu
                    ViewfinderCornersAndGuide(Modifier.fillMaxSize())

                    // Sağ Altta Flaş (El Feneri) Butonu
                    Surface(
                        onClick = { torchOn = !torchOn },
                        shape = CircleShape,
                        color = if (torchOn) Color(0xFF38E8B0).copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.75f)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(20.dp)
                            .size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            FlashBoltIcon(
                                tint = if (torchOn) Color(0xFF00251A) else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Alt Bölüm: Yuvarlatılmış Üst Köşeli Kart (Elle Barkod Girişi + Kapat)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.42f),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = p.card
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "E-Kod Rehberi",
                            color = p.title,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge
                        )

                        Text(
                            text = "Bir barkod tarayın veya numarasını girin",
                            color = p.body,
                            style = MaterialTheme.typography.bodyMedium
                        )

                        OutlinedTextField(
                            value = manualBarcode,
                            onValueChange = { manualBarcode = it.filter(Char::isDigit).take(14) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            placeholder = { Text("Barkod numarasını girin") },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Search
                            ),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (manualBarcode.length >= 8) {
                                        onCode(manualBarcode)
                                    }
                                }
                            ),
                            trailingIcon = {
                                if (manualBarcode.length >= 8) {
                                    TextButton(onClick = { onCode(manualBarcode) }) {
                                        Text("Ara", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        )

                        Spacer(Modifier.weight(1f))

                        TextButton(onClick = onClose) {
                            Text("Kapat", color = p.body)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewfinderCornersAndGuide(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val padX = 36.dp.toPx()
        val padY = 44.dp.toPx()
        val left = padX
        val top = padY
        val right = size.width - padX
        val bottom = size.height - padY
        val cornerRadius = 22.dp.toPx()
        val armLen = 38.dp.toPx()
        val strokeWidth = 3.dp.toPx()
        val cornerColor = Color.White.copy(alpha = 0.85f)

        // Sol Üst Köşe
        val topLeft = Path().apply {
            moveTo(left, top + cornerRadius + armLen)
            lineTo(left, top + cornerRadius)
            quadraticTo(left, top, left + cornerRadius, top)
            lineTo(left + cornerRadius + armLen, top)
        }
        drawPath(topLeft, cornerColor, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Sağ Üst Köşe
        val topRight = Path().apply {
            moveTo(right - cornerRadius - armLen, top)
            lineTo(right - cornerRadius, top)
            quadraticTo(right, top, right, top + cornerRadius)
            lineTo(right, top + cornerRadius + armLen)
        }
        drawPath(topRight, cornerColor, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Sol Alt Köşe
        val bottomLeft = Path().apply {
            moveTo(left, bottom - cornerRadius - armLen)
            lineTo(left, bottom - cornerRadius)
            quadraticTo(left, bottom, left + cornerRadius, bottom)
            lineTo(left + cornerRadius + armLen, bottom)
        }
        drawPath(bottomLeft, cornerColor, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Sağ Alt Köşe
        val bottomRight = Path().apply {
            moveTo(right - cornerRadius - armLen, bottom)
            lineTo(right - cornerRadius, bottom)
            quadraticTo(right, bottom, right, bottom - cornerRadius)
            lineTo(right, bottom - cornerRadius - armLen)
        }
        drawPath(bottomRight, cornerColor, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Merkezdeki Barkod Kılavuz İkonu
        val iconW = 86.dp.toPx()
        val iconH = 54.dp.toPx()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val iLeft = cx - iconW / 2f
        val iTop = cy - iconH / 2f
        val iRight = cx + iconW / 2f
        val iBottom = cy + iconH / 2f
        val iBracket = 12.dp.toPx()
        val iStroke = 2.dp.toPx()
        val guideColor = Color.White.copy(alpha = 0.8f)

        // Merkez mini köşeler
        drawLine(guideColor, Offset(iLeft, iTop), Offset(iLeft + iBracket, iTop), iStroke, StrokeCap.Round)
        drawLine(guideColor, Offset(iLeft, iTop), Offset(iLeft, iTop + iBracket), iStroke, StrokeCap.Round)

        drawLine(guideColor, Offset(iRight, iTop), Offset(iRight - iBracket, iTop), iStroke, StrokeCap.Round)
        drawLine(guideColor, Offset(iRight, iTop), Offset(iRight, iTop + iBracket), iStroke, StrokeCap.Round)

        drawLine(guideColor, Offset(iLeft, iBottom), Offset(iLeft + iBracket, iBottom), iStroke, StrokeCap.Round)
        drawLine(guideColor, Offset(iLeft, iBottom), Offset(iLeft, iBottom - iBracket), iStroke, StrokeCap.Round)

        drawLine(guideColor, Offset(iRight, iBottom), Offset(iRight - iBracket, iBottom), iStroke, StrokeCap.Round)
        drawLine(guideColor, Offset(iRight, iBottom), Offset(iRight, iBottom - iBracket), iStroke, StrokeCap.Round)

        // Dikey barkod çizgileri
        val barTop = iTop + 10.dp.toPx()
        val barBottom = iBottom - 10.dp.toPx()
        val barCount = 13
        val barAreaStart = iLeft + 12.dp.toPx()
        val barStep = (iconW - 24.dp.toPx()) / (barCount - 1)
        for (i in 0 until barCount) {
            val x = barAreaStart + i * barStep
            val w = if (i % 3 == 0) 2.5.dp.toPx() else 1.5.dp.toPx()
            drawLine(guideColor, Offset(x, barTop), Offset(x, barBottom), w, StrokeCap.Butt)
        }

        // Ortadan geçen yatay tarama çizgisi
        drawLine(
            color = Color.White.copy(alpha = 0.9f),
            start = Offset(iLeft - 6.dp.toPx(), cy),
            end = Offset(iRight + 6.dp.toPx(), cy),
            strokeWidth = 1.8.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun FlashBoltIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val bolt = Path().apply {
            moveTo(w * 0.58f, h * 0.08f)
            lineTo(w * 0.22f, h * 0.54f)
            lineTo(w * 0.48f, h * 0.54f)
            lineTo(w * 0.42f, h * 0.92f)
            lineTo(w * 0.78f, h * 0.46f)
            lineTo(w * 0.52f, h * 0.46f)
            close()
        }
        drawPath(bolt, color = tint, style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round))
    }
}
