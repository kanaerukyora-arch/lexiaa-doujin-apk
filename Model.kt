package id.doujinku

data class Manga(
    val id: String,
    val title: String,
    val cover: String?,
    val desc: String = "",
    val tags: List<String> = emptyList(),
    val status: String = "",
    val origLang: String = "ja",
    val sourceId: String = "doujin"
)

data class MChapter(
    val id: String,
    val num: String?,
    val vol: String?,
    val title: String,
    val lang: String,
    val group: String,
    val pages: Int,
    val publishAt: String,
    val mangaId: String = ""
) {
    val label: String get() = if (num != null) "Chapter $num" else "Oneshot"
}
