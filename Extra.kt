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
    fun on(k: String) = v.let { sp.getBoolean(k, k == "anim" || k == "smooth" || k == "notif") }
    fun num(k: String, d: Int) = v.let { sp.getInt(k, d) }
    fun str(k: String, d: String) = v.let { sp.getString(k, d)!! }
    fun read() = v.let { sp.getStringSet("read", emptySet())!! }
    fun edit(f: SharedPreferences.Editor.() -> Unit) { sp.edit().apply(f).apply(); v++ }
    fun open(id: Int, ch: Int) = edit { putStringSet("read", read() + "$id:$ch"); putInt("last$id", ch) }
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

@Composable fun Filters(q: Triple<String, String, String>, f: (Triple<String, String, String>) -> Unit) {
    val g = listOf("Semua genre", "Aksi", "Romantis", "Komedi", "Fantasi", "Slice of Life", "Misteri", "Drama", "Petualangan", "Sekolah", "Horor", "Kultivasi", "Isekai")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Pick(q.first.ifEmpty { g[0] }, g) { f(q.copy(first = if (it == g[0]) "" else it)) } }
        item { Pick(q.second.ifEmpty { "Semua status" }, listOf("Semua status", "Berjalan", "Tamat")) { f(q.copy(second = if (it == "Semua status") "" else it)) } }
        item { Pick(q.third, listOf("Terpopuler", "Rating tertinggi", "Update terbaru", "Judul A–Z")) { f(q.copy(third = it)) } }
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
    item { Panel { T("Membaca", 20, bold = true)
        Opt("Mode baca", "Gulir atau per halaman.") { Pick(S.str("mode", "Gulir"), listOf("Gulir", "Halaman")) { S.edit { putString("mode", it) } } }
        Opt("Lebar halaman", "Ukuran di layar lebar.") { Pick(S.str("width", "Sedang"), listOf("Sempit", "Sedang", "Lebar")) { S.edit { putString("width", it) } } }
        Sw("gap", "Jarak antar halaman", "Beri celah di antara halaman.") } }
    item { Panel { T("Data", 20, bold = true)
        var sure by remember { mutableStateOf(false) }
        Btn("Hapus riwayat baca", true) { S.edit { remove("read"); remove("hist") }; noHist(); S.msg = "Riwayat dihapus" }
        Btn(if (sure) "Yakin? Ketuk lagi" else "Atur ulang semuanya", true) { if (sure) { S.edit { clear() }; cleared(); sure = false } else sure = true } } }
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
        T(S.str("name", "Pembaca Baru").trim().take(1).uppercase(), size * 2 / 5, Color.White, true)
    }
}

fun LazyListScope.profile(saved: Int, recent: List<Title>, open: (Title) -> Unit, all: () -> Unit) {
    item {
        val c = LocalPal.current
        Column(Modifier.fillMaxWidth().reveal().clip(RoundedCornerShape(28.dp)).background(c.s1)
            .background(Brush.verticalGradient(listOf(c.ac.copy(.16f), Color.Transparent))).border(1.dp, c.line, RoundedCornerShape(28.dp)).padding(24.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
            Box(Modifier.border(2.dp, c.ac, CircleShape).padding(6.dp)) { Avatar(104) }
            T(S.str("name", "Pembaca Baru"), 30, bold = true)
            T(S.str("bio", "Suka begadang demi satu chapter lagi."), 16, c.tx2)
            Chip("Level ${1 + S.read().size / 5}") {}
        }
    }
    item { Stats(S.read().size to "Chapter dibaca", S.read().map { it.substringBefore(':') }.toSet().size to "Judul dibuka", saved to "Disimpan") }
    item { Row(verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f)) { Head("Aktivitas ", "terakhir") }
        Box(Modifier.tap(f = all)) { T("Lihat semua →", 13, LocalPal.current.ac, true) } } }
    item { if (recent.isEmpty()) T("Belum ada aktivitas.", 13, LocalPal.current.tx2) else Strip(recent.take(8), false, open) }
    item { Panel {
        val c = LocalPal.current
        var name by remember { mutableStateOf(S.str("name", "Pembaca Baru")) }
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
    item { Stats(ALL.size to "Judul", 4 to "Kategori", THEMES.size to "Tema") }
    item { T("Medsos", 20, bold = true) }
    item { Panel {
        val uri = LocalUriHandler.current
        Box(Modifier.tap(.98f) { uri.openUri("https://instagram.com/fathanmufadhil1") }) { Line("ig", "Instagram", "@fathanmufadhil1") { Icon("next", LocalPal.current.tx2) } }
        HorizontalDivider(color = LocalPal.current.line)
        Box(Modifier.tap(.98f) { uri.openUri("https://www.tiktok.com/@mufadhil4") }) { Line("tt", "TikTok", "@mufadhil4") { Icon("next", LocalPal.current.tx2) } } } }
    item { T("Doujinku · dibuat oleh EX Lexiaa", 12, LocalPal.current.tx2) }
}

/** port dari pageSVG() */
@Composable fun Page(t: Title, ch: Int, p: Int) = Canvas(Modifier.fillMaxWidth().aspectRatio(2 / 3f).background(Color(0xFFFDFCF8))) {
    var a = t.id * 1000 + ch * 31 + p * 7
    fun f(): Float {
        a += 0x6D2B79F5
        var x = (a xor (a ushr 15)) * (1 or a)
        x = (x + (x xor (x ushr 7)) * (61 or x)) xor x
        return ((x xor (x ushr 14)).toUInt().toDouble() / 4294967296.0).toFloat()
    }
    val k = size.width / 800f
    val ink = Color(0xFF111111)
    val hs = List(3 + (f() * 2).toInt()) { .7f + f() }
    var y = 26f
    hs.forEach { hh ->
        val rh = (1148f - (hs.size - 1) * 16) * hh / hs.sum()
        val cols = if (f() > .45f) 2 else 1
        val split = .35f + f() * .3f
        var x = 26f
        repeat(cols) { col ->
            val w = if (cols == 1) 748f else 732f * if (col == 1) 1 - split else split
            val hue = (t.h + f() * 80 - 40 + 360).toInt()
            val light = (82 + f() * 12) / 100
            fun box(fill: Color, o: Offset, s: Size, oval: Boolean = false) {
                if (oval) { drawOval(fill, o * k, s * k); drawOval(ink, o * k, s * k, style = Stroke(4 * k)) }
                else { drawRect(fill, o * k, s * k); drawRect(ink, o * k, s * k, style = Stroke(5 * k)) }
            }
            box(hsl(hue, .35f, light), Offset(x, y), Size(w, rh))
            val cx = x + w * (.3f + f() * .4f); val cy = y + rh * (.55f + f() * .2f); val r = minOf(w, rh) * (.16f + f() * .12f)
            box(hsl(hue, .45f, .55f), Offset(cx - r * .55f, cy - r * 1.45f), Size(r * 1.1f, r * 1.1f), true)
            val body = Path().apply { moveTo((cx - r) * k, (y + rh - 3) * k); quadraticTo(cx * k, (cy - r * .5f) * k, (cx + r) * k, (y + rh - 3) * k); close() }
            drawPath(body, hsl(hue, .5f, .38f)); drawPath(body, ink, style = Stroke(4 * k))
            if (f() > .3f) {
                val bx = x + w * if (f() > .5f) .72f else .28f; val by = y + rh * .22f
                val bw = minOf(w * .22f, 90f); val bh = minOf(rh * .14f, 44f)
                box(Color.White, Offset(bx - bw, by - bh), Size(bw * 2, bh * 2), true)
                drawLine(ink, Offset(bx - bw * .5f, by - 4) * k, Offset(bx + bw * .5f, by - 4) * k, 4 * k)
                drawLine(ink, Offset(bx - bw * .35f, by + 10) * k, Offset(bx + bw * .35f, by + 10) * k, 4 * k)
            }
            x += w + 16
        }
        y += rh + 16
    }
}

fun LazyListScope.reader(t: Title, ch: Int, back: () -> Unit, to: (Int) -> Unit) {
    item { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("", true, "back", back); Box(Modifier.weight(1f)) { T(t.name, 16, bold = true, lines = 1) }
        Pick("Ch. $ch", (1..t.ch).map { "Ch. $it" }) { to(it.drop(4).toInt()) } } }
    item {
        var p by remember { mutableIntStateOf(1) }
        val max = when (S.str("width", "Sedang")) { "Sempit" -> 520; "Lebar" -> 1100; else -> 760 }
        Box(Modifier.fillMaxWidth(), Alignment.Center) {
            Column(Modifier.widthIn(max = max.dp), Arrangement.spacedBy(if (S.on("gap")) 14.dp else 0.dp)) {
                if (S.str("mode", "Gulir") == "Gulir") (1..8).forEach { Page(t, ch, it) }
                else {
                    Box(Modifier.pointerInput(ch) { detectTapGestures { o ->
                        if (o.x > size.width / 2) { if (p < 8) p++ else if (ch < t.ch) to(ch + 1) else S.msg = "Ini chapter terbaru" }
                        else { if (p > 1) p-- else if (ch > 1) to(ch - 1) } } }) { Page(t, ch, p) }
                    T("$p / 8", bold = true)
                }
            }
        }
    }
    item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (ch > 1) Btn("Sebelumnya", true, "back") { to(ch - 1) }
        if (ch < t.ch) Btn("Berikutnya", icon = "next") { to(ch + 1) } } }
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
