package id.doujinku

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.IOException

/** Gabungan halaman dari lima sumber (Doujindesu, Dojing, Komiktap, KomikDewasa, AreaKomik). */
object DoujinPages {
    val SOURCES = listOf("desu" to "Doujindesu", "dojing" to "Dojing", "komiktap" to "Komiktap", "komdew" to "KomikDewasa", "area" to "AreaKomik")
    val TYPES = listOf("Semua" to "", "Manga" to "manga", "Manhwa" to "manhwa", "Manhua" to "manhua", "Lokal" to "lokal", "Toon" to "toon")
    val SORTS = listOf("Update" to "update", "Populer" to "popular", "Baru" to "latest")

    private class Src(val key: String, val load: suspend (Int) -> MsListing)

    private fun sources(type: String, sort: String, genre: String, term: String, only: String): List<Src> {
        val t = term.trim()
        val kw = t.ifEmpty { genre } // situs tanpa filter genre: genre dicari sebagai kata kunci
        fun on(k: String) = if (only.isNotEmpty()) only == k else S.on("src_$k")
        val out = ArrayList<Src>()
        if (on("desu") && type.isEmpty() && sort == "update") out += Src("desu") { p -> Doujin.desuList(kw.ifEmpty { null }, p) }
        listOf("dojing" to Dojing, "komiktap" to Komiktap, "komdew" to Komikdewasa).forEach { (k, site) ->
            val typed = type.isEmpty() || (k != "komdew" && type in listOf("manga", "manhwa", "manhua"))
            if (on(k) && typed) out += Src(k) { p ->
                when {
                    t.isNotEmpty() -> site.list(t, p)
                    type.isEmpty() && genre.isEmpty() && sort == "update" -> site.list(null, p)
                    k == "komdew" && genre.isNotEmpty() -> site.list(genre, p)
                    else -> site.filtered(type, genre, p, sort)
                }
            }
        }
        if (on("area") && sort == "update") out += Src("area") { p ->
            if (kw.isNotEmpty()) AreaKomikSite.listTyped(kw, p, "") else AreaKomikSite.listTyped(null, p, type)
        }
        return out
    }

    /** Satu halaman gabungan. only = kunci satu sumber ("" = semua sumber yang menyala di Pengaturan). */
    suspend fun page(type: String, sort: String, n: Int, genre: String = "", term: String = "", only: String = ""): MsListing = coroutineScope {
        val ss = sources(type, sort, genre, term, only)
        if (ss.isEmpty()) {
            val why = if (only.isEmpty() && SOURCES.none { S.on("src_${it.first}") }) "Semua sumber dimatikan (lihat Atur)." else "Sumber ini tidak mendukung filter tersebut."
            throw IOException(why)
        }
        val rs = ss.map { s ->
            async {
                try { Result.success(s.load(n)) }
                catch (e: java.util.concurrent.CancellationException) { throw e }
                catch (e: Exception) { Result.failure<MsListing>(e) }
            }
        }.awaitAll()
        if (rs.all { it.isFailure }) throw IOException(ss.zip(rs).joinToString(" | ") { (s, r) -> s.key + ": " + (r.exceptionOrNull()?.message ?: "gagal").take(90) })
        val lists = rs.map { it.getOrNull()?.items.orEmpty() }
        val out = ArrayList<Manga>()
        for (i in 0 until (lists.maxOfOrNull { it.size } ?: 0)) lists.forEach { l -> l.getOrNull(i)?.let { out.add(it) } }
        MsListing(out.distinctBy { it.id }, rs.any { it.getOrNull()?.hasNext == true })
    }
}
