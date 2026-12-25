package com.okta.lut

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import coil.transform.Transformation
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

val Ink = Color(0xFF101533)
val Blue = Color(0xFF3D6BFF)
val Flow = Brush.linearGradient(listOf(Color(0xFF12BEE8), Blue, Color(0xFF8B5CF6)))

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = true
        setContent {
            MaterialTheme(lightColorScheme(primary = Blue, onSurface = Ink, onBackground = Ink, surface = Color.White)) { Root() }
        }
    }
}

// Wajib login sebelum masuk
@Composable
fun Root() {
    val c = LocalContext.current
    val prefs = remember { c.getSharedPreferences("set", 0) }
    fun signed() = prefs.getString("user", "")!!.isNotEmpty() || prefs.getString("token", "")!!.isNotEmpty()
    var inside by remember { mutableStateOf(signed()) }
    if (inside) App { inside = signed() }
    else Column(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFD3F1F8), Color(0xFFF5F6FD), Color(0xFFEDE6FB))))
        .systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Okta LUT", fontSize = 38.sp)
        Text("Masuk untuk melanjutkan", color = Color.Gray)
        Account({}) { inside = signed() }
    }
}

// Membesar sambil muncul saat masuk layar
@Composable
fun Modifier.appear(): Modifier {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, spring(dampingRatio = .7f, stiffness = 200f)) }
    return graphicsLayer { alpha = a.value.coerceIn(0f, 1f); translationY = (1 - a.value) * 120; scaleX = .9f + .1f * a.value; scaleY = scaleX }
}

// Mengecil saat ditekan
@Composable
fun Modifier.press(onHold: (Boolean) -> Unit = {}, onTap: () -> Unit): Modifier {
    var down by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (down) .94f else 1f, spring(dampingRatio = .4f), label = "press")
    val tap by rememberUpdatedState(onTap)
    return graphicsLayer { scaleX = s; scaleY = s }.pointerInput(Unit) {
        detectTapGestures(onPress = { down = true; onHold(true); tryAwaitRelease(); down = false; onHold(false) },
            onTap = { tap() }, onLongPress = {})
    }
}

@Composable
fun App(changed: () -> Unit) {
    val c = LocalContext.current
    val prefs = remember { c.getSharedPreferences("set", 0) }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var luts by remember { mutableStateOf<List<Lut>>(emptyList()) }
    var cat by remember { mutableStateOf("Semua") }
    var query by remember { mutableStateOf("") }
    var fav by remember { mutableStateOf(prefs.getStringSet("fav", emptySet())!!.toSet()) }
    var detail by remember { mutableStateOf<Lut?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(reload) {
        error = "Memuat…"
        runCatching { loadCatalog() }.onSuccess { luts = it; error = "" }.onFailure { error = "Gagal memuat. Ketuk untuk coba lagi." }
    }
    val toggle = { id: String -> fav = if (id in fav) fav - id else fav + id; prefs.edit().putStringSet("fav", fav).apply() }
    val save = { l: Lut ->
        scope.launch {
            val ok = runCatching { download(c, l) }.isSuccess
            Toast.makeText(c, if (ok) "Tersimpan di Download/OktaLUT" else "Unduhan gagal", Toast.LENGTH_SHORT).show()
        }
        Unit
    }
    val card: @Composable (Lut, Modifier) -> Unit = { l, m ->
        Surface(m.appear().press { detail = l }, shape = RoundedCornerShape(28.dp), shadowElevation = 6.dp) {
            Column(Modifier.padding(8.dp)) {
                Box {
                    Preview(l, false, Modifier.fillMaxWidth().aspectRatio(1.2f).clip(RoundedCornerShape(22.dp)))
                    Heart(l.id in fav, Modifier.align(Alignment.TopEnd)) { toggle(l.id) }
                }
                Text(l.name, Modifier.padding(start = 6.dp, top = 8.dp), fontSize = 17.sp, maxLines = 1)
                Text(l.cat, Modifier.padding(start = 6.dp), fontSize = 13.sp, color = Color.Gray)
                FilledTonalButton({ save(l) }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("↓  Download") }
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFD3F1F8), Color(0xFFF5F6FD), Color(0xFFEDE6FB))))) {
        AnimatedContent(tab, transitionSpec = { (fadeIn() + slideInHorizontally { it / 5 }) togetherWith fadeOut() }, label = "tab") { t ->
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(20.dp, 16.dp, 20.dp, 130.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                item {
                    Text(listOf("Okta LUT", "Jelajah", "Koleksi", "Akun")[t], fontSize = 34.sp)
                    Text("Laboratorium warna by OKTA", color = Color.Gray)
                }
                if (t < 3 && error.isNotEmpty()) item { TextButton({ reload++ }) { Text(error) } }
                if (t == 0 && luts.isNotEmpty()) {
                    item {
                        val l = luts.first()
                        Box(Modifier.appear().press { detail = l }.clip(RoundedCornerShape(36.dp))) {
                            Preview(l, false, Modifier.fillMaxWidth().aspectRatio(1.45f))
                            Text("✦ LUT PILIHAN", Modifier.padding(18.dp).background(Color(0xCC101533), CircleShape).padding(14.dp, 7.dp), Color.White, 13.sp)
                            Text(l.name, Modifier.align(Alignment.BottomStart).padding(22.dp), Color.White, 24.sp)
                            Text("Coba LUT", Modifier.align(Alignment.BottomEnd).padding(18.dp).background(Flow, CircleShape).padding(24.dp, 14.dp), Color.White)
                        }
                    }
                    item { Text("Kategori", fontSize = 20.sp) }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(listOf("Semua") + luts.map { it.cat }.distinct()) {
                                val bg by animateColorAsState(if (cat == it) Blue else Color.White, label = "chip")
                                Text(it, Modifier.press { cat = it }.background(bg, CircleShape).padding(22.dp, 12.dp), if (cat == it) Color.White else Ink)
                            }
                        }
                    }
                    item { Text("Terbaru", fontSize = 20.sp) }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                            items(luts.reversed().filter { cat == "Semua" || it.cat == cat }, key = { it.id }) { card(it, Modifier.width(210.dp)) }
                        }
                    }
                }
                if (t == 1) item { OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Cari LUT") }, shape = CircleShape) }
                if (t == 1 || t == 2) {
                    val shown = luts.filter { if (t == 2) it.id in fav else it.name.contains(query, true) }
                    if (t == 2 && shown.isEmpty()) item { Text("Ketuk hati pada LUT untuk menyimpannya.") }
                    items(shown, key = { it.id }) { card(it, Modifier.fillMaxWidth()) }
                }
                if (t == 3) item { Account({ reload++ }, changed) }
            }
        }
        Surface(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp), shape = CircleShape,
            color = Color(0xF2FFFFFF), shadowElevation = 10.dp) {
            Row(Modifier.padding(6.dp)) {
                listOf("Beranda" to Icons.Rounded.Home, "Jelajah" to Icons.Rounded.Search,
                    "Koleksi" to Icons.Rounded.Favorite, "Akun" to Icons.Rounded.Person).forEachIndexed { i, (name, icon) ->
                    val tint by animateColorAsState(if (tab == i) Blue else Ink, label = "nav")
                    Column(Modifier.weight(1f).press { tab = i }.background(if (tab == i) Color(0x1F3D6BFF) else Color.Transparent, CircleShape)
                        .padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, null, tint = tint); Text(name, color = tint, fontSize = 12.sp)
                    }
                }
            }
        }
    }
    detail?.let { l ->
        var original by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { detail = null }, title = { Text(l.name) },
            text = {
                Column {
                    Preview(l, original, Modifier.fillMaxWidth().aspectRatio(1.2f).press({ original = it }) {}.clip(RoundedCornerShape(20.dp)))
                    Text(if (l.p.isEmpty()) "Contoh hasil LUT" else "Tahan foto untuk melihat aslinya", Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { Button({ save(l) }) { Text("Download") } },
            dismissButton = { TextButton({ detail = null }) { Text("Tutup") } })
    }
}

@Composable
fun Preview(l: Lut, original: Boolean, modifier: Modifier) {
    val c = LocalContext.current
    val request = remember(l, original) {
        ImageRequest.Builder(c).data(l.photo).size(720, 480).crossfade(300)
            .apply { if (!original && l.p.size == 9) transformations(Grade(l.p, l.id)) }.build()
    }
    AsyncImage(request, l.name, modifier.background(Color(0xFFCBD5E8)), contentScale = ContentScale.Crop)
}

@Composable
fun Heart(on: Boolean, modifier: Modifier, toggle: () -> Unit) {
    val s by animateFloatAsState(if (on) 1.2f else 1f, spring(dampingRatio = .25f), label = "heart")
    IconButton(toggle, modifier.padding(6.dp).background(Color(0xD9FFFFFF), CircleShape)) {
        Icon(if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorit",
            Modifier.scale(s), if (on) Color(0xFFE5486B) else Ink)
    }
}

@Composable
fun Account(published: () -> Unit, changed: () -> Unit) {
    val c = LocalContext.current
    val prefs = remember { c.getSharedPreferences("set", 0) }
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(prefs.getString("user", "")!!) }
    var token by remember { mutableStateOf(prefs.getString("token", "")!!) }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("") }
    var cube by remember { mutableStateOf<Uri?>(null) }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    val pickCube = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { cube = it }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { photo = it }
    fun run(block: suspend () -> Unit) {
        busy = true; msg = "Memproses…"
        scope.launch { runCatching { block() }.onFailure { msg = it.message ?: "Gagal" }; busy = false }
    }
    fun login(register: Boolean) = run {
        auth(email.trim(), pass, register); user = email.trim(); pass = ""; msg = "Berhasil masuk"
        prefs.edit().putString("user", user).apply(); changed()
    }
    Column(Modifier.appear(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val wide = Modifier.fillMaxWidth()
        if (user.isEmpty()) {
            OutlinedTextField(email, { email = it }, wide, label = { Text("Email") })
            OutlinedTextField(pass, { pass = it }, wide, label = { Text("Kata sandi (min. 6)") }, visualTransformation = PasswordVisualTransformation())
            Button({ login(false) }, wide, enabled = !busy) { Text("Masuk") }
            TextButton({ login(true) }, enabled = !busy) { Text("Daftar akun baru") }
        } else {
            Text("Masuk sebagai $user")
            TextButton({ user = ""; prefs.edit().remove("user").apply(); changed() }) { Text("Keluar") }
        }
        Text("Admin", fontSize = 22.sp)
        if (token.isEmpty()) {
            OutlinedTextField(key, { key = it }, wide, label = { Text("Token GitHub admin") }, visualTransformation = PasswordVisualTransformation())
            Button({ run {
                check(isAdmin(key.trim())) { "Token tidak punya akses tulis" }
                token = key.trim(); key = ""; msg = "Mode admin aktif"; prefs.edit().putString("token", token).apply(); changed()
            } }, wide, enabled = !busy) { Text("Masuk sebagai admin") }
        } else {
            OutlinedTextField(name, { name = it }, wide, label = { Text("Nama LUT") })
            OutlinedTextField(cat, { cat = it }, wide, label = { Text("Kategori") })
            OutlinedButton({ pickCube.launch("*/*") }, wide) { Text(if (cube == null) "Pilih file .cube" else "File .cube dipilih ✓") }
            OutlinedButton({ pickPhoto.launch("image/*") }, wide) { Text(if (photo == null) "Pilih foto contoh hasil" else "Foto dipilih ✓") }
            Button({ run {
                val lutBytes = c.contentResolver.openInputStream(cube!!)!!.use { it.readBytes() }
                val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, photo!!)) { d, info, _ ->
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; d.setTargetSampleSize(maxOf(1, info.size.width / 900))
                }
                val jpg = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
                publish(token, name.trim(), cat.trim().ifEmpty { "Lainnya" }, lutBytes, jpg)
                name = ""; cube = null; photo = null; msg = "LUT dirilis. Tampil dalam beberapa menit."; published()
            } }, wide, enabled = !busy && name.isNotBlank() && cube != null && photo != null) { Text("Rilis LUT") }
            TextButton({ token = ""; prefs.edit().remove("token").apply(); changed() }) { Text("Keluar admin") }
        }
        Text(msg)
        Text("Okta LUT ${BuildConfig.VERSION_NAME} · Developer: OKTA", color = Color.Gray)
    }
}

data class Lut(val id: String, val name: String, val cat: String, val photo: String, val p: List<Float>)
val BASE = "https://raw.githubusercontent.com/${BuildConfig.REPO}/main/catalog"
val API = "https://api.github.com/repos/${BuildConfig.REPO}"

fun http(url: String, method: String = "GET", body: JSONObject? = null, token: String = ""): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.requestMethod = method
    if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $token")
    if (body != null) {
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(body.toString().toByteArray()) }
    }
    if (c.responseCode >= 300) error("${c.responseCode}: " + c.errorStream?.bufferedReader()?.readText()?.take(200))
    return c.inputStream.bufferedReader().readText()
}

suspend fun loadCatalog() = withContext(Dispatchers.IO) {
    val a = JSONArray(http("$BASE/catalog.json?t=${System.currentTimeMillis()}"))
    List(a.length()) { a.getJSONObject(it).run {
        val p = optJSONArray("p")
        Lut(getString("id"), getString("name"), optString("cat", "Lainnya"), optString("photo", "$BASE/${getString("id")}.jpg"),
            List(p?.length() ?: 0) { i -> p!!.getDouble(i).toFloat() })
    } }
}

suspend fun auth(email: String, pass: String, register: Boolean) = withContext(Dispatchers.IO) {
    val key = runCatching { JSONObject(http("$BASE/config.json")).getString("firebaseKey") }.getOrDefault("")
    check(key.isNotBlank()) { "Login belum aktif: isi firebaseKey di catalog/config.json" }
    val action = if (register) "signUp" else "signInWithPassword"
    http("https://identitytoolkit.googleapis.com/v1/accounts:$action?key=$key", "POST",
        JSONObject().put("email", email).put("password", pass).put("returnSecureToken", true))
}

suspend fun isAdmin(token: String) = withContext(Dispatchers.IO) {
    JSONObject(http(API, token = token)).getJSONObject("permissions").getBoolean("push")
}

private fun put(token: String, path: String, bytes: ByteArray, sha: String? = null) {
    val body = JSONObject().put("message", "Rilis LUT [skip ci]").put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
    if (sha != null) body.put("sha", sha)
    http("$API/contents/$path", "PUT", body, token)
}

suspend fun publish(token: String, name: String, cat: String, cube: ByteArray, photo: ByteArray) = withContext(Dispatchers.IO) {
    check(String(cube).contains("LUT_3D_SIZE")) { "File bukan LUT 3D .cube" }
    // akhiran waktu mencegah menimpa LUT bernama sama
    val id = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-') + "-" + System.currentTimeMillis() / 1000
    put(token, "catalog/$id.cube", cube)
    put(token, "catalog/$id.jpg", photo)
    val file = JSONObject(http("$API/contents/catalog/catalog.json", token = token))
    val list = JSONArray(String(Base64.decode(file.getString("content"), Base64.DEFAULT)))
    list.put(JSONObject().put("id", id).put("name", name).put("cat", cat).put("photo", "$BASE/$id.jpg"))
    put(token, "catalog/catalog.json", list.toString(1).toByteArray(), file.getString("sha"))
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

// Pratinjau: rumus yang sama dengan pembuat file .cube
class Grade(private val p: List<Float>, id: String) : Transformation {
    override val cacheKey = "grade-$id-$p"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width; val h = input.height
        val px = IntArray(w * h); input.getPixels(px, 0, w, 0, 0, w, h)
        for (n in px.indices) {
            val c = px[n]
            val r = (c shr 16 and 255) / 255f; val g = (c shr 8 and 255) / 255f; val b = (c and 255) / 255f
            val y = .2126f * r + .7152f * g + .0722f * b
            fun f(v: Float, i: Int): Int {
                var x = (y + (v - y) * p[1] - .5f) * p[0] + .5f
                x += p[2 + i] * (1 - y) * (1 - y) + p[5 + i] * y * y
                return ((p[8] + x * (1 - p[8])).coerceIn(0f, 1f) * 255).toInt()
            }
            px[n] = (255 shl 24) or (f(r, 0) shl 16) or (f(g, 1) shl 8) or f(b, 2)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}

