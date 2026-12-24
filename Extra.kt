package id.doujinku

import android.content.SharedPreferences
import android.content.res.AssetManager
import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.*

object S {
    private lateinit var sp: SharedPreferences
    private lateinit var am: AssetManager
    private var v by mutableIntStateOf(0)
    var msg by mutableStateOf("")
    var head: FontFamily = FontFamily.Default
    var body: FontFamily = FontFamily.Default
    var strong: FontFamily = FontFamily.Default
    fun init(p: SharedPreferences, a: AssetManager) {
        sp = p; am = a
        fun font(n: String, w: Int) = runCatching { FontFamily(Typeface(android.graphics.Typeface.Builder(a, n).setFontVariationSettings("'wght' $w").build())) }.getOrDefault(FontFamily.Default)
        head = font("head.ttf", 800); body = font("body.ttf", 500); strong = font("body.ttf", 800)
    }
    fun on(k: String) = v.let { sp.getBoolean(k, k == "anim" || k == "smooth" || k == "notif" || k.startsWith("src_")) }
    fun num(k: String, d: Int) = v.let { sp.getInt(k, d) }
    fun str(k: String, d: String) = v.let { sp.getString(k, d)!! }
    fun read() = v.let { sp.getStringSet("read", emptySet())!! }
    fun edit(f: SharedPreferences.Editor.() -> Unit) { sp.edit().apply(f).apply(); v++ }
    fun keys(): List<String> = sp.all.keys.toList()
    /** Chapter yang sudah dibaca (HP + akun) dan judul yang pernah dibuka */
    fun chapters(): Set<String> = v.let { read().map { it.substringAfter('|') }.toSet() + sp.getStringSet("readc", emptySet())!! }
    fun titles(): Set<String> = v.let { read().map { it.substringBefore('|') }.toSet() + sp.getStringSet("titles", emptySet())!! }
    fun open(tid: String, cid: String) = edit { putStringSet("read", read() + "$tid|$cid"); putString("last$tid", cid) }
    fun image(n: String) = am.open(n).use { BitmapFactory.decodeStream(it).asImageBitmap() }
}

@Composable fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalPal.current
    Column(Modifier.fillMaxWidth().reveal().background(c.s1, RoundedCornerShape(22.dp)).border(1.dp, c.line, RoundedCornerShape(22.dp)).padding(16.dp), Arrangement.spacedBy(12.dp), content = content)
}

@Composable fun Opt(h: String, p: String, end: @Composable () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 8.dp)) { T(h, 14, bold = true); T(p, 12, LocalPal.current.tx2) }
    end()
}

@Composable fun Sw(k: String, h: String, p: String) = Opt(h, p) {
    val c = LocalPal.current
    Switch(S.on(k), { x -> S.edit { putBoolean(k, x) } }, colors = SwitchDefaults.colors(checkedTrackColor = c.ac, checkedThumbColor = c.on, uncheckedTrackColor = c.s2))
}

@Composable fun Pick(value: String, all: List<String>, f: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Chip(value) { open = true }
        DropdownMenu(open, { open = false }) { all.forEach { DropdownMenuItem({ Text(it) }, { f(it); open = false }) } }
    }
}

data class Flt(val genre: String = "", val src: String = "", val sort: String = "update")

@Composable fun Filters(q: Flt, f: (Flt) -> Unit) {
    val g = listOf("Semua genre", "Romance", "Comedy", "Drama", "Fantasy", "Action", "Adventure", "School Life", "Slice of Life", "Supernatural", "Harem", "Ecchi", "Mature")
    val srcs = DoujinPages.SOURCES
    val allSrc = "Semua sumber"
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Pick(q.genre.ifEmpty { g[0] }, g) { f(q.copy(genre = if (it == g[0]) "" else it)) } }
        item { Pick(srcs.firstOrNull { it.first == q.src }?.second ?: allSrc, listOf(allSrc) + srcs.map { it.second }) { n -> f(q.copy(src = srcs.firstOrNull { it.second == n }?.first ?: "")) } }
        item { Pick(DoujinPages.SORTS.firstOrNull { it.second == q.sort }?.first ?: "Update", DoujinPages.SORTS.map { it.first }) { n -> f(q.copy(sort = DoujinPages.SORTS.firstOrNull { it.first == n }?.second ?: "update")) } }
    }
}

fun LazyListScope.settings(theme: Int, setTheme: (Int) -> Unit, noHist: () -> Unit, cleared: () -> Unit) {
    item { Head("Pengaturan", "") }
    item { Panel { T("Tema", 20, bold = true)
        THEMES.indices.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { i -> val p = THEMES[i]
            Column(Modifier.weight(1f).tap { setTheme(i) }.background(p.bg, RoundedCornerShape(16.dp)).border(2.dp, if (i == theme) p.ac else p.line, RoundedCornerShape(16.dp)).padding(12.dp)) {
                Box(Modifier.size(36.dp, 8.dp).background(p.ac, CircleShape)); T(p.name, 14, p.tx, true)
            } } } } } }
    item { Panel { T("Tampilan", 20, bold = true)
        Sw("anim", "Animasi", "Muncul halus saat digulir.")
        Sw("smooth", "Gulir halus", "Perpindahan posisi layar yang lembut.")
        Sw("dense", "Sampul lebih kecil", "Tampilkan lebih banyak judul per baris.") } }
    item { Panel { T("Sumber", 20, bold = true); T("Matikan sumber yang lagi bermasalah.", 13, LocalPal.current.tx2)
        DoujinPages.SOURCES.forEach { (k, n) -> Sw("src_$k", n, "Ikut dimuat di Beranda dan Jelajah.") } } }
    item { Panel { T("Membaca", 20, bold = true)
        Opt("Mode baca", "Gulir atau per halaman.") { Pick(S.str("mode", "Gulir"), listOf("Gulir", "Halaman")) { S.edit { putString("mode", it) } } }
        Opt("Lebar halaman", "Ukuran di layar lebar.") { Pick(S.str("width", "Sedang"), listOf("Sempit", "Sedang", "Lebar")) { S.edit { putString("width", it) } } }
        Sw("gap", "Jarak antar halaman", "Beri celah di antara halaman.") } }
    item { Panel { T("Data", 20, bold = true)
        var sure by remember { mutableStateOf(false) }
        Btn("Hapus riwayat baca", true) { S.edit { remove("read"); remove("readc"); remove("titles"); remove("hist2"); S.keys().filter { it.startsWith("last") }.forEach { remove(it) } }; Sync.clearHistory(); noHist(); S.msg = "Riwayat dihapus" }
        if (Sync.uid != null) T("Riwayat doujin di akun Lexiaa ikut terhapus. Atur ulang cuma mengosongkan HP ini dan mengeluarkan akun.", 12, LocalPal.current.tx2)
        Btn(if (sure) "Yakin? Ketuk lagi" else "Atur ulang semuanya", true) { if (sure) { Sync.forget(); S.edit { clear() }; cleared(); sure = false } else sure = true } } }
}

@Composable fun Box2(m: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalPal.current
    Column(m.background(c.s1, RoundedCornerShape(18.dp)).border(1.dp, c.line, RoundedCornerShape(18.dp)).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content)
}

@Composable fun Stats(vararg l: Pair<Int, String>) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    l.forEachIndexed { i, x -> Box2(Modifier.weight(1f).reveal(i * 70)) { T("${x.first}", 22, bold = true); T(x.second, 12, LocalPal.current.tx2) } }
}

@Composable fun Avatar(size: Int, click: (() -> Unit)? = null) {
    val h = S.num("hue", 12)
    Box(Modifier.size(size.dp).then(if (click != null) Modifier.tap(.9f, click) else Modifier).clip(CircleShape).background(Brush.linearGradient(listOf(hsl(h, .75f, .56f), hsl(h + 50, .7f, .42f)))), Alignment.Center) {
        T(readerName().trim().take(1).uppercase(), size * 2 / 5, Color.White, true)
        if (Sync.uid != null && Sync.photo.isNotBlank()) AsyncImage(Sync.photo, "Foto akun", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Nama yang diubah sendiri, kalau belum ada pakai nama akun Google */
fun readerName(): String = S.str("name", "").ifBlank { Sync.name.ifBlank { "Pembaca Baru" } }

fun LazyListScope.profile(saved: Int, recent: List<Title>, open: (Title) -> Unit, all: () -> Unit) {
    val login = Sync.uid != null
    if (login) item {
        val c = LocalPal.current
        Column(Modifier.fillMaxWidth().reveal().clip(RoundedCornerShape(28.dp)).background(c.s1)
            .background(Brush.verticalGradient(listOf(c.ac.copy(.16f), Color.Transparent))).border(1.dp, c.line, RoundedCornerShape(28.dp)).padding(24.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
            Box(Modifier.border(2.dp, c.ac, CircleShape).padding(6.dp)) { Avatar(104) }
            T(readerName(), 30, bold = true)
            T(S.str("bio", "Suka begadang demi satu chapter lagi."), 16, c.tx2)
            Chip("Level ${1 + S.chapters().size / 5}") {}
        }
    }
    if (login) item { AccountCard() }
    item { Stats(S.chapters().size to "Chapter dibaca", (S.titles() + recent.map { it.id }).size to "Judul dibuka", saved to "Disimpan") }
    item { Row(verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f)) { Head("Aktivitas ", "terakhir") }
        Box(Modifier.tap(f = all)) { T("Lihat semua →", 13, LocalPal.current.ac, true) } } }
    item { if (recent.isEmpty()) T("Belum ada aktivitas.", 13, LocalPal.current.tx2) else Strip(recent.take(8), false, open) }
    if (!login) item { LoginCard() }
    if (login) item { Panel {
        val c = LocalPal.current
        var name by remember { mutableStateOf(readerName()) }
        var bio by remember { mutableStateOf(S.str("bio", "Suka begadang demi satu chapter lagi.")) }
        val st = TextStyle(c.tx, 14.sp, fontFamily = S.body)
        val box = Modifier.fillMaxWidth().background(c.s2, RoundedCornerShape(12.dp)).padding(12.dp)
        T("Ubah profil", 20, bold = true); T("Disimpan di perangkat ini saja.", 13, c.tx2)
        T("Nama", 13, bold = true); BasicTextField(name, { name = it.take(24) }, box, textStyle = st, cursorBrush = SolidColor(c.ac))
        T("Bio", 13, bold = true); BasicTextField(bio, { bio = it.take(120) }, box, textStyle = st, cursorBrush = SolidColor(c.ac))
        T("Warna avatar", 13, bold = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(12, 45, 95, 150, 190, 220, 265, 320).forEach { h ->
            Box(Modifier.size(32.dp).tap { S.edit { putInt("hue", h) } }.background(hsl(h, .8f, .55f), CircleShape).border(2.dp, if (h == S.num("hue", 12)) c.tx else Color.Transparent, CircleShape)) } }
        Btn("Simpan profil") { S.edit { putString("name", name); putString("bio", bio) }; S.msg = "Profil disimpan" }
    } }
}

@Composable fun LoginCard() = Panel {
    val act = LocalContext.current as? android.app.Activity
    val c = LocalPal.current
    T("Akun Lexiaa", 20, bold = true)
    T("Masuk atau daftar pakai akun Google yang sama dengan Lexiaa. Simpanan dan riwayat doujin di akunmu akan muncul di sini.", 13, c.tx2)
    Btn(if (Sync.busy) "Tunggu sebentar…" else "Masuk / Daftar dengan Google", icon = "cloud") { act?.let { Sync.signIn(it) } }
    if (Sync.status.isNotEmpty()) T(Sync.status, 12, c.tx2)
}

@Composable fun AccountCard() = Panel {
    val c = LocalPal.current
    var sure by remember { mutableStateOf(false) }
    var force by remember { mutableStateOf(false) }
    T("Terhubung ke Lexiaa", 20, bold = true)
    T(Sync.email, 13, c.tx2)
    if (Sync.status.isNotEmpty()) T(Sync.status, 12, c.tx2)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("Sinkronkan", icon = "cloud") { Sync.syncNow() }
        Btn(if (force) "Tetap keluar" else if (sure) "Yakin keluar?" else "Keluar", true) {
            if (!sure) sure = true
            else Sync.signOut(force) { ok -> if (!ok) { force = true; S.msg = "Ada data belum terkirim" } }
        }
    }
    if (sure) T("Data bacaan di HP ini dikosongkan. Yang di akun tetap aman.", 12, c.tx2)
}

@Composable fun Line(icon: String, h: String, p: String, end: @Composable () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    val c = LocalPal.current
    Box(Modifier.size(40.dp).background(c.s2, CircleShape), Alignment.Center) { Icon(icon, c.ac, 20) }
    Spacer(Modifier.width(14.dp))
    Box(Modifier.weight(1f)) { Opt(h, p, end) }
}

fun LazyListScope.about(back: () -> Unit) {
    item { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Btn("", true, "back", back); T("Tentang Doujinku", 24, bold = true) } }
    item { Panel { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        val c = LocalPal.current
        Box(Modifier.size(70.dp).rotate(-6f).background(c.ac, RoundedCornerShape(22.dp)), Alignment.Center) { T("D", 32, c.on, true) }
        Column { T("Doujinku", 26, bold = true); T("1.0 · Android", 14, c.tx2) } } } }
    item { Panel {
        val scope = rememberCoroutineScope()
        Line("cloud", "Cek pembaruan", "Lihat apakah ada versi baru.") { Btn("Cek", true) { S.msg = "Mengecek…"; scope.launch { delay(900); S.msg = "Kamu sudah pakai versi terbaru" } } }
        HorizontalDivider(color = LocalPal.current.line)
        Line("bell", "Kabari kalau ada pembaruan", "Dicek tiap kamu buka Doujinku.") { val c = LocalPal.current
            Switch(S.on("notif"), { x -> S.edit { putBoolean("notif", x) } }, colors = SwitchDefaults.colors(checkedTrackColor = c.ac, checkedThumbColor = Color.White)) } } }
    item {
        val c = LocalPal.current
        val bg = remember { S.image("anime.jpg") }
        val ph = remember { S.image("dev.jpg") }
        Box(Modifier.fillMaxWidth().aspectRatio(4 / 3f).reveal(120).clip(RoundedCornerShape(28.dp)).border(1.dp, c.line, RoundedCornerShape(28.dp))) {
            Image(bg, "Ilustrasi anime", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.45f to Color.Transparent, 1f to Color.Black.copy(.92f))))
            Column(Modifier.align(Alignment.BottomStart).padding(22.dp), Arrangement.spacedBy(6.dp)) {
                Box(Modifier.background(c.ac, CircleShape).padding(10.dp, 3.dp)) { T("DEVELOPER", 11, c.on, true) }
                T("EX Lexiaa", 34, Color.White, true); T("Pembuat Doujinku", 14, Color.White) }
            Image(ph, "Foto developer", Modifier.align(Alignment.BottomEnd).padding(16.dp).size(94.dp).border(3.dp, c.ac, CircleShape).padding(3.dp).border(2.dp, Color.White, CircleShape).clip(CircleShape), contentScale = ContentScale.Crop)
        }
    }
    item { Stats(DoujinPages.SOURCES.size to "Sumber", (DoujinPages.TYPES.size - 1) to "Kategori", THEMES.size to "Tema") }
    item { T("Medsos", 20, bold = true) }
    item { Panel {
        val uri = LocalUriHandler.current
        Box(Modifier.tap(.98f) { uri.openUri("https://instagram.com/fathanmufadhil1") }) { Line("ig", "Instagram", "@fathanmufadhil1") { Icon("next", LocalPal.current.tx2) } }
        HorizontalDivider(color = LocalPal.current.line)
        Box(Modifier.tap(.98f) { uri.openUri("https://www.tiktok.com/@mufadhil4") }) { Line("tt", "TikTok", "@mufadhil4") { Icon("next", LocalPal.current.tx2) } } } }
    item { T("Doujinku · dibuat oleh EX Lexiaa", 12, LocalPal.current.tx2) }
}

@Composable fun imgReq(url: String, ref: String): ImageRequest {
    val ctx = LocalContext.current
    return remember(url, ref) {
        ImageRequest.Builder(ctx).data(url).addHeader("Referer", ref).addHeader("User-Agent", Doujin.UA).crossfade(true).build()
    }
}

@Composable fun Img(url: String?, ref: String, m: Modifier, scale: ContentScale = ContentScale.Crop) {
    if (url.isNullOrBlank()) return
    AsyncImage(model = imgReq(url, ref), contentDescription = null, modifier = m, contentScale = scale)
}

@Composable fun PageImg(url: String, ref: String, n: Int, total: Int) {
    val c = LocalPal.current
    SubcomposeAsyncImage(
        model = imgReq(url, ref), contentDescription = null, modifier = Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth,
        loading = { Box(Modifier.fillMaxWidth().height(420.dp).background(c.s1), Alignment.Center) { T("$n / $total", 13, c.tx2) } },
        error = { Box(Modifier.fillMaxWidth().height(160.dp).background(c.s1), Alignment.Center) { T("Halaman $n gagal dimuat", 13, c.tx2) } }
    )
}

fun LazyListScope.reader(t: Title, chs: List<MChapter>, idx: Int, pages: List<String>?, err: String, retry: () -> Unit, back: () -> Unit, to: (Int) -> Unit) {
    val ref = Doujin.refererOfId(t.id)
    item { Row(Modifier.padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("", true, "back", back); Box(Modifier.weight(1f)) { T(t.name, 16, bold = true, lines = 1) }
        val labels = chs.map { it.label }
        Pick(chs.getOrNull(idx)?.label ?: "Chapter", labels) { n -> labels.indexOf(n).takeIf { it >= 0 }?.let(to) } } }
    if (pages == null && err.isEmpty()) item { Box(Modifier.fillMaxWidth().height(320.dp).reveal(), Alignment.Center) { T("Memuat halaman…", 14, LocalPal.current.tx2) } }
    else if (pages == null) item { Panel { T(err, 14); Btn("Coba lagi", true, null, retry) } }
    else {
        val max = when (S.str("width", "Sedang")) { "Sempit" -> 520; "Lebar" -> 1100; else -> 760 }
        if (S.str("mode", "Gulir") == "Gulir") {
            items(pages.size) { i -> Box(Modifier.fillMaxWidth(), Alignment.TopCenter) { Box(Modifier.widthIn(max = max.dp)) { PageImg(pages[i], ref, i + 1, pages.size) } } }
        } else {
            item {
                var p by remember(idx) { mutableIntStateOf(1) }
                Box(Modifier.fillMaxWidth(), Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = max.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.pointerInput(idx, pages.size) { detectTapGestures { o ->
                            if (o.x > size.width / 2) { if (p < pages.size) p++ else if (idx < chs.lastIndex) to(idx + 1) else S.msg = "Ini chapter terbaru" }
                            else { if (p > 1) p-- else if (idx > 0) to(idx - 1) } } }) { PageImg(pages[p - 1], ref, p, pages.size) }
                        T("$p / ${pages.size}", bold = true, m = Modifier.padding(top = 10.dp))
                    }
                }
            }
        }
    }
    item { Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (idx > 0) Btn("Sebelumnya", true, "back") { to(idx - 1) }
        if (idx < chs.lastIndex) Btn("Berikutnya", icon = "next") { to(idx + 1) } } }
}

@Composable fun Scroller(content: @Composable (LazyListState) -> Unit) {
    val ls = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val c = LocalPal.current
    val progress by remember { derivedStateOf {
        val i = ls.layoutInfo
        val last = i.visibleItemsInfo.lastOrNull()
        if (last == null || !ls.canScrollBackward) 0f else if (!ls.canScrollForward) 1f else (last.index + 1f) / i.totalItemsCount
    } }
    Box(Modifier.fillMaxSize()) {
        content(ls)
        Box(Modifier.fillMaxWidth(progress).height(3.dp).background(c.ac))
        if (ls.firstVisibleItemIndex > 1) Box(Modifier.align(Alignment.BottomEnd).padding(16.dp).size(42.dp).tap(.88f) {
            scope.launch { if (S.on("smooth")) ls.animateScrollToItem(0) else ls.scrollToItem(0) } }.background(c.ac, CircleShape), Alignment.Center) { Icon("up", c.on) }
    }
}

@Composable fun Toast() {
    val c = LocalPal.current
    LaunchedEffect(S.msg) { if (S.msg.isNotEmpty()) { delay(2200); S.msg = "" } }
    if (S.msg.isNotEmpty()) Box(Modifier.fillMaxWidth(), Alignment.Center) { Box(Modifier.reveal().background(c.tx, CircleShape).padding(18.dp, 11.dp)) { T(S.msg, 14, c.bg, true) } }
}
