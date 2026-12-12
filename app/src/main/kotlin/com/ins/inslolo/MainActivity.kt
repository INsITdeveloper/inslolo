package com.ins.inslolo

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val client = MeloloClient()
    private lateinit var status: TextView
    private lateinit var content: LinearLayout
    private lateinit var grid: GridView
    private lateinit var list: ListView
    private lateinit var queryBox: EditText
    private lateinit var tabBeranda: TextView
    private lateinit var tabKategori: TextView
    private lateinit var tabFavorit: TextView
    private lateinit var tabCari: TextView

    data class Book(val id: String, val name: String, val author: String, val abs: String, val thumbUrl: String, val bookType: String)
    data class Chapter(val itemId: String, val paid: Boolean)
    data class Category(val id: String, val name: String, val key: String)

    private var books = ArrayList<Book>()
    private var categories = ArrayList<Category>()
    private var favs = ArrayList<Book>()
    private var mode = "beranda"

    private val coverCache = ConcurrentHashMap<String, Bitmap>()
    private val executor = Executors.newFixedThreadPool(4)
    private val loading = Collections.synchronizedSet(mutableSetOf<String>())

    private val ACCENT = Color.rgb(255, 82, 82)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        favs = loadFavs()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(0xF5, 0xF5, 0xF5))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ACCENT)
            setPadding(20, 18, 20, 12)
        }
        header.addView(TextView(this).apply {
            text = "INSLOLO"; textSize = 24f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
        })
        header.addView(TextView(this).apply {
            text = "Drama & Novel — Tanpa Login"; textSize = 12f; setTextColor(Color.rgb(0xFF, 0xE0, 0xE0))
        })
        root.addView(header)

        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(10, 8, 10, 4); setBackgroundColor(Color.WHITE)
        }
        queryBox = EditText(this).apply {
            hint = "Cari judul drama/novel..."; textSize = 15f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnCari = Button(this).apply {
            text = "Cari"; setTextColor(Color.WHITE); setBackgroundColor(ACCENT)
        }
        searchRow.addView(queryBox)
        searchRow.addView(btnCari)
        root.addView(searchRow)

        tabRow(root)

        status = TextView(this).apply {
            text = "Memuat..."; textSize = 13f; setTextColor(Color.DKGRAY); setPadding(16, 8, 16, 8)
        }
        root.addView(status)

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        grid = GridView(this).apply {
            numColumns = 3
            verticalSpacing = dp(8)
            horizontalSpacing = dp(8)
            setPadding(dp(8), dp(4), dp(8), dp(8))
            clipToPadding = false
        }
        list = ListView(this).apply {
            dividerHeight = 1
            divider = ColorDrawable(Color.rgb(0xE5, 0xE5, 0xE5))
        }
        setContentView(root)

        btnCari.setOnClickListener { doSearch(queryBox.text.toString().trim()) }
        tabBeranda.setOnClickListener { setMode("beranda") }
        tabKategori.setOnClickListener { setMode("kategori") }
        tabFavorit.setOnClickListener { setMode("favorit") }
        tabCari.setOnClickListener { setMode("cari") }
        grid.setOnItemClickListener { _, _, pos, _ -> if (pos < books.size) showBookDetail(books[pos]) }
        list.setOnItemClickListener { _, _, pos, _ ->
            if (mode == "kategori" && pos < categories.size) doSearch(categories[pos].name)
        }
        setMode("beranda")
    }

    private fun tabRow(root: LinearLayout) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Color.WHITE); setPadding(4, 4, 4, 8)
        }
        tabBeranda = makeTab(row, "Beranda")
        tabKategori = makeTab(row, "Kategori")
        tabFavorit = makeTab(row, "Favorit")
        tabCari = makeTab(row, "Pencarian")
        root.addView(row)
    }

    private fun makeTab(row: LinearLayout, label: String): TextView {
        return TextView(this).apply {
            text = label; textSize = 13f; gravity = Gravity.CENTER; setPadding(0, 10, 0, 10)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }.also { row.addView(it) }
    }

    private fun setMode(m: String) {
        mode = m
        val tabs = listOf(tabBeranda to "beranda", tabKategori to "kategori", tabFavorit to "favorit", tabCari to "cari")
        for ((v, key) in tabs) {
            if (key == m) { v.setTextColor(ACCENT); v.typeface = Typeface.DEFAULT_BOLD }
            else { v.setTextColor(Color.GRAY); v.typeface = Typeface.DEFAULT }
        }
        when (m) {
            "beranda" -> doHome()
            "kategori" -> doCategory()
            "favorit" -> showFavorites()
            else -> {
                books.clear(); categories.clear()
                status.text = "Ketik judul lalu tekan Cari."
                showGrid()
            }
        }
    }

    private fun showGrid() {
        content.removeAllViews()
        content.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        grid.adapter = GridBookAdapter(books)
    }

    private fun showList() {
        content.removeAllViews()
        content.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        list.adapter = CategoryAdapter(categories)
    }

    private fun doHome() {
        status.text = "Memuat beranda..."
        Thread {
            try {
                val r = client.get("tab", mapOf("count" to "20"))
                val j = JSONObject(r.text())
                val bs = ArrayList<Book>()
                walkBooks(j.optJSONObject("data"), bs)
                val cats = ArrayList<Category>()
                walkCategories(j.optJSONObject("data"), cats)
                runOnUiThread {
                    if (bs.isNotEmpty()) {
                        books = bs
                        status.text = "Beranda — ${bs.size} judul"
                        showGrid()
                    } else if (cats.isNotEmpty()) {
                        categories = cats
                        status.text = "Beranda — ${cats.size} kategori"
                        showList()
                    } else {
                        status.text = "Beranda kosong (code=${j.optInt("code")})"
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error: ${e.message}" }
            }
        }.start()
    }

    private fun doCategory() {
        status.text = "Memuat kategori..."
        Thread {
            try {
                val r = client.get("category", emptyMap())
                val j = JSONObject(r.text())
                val cats = ArrayList<Category>()
                walkCategories(j.optJSONObject("data"), cats)
                runOnUiThread {
                    categories = cats
                    status.text = "Kategori — ${cats.size}"
                    showList()
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error: ${e.message}" }
            }
        }.start()
    }

    private fun showFavorites() {
        books = ArrayList(favs)
        status.text = if (favs.isEmpty()) "Belum ada favorit. Buka detail buku lalu tekan ☆."
        else "Favorit — ${favs.size} judul (tersimpan lokal)"
        showGrid()
    }

    private fun doSearch(q: String) {
        if (q.isEmpty()) return
        mode = "cari"
        status.text = "Mencari \"$q\"..."
        Thread {
            try {
                val r = client.get("search", mapOf("query" to q, "offset" to "0", "limit" to "30"))
                val j = JSONObject(r.text())
                val bs = ArrayList<Book>()
                walkBooks(j.optJSONObject("data"), bs)
                runOnUiThread {
                    books = bs
                    status.text = "${bs.size} hasil untuk \"$q\""
                    showGrid()
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error: ${e.message}" }
            }
        }.start()
    }

    private fun showBookDetail(book: Book) {
        status.text = "Ambil detail \"${book.name}\"..."
        Thread {
            try {
                val r = client.get("directory", mapOf("book_id" to book.id))
                val j = JSONObject(r.text())
                val data = j.optJSONObject("data") ?: JSONObject()
                val info = data.optJSONObject("book_info") ?: JSONObject()
                val title = info.optString("book_name", book.name)
                val author = info.optString("author", book.author)
                val abs = info.optString("abstract", book.abs)
                val chapters = ArrayList<Chapter>()
                walkChapters(data, chapters)
                runOnUiThread { showBookDialog(title, author, abs, chapters, book) }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error: ${e.message}" }
            }
        }.start()
    }

    private fun showBookDialog(title: String, author: String, abs: String, chapters: ArrayList<Chapter>, book: Book) {
        val msg = StringBuilder()
        if (author.isNotEmpty()) msg.append("Penulis: $author\n")
        if (chapters.isNotEmpty()) msg.append("Total bab: ${chapters.size}\n")
        if (abs.isNotEmpty()) msg.append("\n").append(if (abs.length > 300) abs.take(300) + "..." else abs)
        if (msg.isEmpty()) msg.append("(gak ada detail)")
        val isFav = favs.any { it.id == book.id }
        val d = AlertDialog.Builder(this).setTitle(title).setMessage(msg.toString())
        if (chapters.isNotEmpty()) d.setNegativeButton("Daftar Bab (${chapters.size})") { _, _ -> showChapterList(title, chapters) }
        d.setNeutralButton(if (isFav) "★ Hapus Favorit" else "☆ Tambah Favorit") { _, _ -> toggleFav(book) }
        d.setPositiveButton("Tutup", null)
        d.show()
    }

    private fun toggleFav(book: Book) {
        val i = favs.indexOfFirst { it.id == book.id }
        if (i >= 0) favs.removeAt(i) else favs.add(book)
        saveFavs()
        status.text = if (i >= 0) "\"${book.name}\" dihapus dari favorit" else "\"${book.name}\" ditambah ke favorit"
    }

    private fun loadFavs(): ArrayList<Book> {
        val sp = getSharedPreferences("inslolo", Context.MODE_PRIVATE)
        val s = sp.getString("favs", "[]") ?: "[]"
        val out = ArrayList<Book>()
        try {
            val arr = JSONArray(s)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(Book(o.optString("id"), o.optString("name"), o.optString("author"), "", o.optString("thumb"), ""))
            }
        } catch (_: Exception) {}
        return out
    }

    private fun saveFavs() {
        val arr = JSONArray()
        for (b in favs) arr.put(JSONObject().put("id", b.id).put("name", b.name).put("author", b.author).put("thumb", b.thumbUrl))
        getSharedPreferences("inslolo", Context.MODE_PRIVATE).edit().putString("favs", arr.toString()).apply()
    }

    private fun showChapterList(title: String, chapters: ArrayList<Chapter>) {
        val items = ArrayList<String>()
        for ((i, c) in chapters.take(500).withIndex()) items.add("Bab ${i + 1}  ${if (c.paid) "[berbayar]" else "[gratis]"}")
        AlertDialog.Builder(this)
            .setTitle("$title — ${chapters.size} bab")
            .setItems(items.toTypedArray()) { _, _ ->
                AlertDialog.Builder(this).setMessage("Isi bab butuh login/DRM server — gak bisa dibuka tanpa auth resmi.")
                    .setPositiveButton("OK", null).show()
            }
            .setPositiveButton("Tutup", null).show()
    }

    private fun showEpisodes(book: Book) {
        status.text = "Ambil episode \"${book.name}\"..."
        Thread {
            try {
                val r = client.post("video", emptyMap(), client.videoDetailBody(book.id))
                val j = JSONObject(r.text())
                val eps = ArrayList<Pair<String, String>>()
                walkEps(j.optJSONObject("data"), eps)
                eps.sortBy { it.first.toIntOrNull() ?: 0 }
                runOnUiThread {
                    if (eps.isEmpty()) {
                        status.text = "${book.name}: gak ada episode (code=${j.optInt("code")})"
                        AlertDialog.Builder(this).setTitle(book.name)
                            .setMessage("Ini bukan drama, atau gak ada data episode (code=${j.optInt("code")}).")
                            .setPositiveButton("Tutup", null).show()
                    } else {
                        status.text = "${book.name} — ${eps.size} episode"
                        val items = eps.map { "Ep.${it.first}" }.toTypedArray()
                        AlertDialog.Builder(this).setTitle("${book.name} (${eps.size} ep)")
                            .setItems(items) { _, _ ->
                                AlertDialog.Builder(this).setMessage("URL video butuh sign metasec/DRM (video_model 300001) — belum bisa di-stream tanpa oracle native.")
                                    .setPositiveButton("OK", null).show()
                            }
                            .setPositiveButton("Tutup", null).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error: ${e.message}" }
            }
        }.start()
    }

    private fun walkBooks(n: Any?, out: ArrayList<Book>) {
        when (n) {
            is JSONArray -> for (i in 0 until n.length()) walkBooks(n.opt(i), out)
            is JSONObject -> {
                val name = n.optString("book_name"); val id = n.optString("book_id")
                if (name.isNotEmpty() && id.isNotEmpty()) {
                    out.add(Book(id, name, n.optString("author"), n.optString("abstract"), n.optString("thumb_url"), n.optString("book_type")))
                }
                val keys = n.keys(); while (keys.hasNext()) walkBooks(n.opt(keys.next()), out)
            }
        }
    }

    private fun walkCategories(n: Any?, out: ArrayList<Category>) {
        when (n) {
            is JSONArray -> for (i in 0 until n.length()) walkCategories(n.opt(i), out)
            is JSONObject -> {
                val name = n.optString("name"); val id = n.optString("id")
                if (name.isNotEmpty() && id.isNotEmpty()) out.add(Category(id, name, n.optString("starling_key")))
                val keys = n.keys(); while (keys.hasNext()) walkCategories(n.opt(keys.next()), out)
            }
        }
    }

    private fun walkChapters(n: Any?, out: ArrayList<Chapter>) {
        when (n) {
            is JSONArray -> for (i in 0 until n.length()) walkChapters(n.opt(i), out)
            is JSONObject -> {
                val iid = n.optString("item_id")
                if (iid.isNotEmpty() && n.has("is_paid")) out.add(Chapter(iid, n.optBoolean("is_paid", false)))
                val keys = n.keys(); while (keys.hasNext()) walkChapters(n.opt(keys.next()), out)
            }
        }
    }

    private fun walkEps(n: Any?, out: ArrayList<Pair<String, String>>) {
        when (n) {
            is JSONArray -> for (i in 0 until n.length()) walkEps(n.opt(i), out)
            is JSONObject -> {
                val vid = n.optString("vid"); val idx = n.optString("vid_index")
                if (vid.isNotEmpty() && idx.isNotEmpty()) out.add(idx to vid)
                val keys = n.keys(); while (keys.hasNext()) walkEps(n.opt(keys.next()), out)
            }
        }
    }

    private fun loadCover(img: ImageView, url: String) {
        img.setImageDrawable(ColorDrawable(Color.rgb(0xE2, 0xE2, 0xE2)))
        if (url.isEmpty()) return
        coverCache[url]?.let { img.setImageBitmap(it); return }
        img.tag = url
        if (!loading.add(url)) return
        executor.execute {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000; conn.readTimeout = 8000
                conn.setRequestProperty("User-Agent", client.userAgent)
                val bmp = BitmapFactory.decodeStream(conn.inputStream)
                conn.disconnect()
                if (bmp != null) coverCache[url] = bmp
                runOnUiThread { if (img.tag == url) img.setImageBitmap(bmp) }
            } catch (_: Exception) {
                runOnUiThread { if (img.tag == url) img.setImageDrawable(ColorDrawable(Color.rgb(0xE2, 0xE2, 0xE2))) }
            } finally { loading.remove(url) }
        }
    }

    inner class GridBookAdapter(private val list: List<Book>) : BaseAdapter() {
        override fun getCount() = list.size
        override fun getItem(p: Int) = list[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, cv: View?, parent: ViewGroup): View {
            val col: LinearLayout
            if (cv is LinearLayout) col = cv else {
                col = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(4), dp(6), dp(4), dp(6))
                }
                val img = ImageView(this@MainActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150))
                    scaleType = ImageView.ScaleType.CENTER_CROP
                }
                val name = TextView(this@MainActivity).apply {
                    textSize = 12f; setTextColor(Color.BLACK); maxLines = 2; gravity = Gravity.CENTER
                    setPadding(0, dp(6), 0, 0)
                }
                col.addView(img); col.addView(name)
                col.tag = GridHolder(img, name)
            }
            val h = col.tag as GridHolder
            val b = list[p]
            h.name.text = b.name
            loadCover(h.img, b.thumbUrl)
            return col
        }
    }

    data class GridHolder(val img: ImageView, val name: TextView)

    inner class CategoryAdapter(private val list: List<Category>) : BaseAdapter() {
        override fun getCount() = list.size
        override fun getItem(p: Int) = list[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, cv: View?, parent: ViewGroup): View {
            val tv: TextView
            if (cv is TextView) tv = cv else {
                tv = TextView(this@MainActivity).apply {
                    textSize = 15f; setPadding(16, 18, 16, 18); setTextColor(Color.BLACK); setBackgroundColor(Color.WHITE)
                }
            }
            val c = list[p]
            tv.text = if (c.key.isNotEmpty() && c.key != c.name) "${c.name}  (${c.key})" else c.name
            return tv
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
