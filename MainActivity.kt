package id.doujinku

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val sp = getSharedPreferences("dk", MODE_PRIVATE)
        S.init(sp, assets)
        Doujin.init(this)
        Sync.init(this)
        setContent { Root(sp) }
    }
    // ambil data terbaru tiap app dibuka, kirim sisa antrean tiap ditinggal
    override fun onResume() { super.onResume(); Sync.syncNow() }
    override fun onStop() { super.onStop(); Sync.syncNow() }
}

@Composable fun Root(sp: SharedPreferences) {
    var theme by remember { mutableIntStateOf(sp.getInt("theme", 0)) }
    var adult by remember { mutableStateOf(sp.getBoolean("adult", false)) }
    val c = THEMES[theme]
    val bg by animateColorAsState(c.bg, tween(450), label = "bg")
    fun setTheme(i: Int) { theme = i; sp.edit().putInt("theme", i).apply() }
    val act = LocalContext.current as? android.app.Activity
    val perf = S.perf()
    LaunchedEffect(perf) { act?.let { fastScreen(it, perf == 2) } }
    CompositionLocalProvider(LocalPal provides c) {
        if (!adult) Gate(bg) { adult = true; sp.edit().putBoolean("adult", true).apply() }
        else Main(theme, bg, ::setTheme)
    }
}

@Suppress("DEPRECATION")
private fun fastScreen(a: android.app.Activity, on: Boolean) {
    val display = a.windowManager.defaultDisplay
    val now = display.mode
    val best = display.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }.maxByOrNull { it.refreshRate }
    a.window.attributes = a.window.attributes.apply { preferredDisplayModeId = if (on) best?.modeId ?: 0 else 0 }
}

/** Gerbang umur: konten dari sumber-sumber ini 18+, jadi tidak ada yang dimuat sebelum disetujui. */
@Composable fun Gate(bg: Color, ok: () -> Unit) {
    val c = LocalPal.current
    val act = LocalContext.current as? android.app.Activity
    Column(Modifier.fillMaxSize().background(bg).systemBarsPadding().padding(28.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Box(Modifier.reveal().size(86.dp).rotate(-6f).background(c.ac, RoundedCornerShape(26.dp)), Alignment.Center) { T("18+", 34, c.on, true) }
        T("Konten dewasa", 28, bold = true, m = Modifier.reveal(80))
        T("Doujinku menampilkan bacaan dewasa dari beberapa situs. Lanjutkan hanya kalau kamu sudah berusia 18 tahun atau lebih.", 14, c.tx2, m = Modifier.reveal(140))
        Box(Modifier.reveal(200)) { Btn("Saya 18 tahun ke atas", icon = "play", f = ok) }
        Box(Modifier.reveal(260)) { Btn("Keluar", true) { act?.finish() } }
    }
}

private fun typeOf(cat: String) = DoujinPages.TYPES.firstOrNull { it.first == cat }?.second ?: ""

@Composable fun Main(theme: Int, bg: Color, setTheme: (Int) -> Unit) {
    val c = LocalPal.current
    var marks by remember { mutableStateOf(loadTitles("marks2")) }
    var hist by remember { mutableStateOf(loadTitles("hist2")) }
    LaunchedEffect(Sync.rev) { marks = loadTitles("marks2"); hist = loadTitles("hist2") }
    var stack by remember { mutableStateOf(listOf("home")) }
    var query by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("Semua") }
    var flt by remember { mutableStateOf(Flt()) }
    var page by remember { mutableIntStateOf(1) }
    // beranda
    var home by remember { mutableStateOf<Map<String, List<Title>>?>(null) }
    var homeErr by remember { mutableStateOf("") }
    var homeKey by remember { mutableStateOf("") }
    var hRetry by remember { mutableIntStateOf(0) }
    // jelajah
    var list by remember { mutableStateOf<List<Title>?>(null) }
    var hasNext by remember { mutableStateOf(false) }
    var listErr by remember { mutableStateOf("") }
    var listKey by remember { mutableStateOf("") }
    var lRetry by remember { mutableIntStateOf(0) }
    // daftar lengkap (Lihat semua / kategori)
    var dTitle by remember { mutableStateOf("") }
    var dType by remember { mutableStateOf("") }
    var dSort by remember { mutableStateOf("update") }
    var dPage by remember { mutableIntStateOf(1) }
    var dList by remember { mutableStateOf<List<Title>?>(null) }
    var dNext by remember { mutableStateOf(false) }
    var dErr by remember { mutableStateOf("") }
    var dKey by remember { mutableStateOf("") }
    var dRetryN by remember { mutableIntStateOf(0) }
    var cats by remember { mutableStateOf<Map<String, List<Title>>>(emptyMap()) }
    var catsKey by remember { mutableStateOf("") }
    // detail + baca
    var sel by remember { mutableStateOf<Title?>(null) }
    var chs by remember { mutableStateOf<List<MChapter>?>(null) }
    var detErr by remember { mutableStateOf("") }
    var dRetry by remember { mutableIntStateOf(0) }
    var want by remember { mutableStateOf<String?>(null) }
    var cur by remember { mutableIntStateOf(0) }
    var pages by remember { mutableStateOf<List<String>?>(null) }
    var pageErr by remember { mutableStateOf("") }
    var pRetry by remember { mutableIntStateOf(0) }

    val cols = maxOf(2, (LocalConfiguration.current.screenWidthDp - 18) / (if (S.on("dense")) 118 else 150))
    val srcKey = DoujinPages.SOURCES.joinToString("") { if (S.on("src_${it.first}")) "1" else "0" }
    val route = stack.last()

    fun go(r: String) { stack = stack + r }
    fun back() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun saveHist(t: Title) { hist = (listOf(t) + hist.filter { it.id != t.id }).take(60); saveTitles("hist2", hist) }
    fun open(t: Title) { if (sel?.id != t.id) { sel = t; chs = null; detErr = ""; pages = null }; go("detail") }
    fun goChapter(i: Int) {
        val t = sel ?: return
        val l = chs ?: return
        if (i !in l.indices) return
        cur = i; S.open(t.id, l[i].id); saveHist(t); Sync.opened(t, l[i])
        if (stack.last() != "baca") go("baca")
    }
    fun pick(l: List<MChapter>, t: Title, w: String): Int =
        if (w == "auto") l.indexOfFirst { it.id == S.str("last${t.id}", "") }.let { if (it >= 0) it else 0 } else l.indexOfFirst { it.id == w }
    fun startRead(t: Title, cid: String? = null) {
        val l = chs
        if (sel?.id == t.id && l != null) { val i = pick(l, t, cid ?: "auto"); if (i >= 0) goChapter(i); return }
        if (sel?.id != t.id) { sel = t; chs = null; detErr = ""; pages = null }
        want = cid ?: "auto"
        if (stack.last() != "detail") go("detail")
        S.msg = "Menyiapkan bacaan…"
    }
    fun listAll(title: String, type: String, sort: String) { dTitle = title; dType = type; dSort = sort; dPage = 1; dList = null; dErr = ""; go("daftar") }
    fun exploreGenre(g: String) { cat = "Semua"; query = ""; flt = Flt(genre = g); page = 1; go("cari") }

    BackHandler(stack.size > 1) { back() }

    // ---- beranda: tiga baris (update / populer / baru) dari semua sumber yang menyala
    LaunchedEffect(srcKey, hRetry) {
        val k = srcKey + hRetry
        if (homeKey == k) return@LaunchedEffect
        home = null; homeErr = ""
        try {
            val rs = withContext(Dispatchers.Default) {
                coroutineScope {
                    listOf("update", "popular").map { s ->
                        async {
                            try { Result.success(DoujinPages.page("", s, 1).items.map { it.toTitle() }.take(30)) }
                            catch (e: java.util.concurrent.CancellationException) { throw e }
                            catch (e: Exception) { Result.failure<List<Title>>(e) }
                        }
                    }.awaitAll()
                }
            }
            home = listOf("update", "popular").zip(rs.map { it.getOrNull().orEmpty() }).toMap()
            if (rs.all { it.isFailure }) homeErr = (rs.first().exceptionOrNull()?.message ?: "Semua sumber gagal dimuat").take(220)
            homeKey = k
        } catch (e: java.util.concurrent.CancellationException) { throw e }
        catch (e: Exception) { home = emptyMap(); homeErr = (e.message ?: "Gagal memuat").take(220) }
    }

    // ---- baris per kategori di beranda (dimuat berurutan supaya sumber tidak kewalahan)
    LaunchedEffect(srcKey, hRetry) {
        val k = srcKey + hRetry
        if (catsKey == k) return@LaunchedEffect
        cats = emptyMap()
        for ((label, type) in DoujinPages.TYPES.filter { it.second.isNotEmpty() && it.second != "toon" }) {
            try {
                val r = withContext(Dispatchers.Default) { DoujinPages.page(type, "update", 1).items.map { it.toTitle() }.take(20) }
                cats = cats + (label to r)
            } catch (e: java.util.concurrent.CancellationException) { throw e }
            catch (e: Exception) { cats = cats + (label to emptyList()) }
        }
        catsKey = k
    }

    // ---- daftar lengkap satu kategori / urutan
    LaunchedEffect(route == "daftar", srcKey, dType, dSort, dPage, dRetryN) {
        if (route != "daftar") return@LaunchedEffect
        val k = "$srcKey|$dType|$dSort|$dPage|$dRetryN"
        if (dKey == k) return@LaunchedEffect
        dList = null; dErr = ""
        try {
            val r = withContext(Dispatchers.Default) {
                val x = DoujinPages.page(dType, dSort, dPage)
                x.items.map { it.toTitle() } to x.hasNext
            }
            dList = r.first; dNext = r.second; dKey = k
        } catch (e: java.util.concurrent.CancellationException) { throw e }
        catch (e: Exception) { dList = emptyList(); dNext = false; dErr = (e.message ?: "Gagal memuat").take(220) }
    }

    // ---- jelajah / cari
    LaunchedEffect(route == "cari", srcKey, cat, flt, query, page, lRetry) {
        if (route != "cari") return@LaunchedEffect
        val k = "$srcKey|$cat|${flt.genre}|${flt.src}|${flt.sort}|${query.trim()}|$page|$lRetry"
        if (listKey == k) return@LaunchedEffect
        if (query.isNotBlank()) delay(450)
        list = null; listErr = ""
        try {
            val r = withContext(Dispatchers.Default) {
                val x = DoujinPages.page(typeOf(cat), flt.sort, page, flt.genre, query.trim(), flt.src)
                x.items.map { it.toTitle() } to x.hasNext
            }
            list = r.first; hasNext = r.second; listKey = k
        } catch (e: java.util.concurrent.CancellationException) { throw e }
        catch (e: Exception) { list = emptyList(); hasNext = false; listErr = (e.message ?: "Gagal memuat").take(220) }
    }

    // ---- detail: info lengkap + daftar chapter
    LaunchedEffect(sel?.id, dRetry) {
        val t = sel ?: return@LaunchedEffect
        if (chs != null) return@LaunchedEffect
        detErr = ""
        try {
            val m = t.manga()
            val r = withContext(Dispatchers.Default) {
                coroutineScope {
                    val d = async { try { Doujin.detail(m) } catch (e: java.util.concurrent.CancellationException) { throw e } catch (e: Exception) { m } }
                    val cl = async { Doujin.chapters(m) }
                    d.await() to cl.await()
                }
            }
            if (sel?.id != t.id) return@LaunchedEffect
            val full = r.first.toTitle()
            sel = full; chs = r.second
            if (r.second.isEmpty()) detErr = "Belum ada chapter di sumber ini."
            val w = want
            if (w != null) {
                want = null
                val i = if (r.second.isEmpty()) -1 else pick(r.second, full, w)
                if (i >= 0) goChapter(i)
            }
        } catch (e: java.util.concurrent.CancellationException) { throw e }
        catch (e: Exception) { want = null; detErr = (e.message ?: "Gagal memuat judul").take(220) }
    }

    // ---- baca: gambar halaman chapter yang dipilih
    LaunchedEffect(sel?.id, cur, pRetry, route == "baca") {
        if (route != "baca") return@LaunchedEffect
        val ch = chs?.getOrNull(cur) ?: return@LaunchedEffect
        pages = null; pageErr = ""
        try {
            pages = withContext(Dispatchers.Default) { Doujin.pages(ch) }.ifEmpty { throw java.io.IOException("Chapter ini kosong.") }
        } catch (e: java.util.concurrent.CancellationException) { throw e }
        catch (e: Exception) { pageErr = (e.message ?: "Gagal memuat chapter").take(220) }
    }

    val extra = when (route) { "detail" -> sel?.id.orEmpty(); "baca" -> sel?.id.orEmpty() + "#" + cur; else -> "" }
    Column(Modifier.fillMaxSize().background(bg).systemBarsPadding()) {
        Row(Modifier.padding(16.dp, 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).rotate(-6f).background(c.ac, RoundedCornerShape(11.dp)), Alignment.Center) { T("D", 17, c.on, true) }
            Row { T("Doujin", 22, bold = true); T("ku", 22, c.ac, true) }
            BasicTextField(query, { query = it; page = 1; if (stack.last() != "cari") go("cari") }, Modifier.weight(1f).background(c.s1, CircleShape).border(1.dp, c.line, CircleShape).padding(14.dp, 11.dp),
                singleLine = true, textStyle = TextStyle(c.tx, 14.sp, fontFamily = S.body), cursorBrush = SolidColor(c.ac),
                decorationBox = { inner -> Row(verticalAlignment = Alignment.CenterVertically) { Icon("search", c.tx2, 16); Spacer(Modifier.width(8.dp))
                    Box { if (query.isEmpty()) T("Cari judul…", color = c.tx2, lines = 1); inner() } } })
            Box(Modifier.size(42.dp).tap(.88f) { setTheme(if (theme == 0) 1 else 0) }.background(c.s1, CircleShape).border(1.dp, c.line, CircleShape), Alignment.Center) {
                Icon(if (theme in listOf(1, 3, 7)) "moon" else "sun")
            }
            Avatar(42) { go("profil") }
        }
        AnimatedContent(route to extra, Modifier.weight(1f), transitionSpec = {
            if (!S.anim()) EnterTransition.None togetherWith ExitTransition.None
            else (fadeIn(tween(500)) + slideInVertically(tween(500, easing = Ease)) { 40 }) togetherWith fadeOut(tween(150))
        }, label = "view") { view ->
            val r = view.first
            Scroller { ls -> LazyColumn(Modifier.fillMaxSize(), ls, contentPadding = PaddingValues(16.dp, 14.dp), verticalArrangement = Arrangement.spacedBy(if (r == "baca" && !S.on("gap")) 0.dp else 14.dp)) {
                when (r) {
                    "home" -> {
                        val feat = home?.get("update").orEmpty().filter { it.cover != null }.take(5)
                        item {
                            if (feat.isNotEmpty()) Hero(feat, { open(it) }, { startRead(it) })
                            else if (home != null && homeErr.isNotEmpty()) Panel { T(homeErr, 14); Btn("Coba lagi", true) { hRetry++ } }
                            else Pulse(Modifier.fillMaxWidth().height(350.dp).clip(RoundedCornerShape(28.dp)))
                        }
                        hist.firstOrNull()?.let { t ->
                            item { Head("Lanjutkan ", "membaca") }
                            item { Btn(t.name, true, "play") { startRead(t) } }
                        }
                        item { Head("Kategori", "") }
                        items(listOf("Manga" to 350, "Manhwa" to 215, "Manhua" to 28, "Lokal" to 150).chunked(2)) { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { (n, h) ->
                                Box(Modifier.weight(1f).height(118.dp).reveal(70).tap { listAll(n, typeOf(n), "update") }.clip(RoundedCornerShape(22.dp)).art(h).padding(16.dp), Alignment.BottomStart) { T(n, 20, Color.White, true) }
                            } }
                        }
                        item { Head("Update ", "terbaru") }
                        val up = home?.get("update")
                        if (up == null) items(2) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { repeat(cols) { Pulse(Modifier.weight(1f).aspectRatio(3 / 4.2f)) } } }
                        else if (up.isEmpty()) item { T("Belum ada judul. Cek sumber di Atur.", 13, c.tx2) }
                        else {
                            grid(up.take(cols * 4), cols) { open(it) }
                            item { Box(Modifier.tap(.95f) { listAll("Update terbaru", "", "update") }) { T("Lihat semua →", 13, c.ac, true) } }
                        }
                        item { Head("Paling ", "populer") }
                        val pop = home?.get("popular")
                        item {
                            if (home == null) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { repeat(2) { Pulse(Modifier.width(138.dp).aspectRatio(3 / 4.2f)) } }
                            else if (pop.isNullOrEmpty()) T("Belum ada judul populer.", 13, c.tx2)
                            else Strip(pop, true) { open(it) }
                        }
                        if (!pop.isNullOrEmpty()) item { Box(Modifier.tap(.95f) { listAll("Paling populer", "", "popular") }) { T("Lihat semua →", 13, c.ac, true) } }
                        DoujinPages.TYPES.filter { it.second.isNotEmpty() && it.second != "toon" }.forEach { (label, type) ->
                            val l = cats[label]
                            if (l == null || l.isNotEmpty()) {
                                item { Head("$label ", "pilihan") }
                                item {
                                    if (l == null) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { repeat(2) { Pulse(Modifier.width(138.dp).aspectRatio(3 / 4.2f)) } }
                                    else Strip(l, false) { open(it) }
                                }
                                if (l != null) item { Box(Modifier.tap(.95f) { listAll(label, type, "update") }) { T("Lihat semua $label →", 13, c.ac, true) } }
                            }
                        }
                    }
                    "daftar" -> {
                        item { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Btn("", true, "back") { back() }; T(dTitle, 24, bold = true) } }
                        val res = dList
                        if (res == null) items(3) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { repeat(cols) { Pulse(Modifier.weight(1f).aspectRatio(3 / 4.2f)) } } }
                        else {
                            if (res.isEmpty()) item { Panel { T(if (dErr.isNotEmpty()) dErr else "Belum ada judul di kategori ini.", 14); if (dErr.isNotEmpty()) Btn("Coba lagi", true) { dRetryN++ } } }
                            else item { T("${res.size} judul${if (dNext) "+" else ""}  ·  halaman $dPage", 13, c.tx2) }
                            grid(res, cols) { open(it) }
                            item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (dPage > 1) Btn("Sebelumnya", true, "back") { dPage-- }
                                if (dNext) Btn("Berikutnya", icon = "next") { dPage++ } } }
                        }
                    }
                    "cari" -> {
                        item { Head("Cari & Jelajah", "") }
                        item { BasicTextField(query, { query = it; page = 1 }, Modifier.fillMaxWidth().background(c.s1, CircleShape).border(1.dp, c.line, CircleShape).padding(16.dp, 12.dp),
                            singleLine = true, textStyle = TextStyle(c.tx, 14.sp), cursorBrush = SolidColor(c.ac),
                            decorationBox = { inner -> if (query.isEmpty()) T("Ketik judul…", color = c.tx2); inner() }) }
                        item { LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(DoujinPages.TYPES.map { it.first }) { k -> Chip(k, cat == k) { cat = k; page = 1 } } } }
                        item { Filters(flt) { flt = it; page = 1 } }
                        val res = list
                        if (res == null) items(3) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { repeat(cols) { Pulse(Modifier.weight(1f).aspectRatio(3 / 4.2f)) } } }
                        else {
                            if (res.isEmpty()) item { Panel { T(if (listErr.isNotEmpty()) listErr else "Tidak ada judul untuk filter ini.", 14); if (listErr.isNotEmpty()) Btn("Coba lagi", true) { lRetry++ } } }
                            else item { T("${res.size} judul${if (hasNext) "+" else ""}  ·  halaman $page", 13, c.tx2) }
                            grid(res, cols) { open(it) }
                            item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (page > 1) Btn("Sebelumnya", true, "back") { page-- }
                                if (hasNext) Btn("Berikutnya", icon = "next") { page++ } } }
                        }
                    }
                    "pustaka" -> {
                        item { Head("Pustaka", "") }
                        item { T("Disimpan (${marks.size})", bold = true) }
                        grid(marks, cols) { open(it) }
                        item { T("Riwayat (${hist.size})", bold = true) }
                        grid(hist, cols) { open(it) }
                    }
                    "atur" -> settings(theme, setTheme, { hist = emptyList() }) { marks = emptyList(); hist = emptyList(); setTheme(0) }
                    "profil" -> profile(marks.size, hist, { open(it) }) { go("pustaka") }
                    "tentang" -> about { back() }
                    "detail" -> {
                        val t = sel
                        if (t == null) item { T("Tidak ada judul dipilih.", 14, c.tx2) }
                        else {
                            item { Btn("Kembali", true, "back") { back() } }
                            item { Box(Modifier.fillMaxWidth(), Alignment.Center) { Box(Modifier.width(220.dp).reveal()) { Cover(t) } } }
                            item { T(t.name, 30, bold = true) }
                            item { T(listOfNotNull(t.rate?.let { "★ $it" }, t.src, t.status.ifBlank { null }).joinToString("  ·  "), 13, c.tx2) }
                            if (t.genres.isNotEmpty()) item { LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(t.genres) { g -> Chip(g) { exploreGenre(g) } } } }
                            val saved = marks.any { it.id == t.id }
                            val last = S.str("last${t.id}", "")
                            item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Btn(if (last.isNotEmpty()) "Lanjut baca" else "Mulai baca", icon = "play") { startRead(t) }
                                Btn(if (saved) "Disimpan" else "Simpan", true, "mark") { marks = if (saved) marks.filter { it.id != t.id } else marks + t; saveTitles("marks2", marks); Sync.save(t, !saved) }
                            } }
                            if (t.syn.isNotBlank()) item { T(t.syn, 15) }
                            item { Head("Daftar ", "chapter") }
                            val l = chs
                            if (l == null && detErr.isEmpty()) items(3) { Pulse(Modifier.fillMaxWidth().height(48.dp)) }
                            else if (l == null) item { Panel { T(detErr, 14); Btn("Coba lagi", true) { dRetry++ } } }
                            else {
                                if (detErr.isNotEmpty()) item { T(detErr, 14, c.tx2) }
                                val seen = S.chapters()
                                items(l.size) { idx ->
                                    val i = l.size - 1 - idx
                                    val ch = l[i]
                                    val done = ch.id in seen
                                    Row(Modifier.fillMaxWidth().tap(.97f) { goChapter(i) }.background(c.s1, RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.weight(1f)) { T(ch.label, color = if (done) c.tx2 else c.tx, bold = true) }
                                        if (ch.publishAt.isNotBlank()) T(ch.publishAt, 12, c.tx2, lines = 1)
                                    }
                                }
                            }
                        }
                    }
                    "baca" -> {
                        val t = sel
                        val l = chs
                        if (t != null && l != null) reader(t, l, cur, pages, pageErr, { pRetry++ }, { back() }) { goChapter(it) }
                    }
                }
            } }
        }
        Toast()
        Row(Modifier.padding(10.dp).background(c.s1, RoundedCornerShape(22.dp)).border(1.dp, c.line, RoundedCornerShape(22.dp)).padding(6.dp)) {
            listOf(Triple("home", "Beranda", "home"), Triple("cari", "Cari", "search"), Triple("pustaka", "Pustaka", "mark"), Triple("profil", "Profil", "user"), Triple("atur", "Atur", "set"), Triple("tentang", "Tentang", "info")).forEach { (r, label, ic) ->
                val on = route == r
                val tint by animateColorAsState(if (on) c.ac else c.tx2, tween(250), label = "nav")
                Column(Modifier.weight(1f).tap(.9f) { stack = listOf(r) }.background(if (on) c.ac.copy(.14f) else Color.Transparent, RoundedCornerShape(16.dp)).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(ic, tint); T(label, 11, tint, true)
                }
            }
        }
    }
}

@Composable fun Head(a: String, em: String) = Row(Modifier.padding(top = 20.dp).reveal()) { T(a, 22, bold = true); T(em, 22, LocalPal.current.ac, true) }

@Composable fun Cover(t: Title, rank: Int = 0) = Box(Modifier.fillMaxWidth().aspectRatio(3 / 4.2f).clip(RoundedCornerShape(16.dp)).then(if (t.cover == null || S.perf() > 0) Modifier.art(t.h) else Modifier.background(hsl(t.h, .4f, .18f)))) {
    if (t.cover != null) Img(t.cover, Doujin.refererOfId(t.id), Modifier.fillMaxSize())
    else {
        T(t.name.take(1), 100, Color.White.copy(.2f), true, m = Modifier.align(Alignment.TopEnd).rotate(8f))
        if (rank == 0) T(t.name, 13, Color.White, true, 3, Modifier.align(Alignment.BottomStart).padding(10.dp))
    }
    T(t.src.uppercase(), 10, Color.White, true, m = Modifier.padding(9.dp).background(Color.Black.copy(.5f), CircleShape).padding(8.dp, 3.dp))
    if (rank > 0) T("$rank", 44, Color.White, true, m = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp))
}

@Composable fun Card(t: Title, m: Modifier, rank: Int = 0, open: (Title) -> Unit) = Column(m.reveal(t.slot * 55).tap(.95f) { open(t) }) {
    Cover(t, rank)
    T(t.name, 14, bold = true, lines = 2, m = Modifier.padding(top = 10.dp))
    T(listOfNotNull(t.rate?.let { "★ $it" }, t.src).joinToString(" · "), 12, LocalPal.current.tx2)
}

@Composable fun Strip(l: List<Title>, ranked: Boolean, open: (Title) -> Unit) = LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    items(l.size) { Card(l[it], Modifier.width(138.dp), if (ranked) it + 1 else 0, open) }
}

fun LazyListScope.grid(l: List<Title>, cols: Int, open: (Title) -> Unit) = items(l.chunked(cols)) { row ->
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        row.forEach { Card(it, Modifier.weight(1f), open = open) }
        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable fun Hero(feat: List<Title>, open: (Title) -> Unit, read: (Title) -> Unit) {
    var n by remember(feat) { mutableIntStateOf(0) }
    val lively = S.perf() > 0
    LaunchedEffect(n, feat, lively) { if (lively) { delay(5200); n = (n + 1) % feat.size } }
    val float by rememberInfiniteTransition(label = "f").animateFloat(0f, -8f, infiniteRepeatable(tween(3500), RepeatMode.Reverse), label = "y")
    Box(Modifier.fillMaxWidth().height(350.dp).reveal().clip(RoundedCornerShape(28.dp))) {
        Crossfade(n, animationSpec = tween(800), label = "slide") { i ->
            val t = feat[i.coerceIn(0, feat.lastIndex)]
            Box(Modifier.fillMaxSize().art(t.h, 11f)) {
                Img(t.cover, Doujin.refererOfId(t.id), Modifier.fillMaxSize().alpha(.55f))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.3f to Color.Transparent, 1f to Color.Black.copy(.82f))))
                T(t.name.take(1), 210, Color.White.copy(.13f), true, m = Modifier.align(Alignment.TopEnd).offset { IntOffset(0, if (lively) float.dp.roundToPx() else 0) })
                Column(Modifier.align(Alignment.BottomStart).padding(22.dp, 26.dp, 22.dp, 48.dp), Arrangement.spacedBy(9.dp)) {
                    T("${t.src} · UPDATE TERBARU", 12, Color.White, true, m = Modifier.reveal())
                    T(t.name, 30, Color.White, true, 3, Modifier.reveal(100))
                    Row(Modifier.reveal(260), Arrangement.spacedBy(10.dp)) { Btn("Baca sekarang", icon = "play") { read(t) }; Btn("Detail", true) { open(t) } }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomStart).padding(22.dp, 20.dp), Arrangement.spacedBy(6.dp)) {
            feat.indices.forEach { i ->
                val w by animateDpAsState(if (i == n) 28.dp else 8.dp, tween(400), label = "dot")
                Box(Modifier.size(w, 8.dp).clip(CircleShape).background(Color.White.copy(if (i == n) 1f else .4f)).tap { n = i })
            }
        }
    }
}
