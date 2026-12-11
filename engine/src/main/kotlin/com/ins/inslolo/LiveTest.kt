package com.ins.inslolo

import org.json.JSONArray
import org.json.JSONObject

fun main() {
    val c = MeloloClient()

    // 1) search
    val sr = c.get("search", mapOf("query" to "love", "offset" to "0", "limit" to "5"))
    println("SEARCH status=${sr.status}")
    val sj = JSONObject(sr.text())
    println("SEARCH code=${sj.optInt("code")}")
    val rows = ArrayList<Pair<String, String>>()
    walkBooks(sj.optJSONObject("data"), rows)
    println("SEARCH book rows: ${rows.size}")
    if (rows.isNotEmpty()) println("  first: ${rows[0].first} id=${rows[0].second}")

    // 2) video_detail (episode list) with own signer (no oracle)
    if (rows.isNotEmpty()) {
        val seriesId = rows[0].second
        val body = """{"biz_param":{"detail_page_version":0,"disable_digg_stat":false,"page_count":300,"disable_video_relate_book":false,"from_video_id":"","need_all_video_definition":false,"need_mp4_align":false,"source":4,"use_os_player":false,"use_server_dns":false,"video_id_type":1},"series_id":"$seriesId"}"""
        val vr = c.post("video", emptyMap(), body)
        println("VIDEO_DETAIL status=${vr.status}")
        val vj = JSONObject(vr.text())
        println("VIDEO_DETAIL code=${vj.optInt("code")} msg=${vj.optString("message")}")
        val eps = ArrayList<Pair<String, String>>()
        walkEps(vj.optJSONObject("data"), eps)
        println("VIDEO_DETAIL episodes: ${eps.size}")
        if (eps.isNotEmpty()) println("  Ep1: ${eps[0].first} vid=${eps[0].second}")
    }
}

private fun walkBooks(n: Any?, out: ArrayList<Pair<String, String>>) {
    when (n) {
        is JSONArray -> for (i in 0 until n.length()) walkBooks(n.opt(i), out)
        is JSONObject -> {
            val name = n.optString("book_name")
            val id = n.optString("book_id")
            if (name.isNotEmpty() && id.isNotEmpty()) out.add(Pair(name, id))
            val keys = n.keys()
            while (keys.hasNext()) walkBooks(n.opt(keys.next()), out)
        }
    }
}

private fun walkEps(n: Any?, out: ArrayList<Pair<String, String>>) {
    when (n) {
        is JSONArray -> for (i in 0 until n.length()) walkEps(n.opt(i), out)
        is JSONObject -> {
            val vid = n.optString("vid")
            val idx = n.optString("vid_index")
            if (vid.isNotEmpty() && idx.isNotEmpty()) out.add(Pair(idx, vid))
            val keys = n.keys()
            while (keys.hasNext()) walkEps(n.opt(keys.next()), out)
        }
    }
}
