package id.doujinku

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/**
 * Akun Lexiaa di Doujinku: login Google ke project Firebase yang SAMA dengan Lexiaa Music,
 * lalu baca/tulis users/{uid}/data/manga_lib, manga_hist, manga_read, manga_prog.
 * Dokumen itu juga berisi manga biasa dari Lexiaa, jadi yang disentuh cuma entri doujin ("dj:").
 *
 * Tiap aksi di HP dicatat sebagai antrean. Saat sinkron: ambil data akun, terapkan antrean,
 * kirim balik, lalu data doujin di HP disamakan dengan akun. Offline = antrean disimpan dulu.
 */
object Sync {
    // dari google-services.json Lexiaa (project lexiaa-music)
    private const val PROJECT = "lexiaa-music"
    private const val API_KEY = "AIzaSyDws0IhSkWqIpS0n1AgVnyLW5v8OfqUBFw"
    private const val WEB_CLIENT_ID = "638873565238-76mr7sfphhogrq7f5cvoki5nab509cea.apps.googleusercontent.com"
    private const val PART = 250_000
    private const val PRE = "dj:"
    private val DOCS = listOf("manga_lib", "manga_hist", "manga_read", "manga_prog")

    private lateinit var app: Context
    private lateinit var acc: SharedPreferences // login + antrean, terpisah dari data bacaan
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lock = Mutex()
    private val http = OkHttpClient()
    private val json = "application/json; charset=utf-8".toMediaType()
    private var pending: Job? = null

    var uid by mutableStateOf<String?>(null); private set
    var name by mutableStateOf(""); private set
    var email by mutableStateOf(""); private set
    var photo by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var status by mutableStateOf(""); private set
    /** Naik tiap data di HP diganti oleh sinkron, supaya layar memuat ulang */
    var rev by mutableIntStateOf(0); private set

    fun init(c: Context) {
        app = c.applicationContext
        acc = app.getSharedPreferences("dk_akun", Context.MODE_PRIVATE)
        readUser()
    }

    private fun readUser() {
        uid = acc.getString("uid", null)
        name = acc.getString("name", "")!!
        email = acc.getString("email", "")!!
        photo = acc.getString("photo", "")!!
    }

    // ------------------------------------------------------------------ masuk / keluar

    fun signIn(activity: Activity) {
        if (busy) return
        busy = true; status = ""
        scope.launch {
            try {
                val opt = GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID).build()
                val cred = CredentialManager.create(activity)
                    .getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(opt).build()).credential
                if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) throw IOException("bukan akun Google")
                val google = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val r = withContext(Dispatchers.IO) {
                    val body = JSONObject().put("postBody", "id_token=" + URLEncoder.encode(google, "UTF-8") + "&providerId=google.com")
                        .put("requestUri", "http://localhost").put("returnSecureToken", true)
                    call(Request.Builder().url("https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=$API_KEY")
                        .post(body.toString().toRequestBody(json)))!!
                }
                acc.edit().putString("uid", r.getString("localId")).putString("name", r.optString("displayName"))
                    .putString("email", r.optString("email")).putString("photo", r.optString("photoUrl"))
                    .putString("token", r.getString("idToken")).putString("refresh", r.getString("refreshToken"))
                    .putLong("exp", System.currentTimeMillis() + r.optString("expiresIn", "3600").toLong() * 1000)
                    .putString("ops", "[]").commit()
                queueLocal() // data yang sudah ada di HP ikut digabung ke akun
                readUser()
                busy = false
                syncNow()
            } catch (e: GetCredentialCancellationException) {
                status = ""
            } catch (e: Exception) {
                status = "Login gagal: " + (e.message ?: e.javaClass.simpleName).take(200)
            } finally {
                busy = false
            }
        }
    }

    /** Keluar: kirim antrean dulu, lalu data akun dihapus dari HP. Data di akun tetap aman. */
    fun signOut(force: Boolean, done: (Boolean) -> Unit) {
        scope.launch {
            val sent = syncOnce()
            if (!sent && !force) { done(false); return@launch }
            lock.withLock {
                acc.edit().clear().commit()
                S.edit {
                    remove("marks2"); remove("hist2"); remove("read"); remove("readc"); remove("titles")
                    remove("name"); remove("bio"); remove("photo"); remove("hue"); remove("profAt")
                    S.keys().filter { it.startsWith("last") }.forEach { remove(it) }
                }
                readUser(); status = ""; rev++
            }
            runCatching { CredentialManager.create(app).clearCredentialState(ClearCredentialStateRequest()) }
            done(true)
        }
    }

    /** Dipakai "Atur ulang semuanya": lepas akun tanpa menyentuh data di akun */
    fun forget() {
        pending?.cancel()
        acc.edit().clear().apply()
        readUser(); status = ""
    }

    // ------------------------------------------------------------------ antrean aksi

    private fun ops(): JSONArray = JSONArray(acc.getString("ops", "[]"))

    private fun add(o: JSONObject) {
        if (uid == null) return
        acc.edit().putString("ops", ops().put(o).toString()).apply()
        pending?.cancel()
        pending = scope.launch { delay(3000); syncNow() }
    }

    private fun entry(t: Title) = JSONObject().put("id", t.id).put("t", t.name).put("c", t.cover ?: "").put("d", t.syn.take(600))
        .put("a", "").put("g", JSONArray(t.genres.take(8))).put("s", t.status).put("y", 0).put("o", "ja").put("src", "doujin").put("al", JSONArray())

    fun save(t: Title, on: Boolean) = add(JSONObject().put("k", if (on) "save" else "unsave").put("e", entry(t)))

    fun opened(t: Title, ch: MChapter) = add(JSONObject().put("k", "open").put("e", entry(t))
        .put("c", ch.id).put("l", ch.label).put("at", System.currentTimeMillis()))

    fun clearHistory() = add(JSONObject().put("k", "clear"))

    /** Login pertama: semua data lokal dimasukkan ke antrean sebagai "tambahkan kalau belum ada" */
    private fun queueLocal() {
        val q = JSONArray()
        loadTitles("marks2").forEach { q.put(JSONObject().put("k", "save").put("e", entry(it))) }
        val hist = loadTitles("hist2")
        hist.forEach { t ->
            q.put(JSONObject().put("k", "old").put("e", entry(t)).put("c", S.str("last${t.id}", "")))
        }
        S.read().forEach { q.put(JSONObject().put("k", "read").put("c", it.substringAfter('|'))) }
        acc.edit().putString("ops", q.toString()).commit()
    }

    // ------------------------------------------------------------------ sinkron

    fun syncNow() { if (uid != null) scope.launch { syncOnce() } }

    /** true = antrean terkirim dan data HP sudah sama dengan akun */
    private suspend fun syncOnce(): Boolean = lock.withLock {
        val u = uid ?: return@withLock true
        busy = true; status = "Menyinkronkan…"
        try {
            val queued = ops()
            val data = withContext(Dispatchers.IO) {
                val d = Data(DOCS.associateWith { fetch(u, it) })
                for (i in 0 until queued.length()) d.apply(queued.getJSONObject(i))
                d.changed.forEach { put(u, it, d.text(it)) }
                d
            }
            if (uid != u) return@withLock false // keburu keluar / atur ulang
            syncProfile(u)
            // aksi yang masuk selagi mengirim tetap di antrean, dan tetap terlihat di layar
            val now = ops()
            val rest = JSONArray()
            for (i in queued.length() until now.length()) { rest.put(now.get(i)); data.apply(now.getJSONObject(i)) }
            acc.edit().putString("ops", rest.toString()).apply()
            data.toPhone()
            rev++
            status = "Data tersinkron"
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = "Gagal sinkron: " + (e.message ?: "cek internet").take(160)
            false
        } finally {
            busy = false
        }
    }

    /** Nama, bio, warna, dan foto profil: dokumen sendiri (dk_profile), yang paling baru menang */
    private suspend fun syncProfile(u: String) {
        val cloud = withContext(Dispatchers.IO) { fetch(u, "dk_profile") }.let { if (it.isEmpty()) null else JSONObject(it) }
        var at = S.long("profAt")
        if (cloud != null && cloud.optLong("at") > at) {
            S.edit {
                putString("name", cloud.optString("name")); putString("bio", cloud.optString("bio"))
                putString("photo", cloud.optString("photo")); putInt("hue", cloud.optInt("hue", 12))
                putLong("profAt", cloud.optLong("at"))
            }
            return
        }
        // profil yang dibuat sebelum ada fitur ini ikut dikirim sekali
        if (at == 0L && cloud == null && (S.str("name", "") + S.str("bio", "")).isNotEmpty()) {
            at = System.currentTimeMillis(); S.edit { putLong("profAt", at) }
        }
        if (at == 0L || at == cloud?.optLong("at")) return
        val o = JSONObject().put("name", S.str("name", "")).put("bio", S.str("bio", "")).put("photo", S.str("photo", ""))
            .put("hue", S.num("hue", 12)).put("at", at)
        withContext(Dispatchers.IO) { put(u, "dk_profile", o.toString()) }
    }

    /** Isi empat dokumen manga di akun */
    private class Data(src: Map<String, String>) {
        var lib = list(src["manga_lib"])
        var hist = list(src["manga_hist"])
        val read = LinkedHashSet<String>().apply { JSONArray(src["manga_read"]?.ifEmpty { null } ?: "[]").let { a -> for (i in 0 until a.length()) add(a.getString(i)) } }
        val prog = JSONObject(src["manga_prog"]?.ifEmpty { null } ?: "{}")
        val changed = LinkedHashSet<String>()

        private fun list(s: String?): MutableList<JSONObject> {
            val a = JSONArray(s?.ifEmpty { null } ?: "[]")
            return MutableList(a.length()) { a.getJSONObject(it) }
        }

        fun apply(o: JSONObject) {
            val e = o.optJSONObject("e")
            val id = e?.optString("id").orEmpty()
            val cid = o.optString("c")
            when (o.getString("k")) {
                "save" -> if (lib.none { it.optString("id") == id }) { lib.add(0, e!!); changed += "manga_lib" }
                "unsave" -> if (lib.removeAll { it.optString("id") == id }) changed += "manga_lib"
                "open" -> {
                    // entri lama dari Lexiaa lebih lengkap: dipindah ke atas, bukan ditimpa
                    val old = hist.firstOrNull { it.optString("id") == id }
                    if (old != null && old.optString("c").isEmpty()) old.put("c", e!!.optString("c"))
                    hist.removeAll { it.optString("id") == id }
                    hist.add(0, old ?: e!!)
                    while (hist.size > 60) hist.removeAt(hist.lastIndex)
                    val p = prog.optJSONObject(id)
                    val same = p?.optString("c") == cid
                    prog.put(id, JSONObject().put("c", cid).put("l", o.optString("l"))
                        .put("p", if (same) p!!.optInt("p") else 0).put("t", if (same) p!!.optInt("t") else 0).put("at", o.optLong("at")))
                    read.add(cid)
                    changed += listOf("manga_hist", "manga_prog", "manga_read")
                }
                "old" -> {
                    if (hist.size < 60 && hist.none { it.optString("id") == id }) { hist.add(e!!); changed += "manga_hist" }
                    if (cid.isNotEmpty() && !prog.has(id)) {
                        prog.put(id, JSONObject().put("c", cid).put("l", "").put("p", 0).put("t", 0).put("at", 0L)); changed += "manga_prog"
                    }
                }
                "read" -> if (read.add(cid)) changed += "manga_read"
                "clear" -> {
                    hist.removeAll { it.optString("id").startsWith(PRE) }
                    read.removeAll { it.startsWith(PRE) }
                    prog.keys().asSequence().filter { it.startsWith(PRE) }.toList().forEach { prog.remove(it) }
                    changed += listOf("manga_hist", "manga_prog", "manga_read")
                }
            }
        }

        fun text(doc: String): String = when (doc) {
            "manga_lib" -> JSONArray(lib).toString()
            "manga_hist" -> JSONArray(hist).toString()
            "manga_read" -> JSONArray(read.toList().takeLast(3000)).toString()
            else -> prog.toString()
        }

        /** Salin bagian doujin ke penyimpanan Doujinku */
        fun toPhone() {
            fun titles(l: List<JSONObject>) = l.filter { it.optString("id").startsWith(PRE) }
                .map { Title(it.optString("id"), it.optString("t"), it.optString("c").ifBlank { null }) }
            val chapters = read.filter { it.startsWith(PRE) }.toSet()
            saveTitles("marks2", titles(lib))
            saveTitles("hist2", titles(hist))
            S.edit {
                putStringSet("readc", chapters)
                putStringSet("read", S.read().filter { it.substringAfter('|') in chapters }.toSet())
                S.keys().filter { it.startsWith("last") }.forEach { remove(it) }
                val ids = prog.keys().asSequence().filter { it.startsWith(PRE) }.toList()
                ids.forEach { putString("last$it", prog.getJSONObject(it).optString("c")) }
                putStringSet("titles", ids.toSet())
            }
        }
    }

    // ------------------------------------------------------------------ jaringan (dipanggil di IO)

    /** null = 404 */
    private fun call(b: Request.Builder): JSONObject? = http.newCall(b.build()).execute().use { r ->
        val body = r.body?.string().orEmpty()
        if (r.code == 404) return@use null
        if (!r.isSuccessful) throw IOException("HTTP ${r.code} ${body.take(120)}")
        JSONObject(body.ifBlank { "{}" })
    }

    private fun token(): String {
        val t = acc.getString("token", null)
        if (t != null && System.currentTimeMillis() < acc.getLong("exp", 0) - 60_000) return t
        val r = call(Request.Builder().url("https://securetoken.googleapis.com/v1/token?key=$API_KEY")
            .post(FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", acc.getString("refresh", "")!!).build()))
            ?: throw IOException("sesi habis, keluar lalu masuk lagi")
        acc.edit().putString("token", r.getString("id_token")).putString("refresh", r.getString("refresh_token"))
            .putLong("exp", System.currentTimeMillis() + r.getString("expires_in").toLong() * 1000).apply()
        return r.getString("id_token")
    }

    private fun doc(u: String, n: String) = Request.Builder()
        .url("https://firestore.googleapis.com/v1/projects/$PROJECT/databases/(default)/documents/users/$u/data/$n")
        .header("Authorization", "Bearer " + token())

    // format sama dengan Account.kt di Lexiaa: v = isi, at = waktu ubah, n = jumlah pecahan ("nama~1", ...)
    private fun fetch(u: String, name: String): String {
        val f = call(doc(u, name))?.optJSONObject("fields") ?: return ""
        val at = f.optJSONObject("at")?.optString("integerValue")
        val n = f.optJSONObject("n")?.optString("integerValue")?.toIntOrNull() ?: 1
        val out = StringBuilder(f.optJSONObject("v")?.optString("stringValue").orEmpty())
        for (i in 1 until n) {
            val p = call(doc(u, "$name~$i"))?.optJSONObject("fields")
            // jangan lanjut kalau data belum lengkap, supaya punya akun tidak tertimpa
            if (p == null || p.optJSONObject("at")?.optString("integerValue") != at) throw IOException("data akun belum lengkap, coba lagi")
            out.append(p.optJSONObject("v")?.optString("stringValue").orEmpty())
        }
        return out.toString()
    }

    private fun put(u: String, name: String, v: String) {
        val parts = ArrayList<String>()
        var i = 0
        while (i < v.length) {
            var end = minOf(i + PART, v.length)
            if (end < v.length && Character.isHighSurrogate(v[end - 1])) end--
            parts.add(v.substring(i, end)); i = end
        }
        val at = System.currentTimeMillis().toString()
        for (k in parts.indices.reversed()) {
            val f = JSONObject().put("v", JSONObject().put("stringValue", parts[k])).put("at", JSONObject().put("integerValue", at))
            if (k == 0) f.put("n", JSONObject().put("integerValue", parts.size.toString()))
            call(doc(u, if (k == 0) name else "$name~$k").patch(JSONObject().put("fields", f).toString().toRequestBody(json)))
                ?: throw IOException("gagal menyimpan ke akun")
        }
    }
}
