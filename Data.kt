package id.doujinku

import org.json.JSONArray
import org.json.JSONObject

/** Satu judul bacaan dari salah satu sumber. id = id Doujin (mis. "dj:dg~slug"). */
class Title(val id: String, val name: String, val cover: String?, val syn: String = "", val genres: List<String> = emptyList(), val status: String = "", val rate: Double? = null) {
    val src: String = Doujin.srcLabel(id)
    val h: Int = ((id.hashCode().toLong() and 0x7fffffffL) % 360L).toInt()
    val slot: Int = ((id.hashCode().toLong() and 0x7fffffffL) % 6L).toInt()
    fun manga() = Manga(id = id, title = name, cover = cover, desc = syn, tags = genres, status = status)
}

fun Manga.toTitle() = Title(id, title, cover, desc, tags, status, Doujin.rating(this))

fun saveTitles(key: String, l: List<Title>) = S.edit {
    putString(key, JSONArray().apply { l.forEach { put(JSONObject().put("i", it.id).put("n", it.name).put("c", it.cover ?: "")) } }.toString())
}

fun loadTitles(key: String): List<Title> = runCatching {
    val a = JSONArray(S.str(key, "[]"))
    (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { o -> Title(o.optString("i"), o.optString("n"), o.optString("c").ifBlank { null }) } }
}.getOrDefault(emptyList())

val ICON = mapOf(
"home" to "M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z",
"search" to "M11 19a8 8 0 1 1 0-16 8 8 0 0 1 0 16zM21 21l-4.3-4.3",
"mark" to "M6 3h12a1 1 0 0 1 1 1v17l-7-4-7 4V4a1 1 0 0 1 1-1z",
"user" to "M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4 21a8 8 0 0 1 16 0",
"set" to "M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M16 4v4M10 10v4M18 16v4",
"back" to "M15 5l-7 7 7 7",
"next" to "M9 5l7 7-7 7",
"star" to "M12 3l2.7 5.6 6.1.8-4.5 4.3 1.1 6.1L12 16.9 6.6 19.8l1.1-6.1L3.2 9.4l6.1-.8z",
"eye" to "M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12zM12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z",
"sun" to "M12 17a5 5 0 1 0 0-10 5 5 0 0 0 0 10zM12 1v2M12 21v2M4.2 4.2l1.4 1.4M18.4 18.4l1.4 1.4M1 12h2M21 12h2M4.2 19.8l1.4-1.4M18.4 5.6l1.4-1.4",
"moon" to "M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z",
"up" to "M12 19V5M5 12l7-7 7 7",
"play" to "M7 4l13 8-13 8z",
"clock" to "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 7v5l3 2",
"list" to "M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01",
"info" to "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 11v6M12 7.5h.01",
"bell" to "M6 16v-5a6 6 0 1 1 12 0v5l2 2H4zM10 21h4",
"cloud" to "M7 18a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 10.5a3.75 3.75 0 0 1 0 7.5M12 12v7M9 16l3 3 3-3",
"ig" to "M7 3h10a4 4 0 0 1 4 4v10a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4V7a4 4 0 0 1 4-4zM12 16a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM17.5 6.5h.01",
"tt" to "M14 3v11.5a3.5 3.5 0 1 1-3.5-3.5M14 3c.3 2.7 2.2 4.6 5 5"
)
