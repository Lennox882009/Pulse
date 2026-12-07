package app.pulse.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.pulse.data.FoodProduct
import app.pulse.data.OpenFoodFacts
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.launch

/** Cerca un alimento per nome o con il codice a barre, sceglie i grammi e salva il pasto. */
@Composable
fun FoodSearchDialog(onDismiss: () -> Unit, onSave: (String, Int, Int, Int, Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<FoodProduct>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<FoodProduct?>(null) }

    fun runSearch() {
        if (query.isBlank() || loading) return
        loading = true
        message = null
        scope.launch {
            OpenFoodFacts.search(query)
                .onSuccess { results = it; if (it.isEmpty()) message = "Nessun risultato. Prova un altro nome o inseriscilo a mano." }
                .onFailure { message = "Ricerca non riuscita: ${it.message ?: "controlla la connessione"}" }
            loading = false
        }
    }

    fun lookup(code: String) {
        scanning = false
        loading = true
        message = null
        scope.launch {
            OpenFoodFacts.byBarcode(code)
                .onSuccess { p -> if (p != null) picked = p else message = "Prodotto $code non trovato. Cercalo per nome o inseriscilo a mano." }
                .onFailure { message = "Ricerca non riuscita: ${it.message ?: "controlla la connessione"}" }
            loading = false
        }
    }

    val product = picked
    if (scanning) {
        BarcodeScannerDialog(onCode = ::lookup, onClose = { scanning = false })
    } else if (product != null) {
        PortionDialog(product, onBack = { picked = null }, onSave = onSave)
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = C.sheet,
            title = { Text("Cerca alimento", color = C.text) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassField(
                        query, { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Nome (es. biscotti)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = ::runSearch,
                            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
                        ) { Text("Cerca") }
                        TextButton(onClick = { scanning = true }) { Text("Scansiona codice", color = C.accent) }
                    }
                    if (loading) Text("Cerco…", color = C.dim, fontSize = 13.sp)
                    message?.let { Text(it, color = C.warn, fontSize = 13.sp) }
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(results) { p ->
                            Column(Modifier.fillMaxWidth().clickable { picked = p }.padding(vertical = 8.dp)) {
                                Text(p.name, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "${p.kcal100.toInt()} kcal / 100 g  ·  P ${p.protein100.toInt()}  C ${p.carbs100.toInt()}  G ${p.fat100.toInt()}",
                                    color = C.dim, fontSize = 12.sp,
                                )
                            }
                        }
                    }
                    Text("Dati: Open Food Facts. Possono essere imprecisi: controlla i valori.", color = C.dim, fontSize = 11.sp)
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismiss) { Text("Chiudi", color = C.dim) } },
        )
    }
}

@Composable
private fun PortionDialog(product: FoodProduct, onBack: () -> Unit, onSave: (String, Int, Int, Int, Int) -> Unit) {
    var grams by remember { mutableStateOf("100") }
    val portion = product.forGrams(grams.toDoubleOrNull() ?: 0.0)
    AlertDialog(
        onDismissRequest = onBack,
        containerColor = C.sheet,
        title = { Text(product.name, color = C.text, fontSize = 18.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassField(
                    grams, { grams = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Quantità (g)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Text("${portion.kcal} kcal", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Proteine ${portion.protein} g  ·  Carboidrati ${portion.carbs} g  ·  Grassi ${portion.fat} g", color = C.dim, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(product.name, portion.kcal, portion.protein, portion.carbs, portion.fat) },
                enabled = portion.kcal > 0,
            ) { Text("Salva", color = C.accent) }
        },
        dismissButton = { TextButton(onClick = onBack) { Text("Indietro", color = C.dim) } },
    )
}

@Composable
private fun BarcodeScannerDialog(onCode: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().padding(0.dp)) {
            if (granted) CameraPreview(onCode) else {
                Text(
                    "Serve il permesso della fotocamera per leggere il codice a barre.",
                    color = C.text, modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
            }
            TextButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                Text("Chiudi", color = C.accent, fontSize = 16.sp)
            }
            Text(
                "Inquadra il codice a barre del prodotto",
                color = C.text, fontSize = 14.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(48.dp),
            )
        }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraPreview(onCode: (String) -> Unit) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
                .build(),
        )
    }
    var done by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { ProcessCameraProvider.getInstance(ctx).get().unbindAll() }
            scanner.close()
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            val view = PreviewView(c)
            val future = ProcessCameraProvider.getInstance(c)
            future.addListener({
                val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(ContextCompat.getMainExecutor(c)) { proxy ->
                    val image = proxy.image
                    if (image == null || done) {
                        proxy.close()
                    } else {
                        scanner.process(InputImage.fromMediaImage(image, proxy.imageInfo.rotationDegrees))
                            .addOnSuccessListener { codes ->
                                val code = codes.firstNotNullOfOrNull { it.rawValue }
                                if (code != null && !done) {
                                    done = true
                                    onCode(code)
                                }
                            }
                            .addOnCompleteListener { proxy.close() }
                    }
                }
                val provider = future.get()
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }, ContextCompat.getMainExecutor(c))
            view
        },
    )
}
