package com.ins.inslolo

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ArrayAdapter
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {

    private val client = MeloloClient()
    private lateinit var queryBox: EditText
    private lateinit var status: TextView
    private lateinit var resultsList: ListView
    private var results = ArrayList<SearchItem>()

    data class SearchItem(val name: String, val id: String) {
        override fun toString(): String = name
    }

    data class Episode(val index: String, val vid: String) {
        override fun toString(): String = "Ep.$index  (vid=$vid)"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(Color.WHITE)
        }
        val title = TextView(this).apply {
            text = "INSLOLO"
            textSize = 20f
            setTextColor(Color.rgb(0, 0, 0))
            setPadding(0, 0, 0, 12)
        }
        val searchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        queryBox = EditText(this).apply {
            hint = "Cari drama..."
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btn = Button(this).apply { text = "Cari" }
        searchRow.addView(queryBox)
        searchRow.addView(btn)
        status = TextView(this).apply {
            text = "Ketik judul lalu tekan Cari. Ketuk hasil untuk lihat episode."
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, 12, 0, 12)
        }
        resultsList = ListView(this)

        root.addView(title)
        root.addView(searchRow)
        root.addView(status)
        root.addView(resultsList)
        setContentView(root)

        btn.setOnClickListener { doSearch(queryBox.text.toString().trim()) }
        resultsList.setOnItemClickListener { _, _, pos, _ ->
            if (pos < results.size) showEpisodes(results[pos])
        }
    }

    private fun doSearch(q: String) {
        if (q.isEmpty()) return
        status.text = "Mencari \"$q\"..."
        Thread {
            try {
                val r = client.get("search", mapOf("query" to q, "offset" to "0", "limit" to "30"))
                val j = JSONObject(r.text())
                val list = ArrayList<SearchItem>()
                walkBooks(j.optJSONObject("data"), list)
                runOnUiThread {
                    results = list
                    status.text = "${list.size} hasil untuk \"$q\""
                    resultsList.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, list)
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error: ${e.message}" }
            }
        }.start()
    }

    private fun showEpisodes(item: SearchItem) {
        status.text = "Ambil episode \"${item.name}\"..."
        Thread {
            try {
                val r = client.post("video", emptyMap(), client.videoDetailBody(item.id))
                val j = JSONObject(r.text())
                val eps = ArrayList<Episode>()
                walkEps(j.optJSONObject("data"), eps)
                eps.sortBy { it.index.toIntOrNull() ?: 0 }
                runOnUiThread {
                    status.text = "${item.name} — ${eps.size} episode"
                    if (eps.isEmpty()) {
                        AlertDialog.Builder(this)
                            .setTitle(item.name)
                            .setMessage("Gak ada data episode (code=${j.optInt("code")}).")
                            .setPositiveButton("Tutup", null)
                            .show()
                    } else {
                        AlertDialog.Builder(this)
                            .setTitle("${item.name} (${eps.size} ep)")
                            .setItems(eps.map { it.toString() }.toTypedArray(), null)
                            .setPositiveButton("Tutup", null)
                            .show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error: ${e.message}" }
            }
        }.start()
    }

    private fun walkBooks(n: Any?, out: ArrayList<SearchItem>) {
        when (n) {
            is JSONArray -> for (i in 0 until n.length()) walkBooks(n.opt(i), out)
            is JSONObject -> {
                val name = n.optString("book_name")
                val id = n.optString("book_id")
                if (name.isNotEmpty() && id.isNotEmpty()) out.add(SearchItem(name, id))
                val keys = n.keys()
                while (keys.hasNext()) walkBooks(n.opt(keys.next()), out)
            }
        }
    }

    private fun walkEps(n: Any?, out: ArrayList<Episode>) {
        when (n) {
            is JSONArray -> for (i in 0 until n.length()) walkEps(n.opt(i), out)
            is JSONObject -> {
                val vid = n.optString("vid")
                val idx = n.optString("vid_index")
                if (vid.isNotEmpty() && idx.isNotEmpty()) out.add(Episode(idx, vid))
                val keys = n.keys()
                while (keys.hasNext()) walkEps(n.opt(keys.next()), out)
            }
        }
    }
}
