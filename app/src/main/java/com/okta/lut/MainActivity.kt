package com.okta.lut

import android.content.ContentValues
import android.content.Context
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URL

data class Lut(val id: String, val name: String, val desc: String)
val BASE = "https://raw.githubusercontent.com/${BuildConfig.REPO}/main/catalog"

suspend fun loadCatalog(): List<Lut> = withContext(Dispatchers.IO) {
    val a = JSONArray(URL("$BASE/catalog.json").readText())
    List(a.length()) { a.getJSONObject(it).run { Lut(getString("id"), getString("name"), getString("desc")) } }
}

suspend fun download(c: Context, lut: Lut) = withContext(Dispatchers.IO) {
    val bytes = URL("$BASE/${lut.id}.cube").readBytes()
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, "${lut.id}.cube")
        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/OktaLUT")
    }
    val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
    c.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("set", MODE_PRIVATE)
        setContent {
            var followSystem by remember { mutableStateOf(prefs.getBoolean("system", false)) }
            val dark = !followSystem || isSystemInDarkTheme()
            // Abu-abu netral agar warna foto tidak bias
            val colors = if (dark) darkColorScheme(primary = Color(0xFFE8E8E8), onPrimary = Color(0xFF1B1B1B),
                background = Color(0xFF1B1B1B), surface = Color(0xFF1B1B1B), surfaceContainer = Color(0xFF242424),
                secondaryContainer = Color(0xFF3A3A3A))
            else lightColorScheme(primary = Color(0xFF222222), background = Color(0xFFEDEDED),
                surface = Color(0xFFEDEDED), surfaceContainer = Color(0xFFE2E2E2), secondaryContainer = Color(0xFFCCCCCC))
            LaunchedEffect(dark) {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !dark
            }
            MaterialTheme(colors) {
                App(followSystem) { followSystem = it; prefs.edit().putBoolean("system", it).apply() }
            }
        }
    }
}

@Composable
fun App(followSystem: Boolean, setFollow: (Boolean) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var luts by remember { mutableStateOf<List<Lut>>(emptyList()) }
    var status by remember { mutableStateOf("Memuat katalog…") }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        status = "Memuat katalog…"
        runCatching { loadCatalog() }.onSuccess { luts = it; status = "" }
            .onFailure { status = "Katalog gagal dimuat. Periksa internet, lalu coba lagi." }
    }
    Scaffold(bottomBar = {
        NavigationBar {
            listOf("Katalog", "Pengaturan", "Tentang").forEachIndexed { i, t ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = {}, label = { Text(t) })
            }
        }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(28.dp)) {
                    item { Title("Okta LUT", "Tahan foto untuk melihat versi asli.") }
                    if (status.isNotEmpty()) item {
                        Column(Modifier.padding(20.dp)) {
                            Text(status); TextButton({ reload++ }) { Text("Coba lagi") }
                        }
                    }
                    items(luts, key = { it.id }) { LutRow(it) }
                }
                1 -> Column(Modifier.padding(horizontal = 20.dp)) {
                    Title("Pengaturan", "Developer: OKTA", 0)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Ikuti tema sistem", Modifier.weight(1f)); Switch(followSystem, setFollow)
                    }
                    TextButton({ reload++; tab = 0 }) { Text("Muat ulang katalog") }
                    Text("Hasil unduhan: Download/OktaLUT")
                }
                else -> Column(Modifier.padding(horizontal = 20.dp)) {
                    val web = LocalUriHandler.current
                    Title("Tentang", "Developer: OKTA", 0)
                    Text("Koleksi file LUT .cube untuk foto dan video. Versi ${BuildConfig.VERSION_NAME}.")
                    Text("Foto contoh adalah ilustrasi buatan, jadi hasil pada fotomu bisa berbeda.", Modifier.padding(top = 12.dp))
                    TextButton({ web.openUri("https://github.com/${BuildConfig.REPO}") }) { Text("Buka repo GitHub") }
                }
            }
        }
    }
}

@Composable
fun Title(text: String, sub: String, side: Int = 20) {
    Column(Modifier.padding(horizontal = side.dp, vertical = 20.dp)) {
        Text(text, fontFamily = FontFamily.Serif, fontSize = 34.sp)
        Text(sub, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun LutRow(lut: Lut) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var original by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    Column {
        AsyncImage(
            model = "$BASE/${lut.id}${if (original) "_asli" else ""}.jpg",
            contentDescription = "Contoh ${lut.name}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(1.5f).pointerInput(Unit) {
                detectTapGestures(onPress = { original = true; tryAwaitRelease(); original = false })
            })
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(lut.name, fontFamily = FontFamily.Serif, fontSize = 21.sp)
                Text(lut.desc, style = MaterialTheme.typography.bodySmall)
            }
            Button(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    val ok = runCatching { download(c, lut) }.isSuccess
                    Toast.makeText(c, if (ok) "Tersimpan di Download/OktaLUT" else "Unduhan gagal, coba lagi", Toast.LENGTH_SHORT).show()
                    busy = false
                }
            }) { Text(if (busy) "Mengunduh" else "Unduh") }
        }
    }
}
