package id.doujinku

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
import kotlinx.coroutines.delay

class Title(val id: Int, r: List<String>) {
    val name = r[0]; val type = r[1]; val genres = r[2].split(","); val author = r[3]; val syn = r[4]
    val h: Int; val rate: Double; val views: Int; val ch: Int; val done: Boolean; val upd: Int
    init {
        var a = (id - 1) * 97 + 13
        fun f(): Double {
            a += 0x6D2B79F5
            var t = (a xor (a ushr 15)) * (1 or a)
            t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
            return (t xor (t ushr 14)).toUInt().toDouble() / 4294967296.0
        }
        h = (f() * 360).toInt(); rate = Math.round((3.9 + f() * 1.1) * 10) / 10.0
        views = (40000 + f() * f() * 2600000).toInt(); ch = (12 + f() * 140).toInt()
        done = f() <= .3; upd = (f() * 30).toInt()
    }
}
val ALL = RAW.mapIndexed { i, r -> Title(i + 1, r) }

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val sp = getSharedPreferences("dk", MODE_PRIVATE)
        S.init(sp, assets)
        setContent {
            var theme by remember { mutableIntStateOf(sp.getInt("theme", 0)) }
            var marks by remember { mutableStateOf(sp.getString("marks", "")!!.split(",").mapNotNull { it.toIntOrNull() }) }
            var q by remember { mutableStateOf(Triple("", "", "Terpopuler")) }
            var hist by remember { mutableStateOf(sp.getString("hist", "")!!.split(",").mapNotNull { it.toIntOrNull() }) }
            var stack by remember { mutableStateOf(listOf("home")) }
            var query by remember { mutableStateOf("") }
            var cat by remember { mutableStateOf("Semua") }
            val c = THEMES[theme]
            val cols = maxOf(2, (LocalConfiguration.current.screenWidthDp - 18) / (if (S.on("dense")) 118 else 150))
            val bg by animateColorAsState(c.bg, tween(450), label = "bg")
            fun go(r: String) { stack = stack + r }
            fun setTheme(i: Int) { theme = i; sp.edit().putInt("theme", i).apply() }
            fun open(t: Title) = go("d${t.id}")
            fun read(t: Title, n: Int = 0) { val ch = if (n > 0) n else S.num("last${t.id}", 1); S.open(t.id, ch); hist = listOf(t.id) + (hist - t.id); sp.edit().putString("hist", hist.joinToString(",")).apply(); go("r${t.id}:$ch") }
            fun search(k: String) { cat = k; go("cari") }
            BackHandler(stack.size > 1) { stack = stack.dropLast(1) }
            CompositionLocalProvider(LocalPal provides c) {
                Column(Modifier.fillMaxSize().background(bg).systemBarsPadding()) {
                    Row(Modifier.padding(16.dp, 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Box(Modifier.size(32.dp).rotate(-6f).background(c.ac, RoundedCornerShape(11.dp)), Alignment.Center) { T("D", 17, c.on, true) }
                        Row { T("Doujin", 22, bold = true); T("ku", 22, c.ac, true) }
                        BasicTextField(query, { query = it; if (stack.last() != "cari") go("cari") }, Modifier.weight(1f).background(c.s1, CircleShape).border(1.dp, c.line, CircleShape).padding(14.dp, 11.dp),
                            singleLine = true, textStyle = TextStyle(c.tx, 14.sp, fontFamily = S.body), cursorBrush = androidx.compose.ui.graphics.SolidColor(c.ac),
                            decorationBox = { inner -> Row(verticalAlignment = Alignment.CenterVertically) { Icon("search", c.tx2, 16); Spacer(Modifier.width(8.dp))
                                Box { if (query.isEmpty()) T("Cari judul, genre…", color = c.tx2, lines = 1); inner() } } })
                        Box(Modifier.size(42.dp).tap(.88f) { setTheme(if (theme == 0) 1 else 0) }.background(c.s1, CircleShape).border(1.dp, c.line, CircleShape), Alignment.Center) {
                            Icon(if (theme in listOf(1, 3, 7)) "moon" else "sun")
                        }
                        Avatar(42) { go("profil") }
                    }
                    AnimatedContent(stack.last(), Modifier.weight(1f), transitionSpec = {
                        (fadeIn(tween(500)) + slideInVertically(tween(500, easing = Ease)) { 40 }) togetherWith fadeOut(tween(150))
                    }, label = "view") { route ->
                        Scroller { ls -> LazyColumn(Modifier.fillMaxSize(), ls, contentPadding = PaddingValues(16.dp, 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            val id = route.drop(1).substringBefore(':').toIntOrNull()
                            when {
                                route == "home" -> {
                                    item { Hero(::open, ::read) }
                                    hist.firstOrNull()?.let { h -> val t = ALL[h - 1]
                                        item { Head("Lanjutkan ", "membaca") }
                                        item { Btn(t.name, true, "play") { read(t) } } }
                                    item { Head("Kategori", "") }
                                    items(listOf("Manga" to 350, "Manhwa" to 215, "Manhua" to 28, "Lokal" to 150).chunked(2)) { row ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { (n, h) ->
                                            Box(Modifier.weight(1f).height(118.dp).reveal(70).tap { search(n) }.clip(RoundedCornerShape(22.dp)).art(h).padding(16.dp), Alignment.BottomStart) { T(n, 20, Color.White, true) }
                                        } }
                                    }
                                    item { Head("Paling ", "populer") }
                                    item { Strip(ALL.sortedByDescending { it.views }.take(10), true, ::open) }
                                    item { Head("Update ", "terbaru") }
                                    grid(ALL.sortedBy { it.upd }.take(12), cols, ::open)
                                    listOf("Manga", "Manhwa", "Manhua", "Lokal").forEach { k ->
                                        item { Head("$k ", "pilihan") }
                                        item { Strip(ALL.filter { it.type == k }, false, ::open) }
                                    }
                                }
                                route == "cari" -> {
                                    item { Head("Cari & Jelajah", "") }
                                    item { BasicTextField(query, { query = it }, Modifier.fillMaxWidth().background(c.s1, CircleShape).border(1.dp, c.line, CircleShape).padding(16.dp, 12.dp),
                                        singleLine = true, textStyle = TextStyle(c.tx, 14.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(c.ac),
                                        decorationBox = { inner -> if (query.isEmpty()) T("Ketik judul atau penulis…", color = c.tx2); inner() }) }
                                    item { LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(listOf("Semua", "Manga", "Manhwa", "Manhua", "Lokal")) { k -> Chip(k, cat == k) { cat = k } } } }
                                    item { Filters(q) { q = it } }
                                    val res = ALL.filter { (q.first.isEmpty() || q.first in it.genres) && (q.second.isEmpty() || it.done == (q.second == "Tamat")) && (cat == "Semua" || it.type == cat) && "${it.name} ${it.author} ${it.genres}".contains(query.trim(), true) }.sortedWith(when (q.third) { "Rating tertinggi" -> compareByDescending<Title> { it.rate }; "Update terbaru" -> compareBy<Title> { it.upd }; "Judul A–Z" -> compareBy<Title> { it.name }; else -> compareByDescending<Title> { it.views } })
                                    item { T("${res.size} judul ditemukan", 13, c.tx2) }
                                    grid(res, cols, ::open)
                                }
                                route == "pustaka" -> {
                                    item { Head("Pustaka", "") }
                                    item { T("Disimpan (${marks.size})", bold = true) }
                                    grid(marks.map { ALL[it - 1] }, cols, ::open)
                                    item { T("Riwayat (${hist.size})", bold = true) }
                                    grid(hist.map { ALL[it - 1] }, cols, ::open)
                                }
                                route == "atur" -> settings(theme, ::setTheme, { hist = emptyList() }) { marks = emptyList(); hist = emptyList(); setTheme(0) }
                                route == "profil" -> profile(marks.size, hist.map { ALL[it - 1] }, ::open) { go("pustaka") }
                                route == "tentang" -> about { stack = stack.dropLast(1) }
                                route[0] == 'd' && id != null -> { val t = ALL[id - 1]
                                    item { Btn("Kembali", true, "back") { stack = stack.dropLast(1) } }
                                    item { Box(Modifier.fillMaxWidth(), Alignment.Center) { Box(Modifier.width(220.dp).reveal()) { Cover(t) } } }
                                    item { T(t.name, 30, bold = true) }
                                    item { T("${t.author}  ·  ★ ${t.rate}  ·  ${t.type}  ·  ${if (t.done) "Tamat" else "Berjalan"}", 13, c.tx2) }
                                    item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Btn("Mulai baca", icon = "play") { read(t) }
                                        Btn(if (t.id in marks) "Disimpan" else "Simpan", true, "mark") { marks = if (t.id in marks) marks - t.id else marks + t.id; sp.edit().putString("marks", marks.joinToString(",")).apply() }
                                    } }
                                    item { T(t.syn, 15) }
                                    item { Head("Daftar ", "chapter") }
                                    items((t.ch downTo 1).take(30)) { n -> Box(Modifier.fillMaxWidth().tap(.97f) { read(t, n) }.background(c.s1, RoundedCornerShape(14.dp)).padding(14.dp)) { T("Chapter $n", bold = true) } }
                                }
                                id != null -> reader(ALL[id - 1], route.substringAfter(':').toInt(), { stack = stack.dropLast(1) }) { n -> stack = stack.dropLast(1); read(ALL[id - 1], n) }
                            }
                        } }
                    }
                    Toast()
                    Row(Modifier.padding(10.dp).background(c.s1, RoundedCornerShape(22.dp)).border(1.dp, c.line, RoundedCornerShape(22.dp)).padding(6.dp)) {
                        listOf(Triple("home", "Beranda", "home"), Triple("cari", "Cari", "search"), Triple("pustaka", "Pustaka", "mark"), Triple("profil", "Profil", "user"), Triple("atur", "Atur", "set"), Triple("tentang", "Tentang", "info")).forEach { (r, label, ic) ->
                            val on = stack.last() == r
                            val tint by animateColorAsState(if (on) c.ac else c.tx2, tween(250), label = "nav")
                            Column(Modifier.weight(1f).tap(.9f) { stack = listOf(r) }.background(if (on) c.ac.copy(.14f) else Color.Transparent, RoundedCornerShape(16.dp)).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(ic, tint); T(label, 11, tint, true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable fun Head(a: String, em: String) = Row(Modifier.padding(top = 20.dp).reveal()) { T(a, 22, bold = true); T(em, 22, LocalPal.current.ac, true) }

@Composable fun Cover(t: Title, rank: Int = 0) = Box(Modifier.fillMaxWidth().aspectRatio(3 / 4.2f).clip(RoundedCornerShape(16.dp)).art(t.h)) {
    T(t.name.take(1), 100, Color.White.copy(.2f), true, m = Modifier.align(Alignment.TopEnd).rotate(8f))
    T(t.type.uppercase(), 10, Color.White, true, m = Modifier.padding(9.dp).background(Color.Black.copy(.5f), CircleShape).padding(8.dp, 3.dp))
    if (rank > 0) T("$rank", 44, Color.White, true, m = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp))
    else T(t.name, 13, Color.White, true, 3, Modifier.align(Alignment.BottomStart).padding(10.dp))
}

@Composable fun Card(t: Title, m: Modifier, rank: Int = 0, open: (Title) -> Unit) = Column(m.reveal((t.id % 6) * 55).tap(.95f) { open(t) }) {
    Cover(t, rank)
    T(t.name, 14, bold = true, lines = 2, m = Modifier.padding(top = 10.dp))
    T("★ ${t.rate} · Ch. ${t.ch}", 12, LocalPal.current.tx2)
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

@Composable fun Hero(open: (Title) -> Unit, read: (Title) -> Unit) {
    val feat = remember { ALL.sortedByDescending { it.rate }.take(5) }
    var n by remember { mutableIntStateOf(0) }
    LaunchedEffect(n) { delay(5200); n = (n + 1) % feat.size }
    val float by rememberInfiniteTransition(label = "f").animateFloat(0f, -8f, infiniteRepeatable(tween(3500), RepeatMode.Reverse), label = "y")
    Box(Modifier.fillMaxWidth().height(350.dp).reveal().clip(RoundedCornerShape(28.dp))) {
        Crossfade(n, animationSpec = tween(800), label = "slide") { i ->
            val t = feat[i]
            Box(Modifier.fillMaxSize().art(t.h, 11f)) {
                T(t.name.take(1), 210, Color.White.copy(.13f), true, m = Modifier.align(Alignment.TopEnd).offset { IntOffset(0, float.dp.roundToPx()) })
                Column(Modifier.align(Alignment.BottomStart).padding(22.dp, 26.dp, 22.dp, 48.dp), Arrangement.spacedBy(9.dp)) {
                    T("${t.type} · PILIHAN MINGGU INI", 12, Color.White, true, m = Modifier.reveal())
                    T(t.name, 30, Color.White, true, 3, Modifier.reveal(100))
                    T(t.syn, 14, Color.White.copy(.86f), lines = 2, m = Modifier.reveal(180))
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
