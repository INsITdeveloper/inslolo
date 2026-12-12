package com.ins.inslolo

import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream

/**
 * Melolo API client (pure JVM, no Android deps): builds the exact signed URL + headers
 * and issues requests against api.tmtreader.com. Mirrors melolo.cjs.
 */
class MeloloClient(
    val deviceId: String = "7717224839166346805",
    val installId: String = "7717226390294267701",
    val aid: Long = 645713L,
    val appId: Long = 645713L,
    val appName: String = "Melolo",
    val channel: String = "gp",
    val appVersion: String = "5.5.7",
    val versionCode: String = "55718",
    val versionName: String = "5.5.7",
    val manifestVersionCode: String = "55718",
    val updateVersionCode: String = "55718",
    val deviceType: String = "SM-A155F",
    val deviceBrand: String = "samsung",
    val deviceModel: String = "SM-A155F",
    val osVersion: String = "12",
    val osApi: Int = 31,
    val sdkVersion: String = "v04.04.05-ov-android",
    val sdkVersionInt: Long = 134744640L,
    val cdid: String = "4153216d-0269-4cb1-ac11-195f2f1f8f02",
    val resolution: String = "720*1184",
    val dpi: String = "160",
    val apiHost: String = "api.tmtreader.com",
    val licenseId: String = "1596092600",
    val region: RegionPreset = RegionPreset.ID
) {
    data class RegionPreset(
        val region: String, val opRegion: String, val sysRegion: String,
        val language: String, val appLanguage: String, val locale: String,
        val timezoneName: String, val timezoneOffset: String
    ) {
        companion object {
            val ID = RegionPreset("ID", "ID", "US", "in", "id", "id", "Asia/Jakarta", "25200")
            val US = RegionPreset("US", "US", "US", "en", "en", "en", "GMT", "0")
        }
    }

    val userAgent: String =
        "com.worldance.drama/55119 (Linux; U; Android 12; en; $deviceModel; Build/SP1A.210812.016;tt-ok/3.12.13.21)"

    private val random = SecureRandom()

    // ---- endpoint map ---------------------------------------------------

    data class Endpoint(val path: String, val extra: List<Pair<String, String>>)

    companion object {
        val EP: Map<String, Endpoint> = mapOf(
            "search" to Endpoint("/i18n_novel/search/page/v1/", listOf(
                "query" to "", "offset" to "0", "limit" to "10",
                "search_source_id" to "clks###", "IsFetchDebug" to "false",
                "cancel_search_category_enhance" to "false",
                "client_ab_params" to "{\"remind_me\":{\"version\":1}}"
            )),
            "suggest" to Endpoint("/i18n_novel/search/suggest/v1/", listOf("keyword" to "")),
            "searchrec" to Endpoint("/i18n_novel/search/scroll_recommend/v1/", listOf("keyword" to "")),
            "video" to Endpoint("/novel/player/video_detail/v1/", listOf()),
            "multivideo" to Endpoint("/novel/player/multi_video_detail/v1/", listOf()),
            "multimodel" to Endpoint("/novel/player/multi_video_model/v1/", listOf()),
            "videomodel" to Endpoint("/novel/player/video_model/v1/", listOf()),
            "tab" to Endpoint("/i18n_novel/bookmall/tab/v1/", listOf()),
            "plan" to Endpoint("/i18n_novel/bookmall/plan/v1/", listOf()),
            "category" to Endpoint("/i18n_novel/book/category/list/v1/", listOf()),
            "history" to Endpoint("/i18n_novel/reader/history/list/v1/", listOf()),
            "vip" to Endpoint("/i18n_novel/trade/vip/product_list_v3/v1/", listOf()),
            "usertoken" to Endpoint("/i18n_novel/reader/user/token/v1/", listOf()),
            "shelf" to Endpoint("/i18n_novel/book/bookshelf/list/v1/", listOf()),
            "directory" to Endpoint("/i18n_novel/book/directory/info/v1/", listOf("book_id" to "0")),
            "landpage" to Endpoint("/i18n_novel/book/land_page_info/v1/", listOf("book_id" to "0")),
            "items" to Endpoint("/i18n_novel/reader/items/full/v1/", listOf("item_id" to "0", "book_id" to "0")),
            "shortplay" to Endpoint("/i18n_novel/reader/short_play/get_time/v1/", listOf("item_id" to "0")),
            "comment" to Endpoint("/i18n_novel/ugc/comment/item/list/v1/", listOf("item_id" to "0", "cursor" to "0", "count" to "20")),
        )
    }

    // ---- URL + header building -----------------------------------------

    fun buildUrl(epKey: String, overrides: Map<String, String?> = emptyMap()): String {
        val ep = EP[epKey] ?: throw IllegalArgumentException("unknown endpoint: $epKey")
        val now = System.currentTimeMillis()
        val fresh = mapOf("_rticket" to now.toString(), "ts" to (now / 1000).toString())
        val map = LinkedHashMap<String, String>()
        for ((k, v) in ep.extra) map[k] = v
        for ((k, v) in commonParams()) map[k] = v
        for ((k, v) in fresh) map[k] = v
        for ((k, v) in overrides) {
            if (v == null) map.remove(k) else map[k] = v
        }
        val qs = map.entries.joinToString("&") { (k, v) -> "$k=${encodeURIComponent(v)}" }
        return "https://$apiHost${ep.path}?$qs"
    }

    private fun commonParams(): List<Pair<String, String>> = listOf(
        "device_platform" to "android", "os" to "android", "ssmix" to "a",
        "_rticket" to "0", "ts" to "0", "cdid" to cdid, "channel" to channel,
        "aid" to aid.toString(), "app_name" to appName, "app_id" to appId.toString(),
        "version_code" to versionCode, "version_name" to versionName,
        "manifest_version_code" to manifestVersionCode, "update_version_code" to updateVersionCode,
        "ab_version" to versionName, "resolution" to resolution, "dpi" to dpi,
        "device_type" to deviceType, "device_brand" to deviceBrand,
        "language" to region.language, "os_api" to osApi.toString(), "os_version" to osVersion,
        "ac" to "wifi", "is_pad" to "0", "app_type" to "normal", "sys_region" to region.sysRegion,
        "timezone_name" to region.timezoneName, "app_language" to region.appLanguage,
        "sys_language" to "en", "user_language" to region.appLanguage, "ui_language" to "en",
        "time_zone" to "GMT", "device_dpi" to "160", "app_package" to "com.worldance.drama",
        "timezone_offset" to region.timezoneOffset, "host_abi" to "arm64-v8a", "locale" to region.locale,
        "op_region" to region.opRegion, "build_number" to versionName,
        "region" to region.region, "current_region" to region.region, "app_region" to region.region,
        "iid" to installId, "device_id" to deviceId, "openudid" to "881c12b87962b8f7"
    )

    private fun encodeURIComponent(s: String): String {
        val sb = StringBuilder()
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xFF
            val ok = (c in 'A'.code..'Z'.code) || (c in 'a'.code..'z'.code) || (c in '0'.code..'9'.code) ||
                c == '-'.code || c == '_'.code || c == '.'.code || c == '!'.code || c == '~'.code ||
                c == '*'.code || c == '\''.code || c == '('.code || c == ')'.code
            if (ok) sb.append(c.toChar()) else sb.append('%').append(String.format("%02X", c))
        }
        return sb.toString()
    }

    fun signHeaders(method: String, url: String, body: ByteArray?): Map<String, String> {
        val bodyPresent = body != null && body.isNotEmpty()
        val stub = if (method.uppercase() == "POST" && bodyPresent)
            MeloloSign.md5(body!!).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }.uppercase()
        else null
        val ts = System.currentTimeMillis() / 1000
        val u = URL(url)
        val pathQuery = u.path + (u.query?.let { "?$it" } ?: "")
        val rand = random.nextInt(Int.MAX_VALUE).toLong()
        val randBytes = ByteArray(4).also { random.nextBytes(it) }

        val headers = LinkedHashMap<String, String>()
        headers["user-agent"] = userAgent
        headers["accept-encoding"] = "gzip, deflate"
        headers["sdk-version"] = "2"
        headers["age-range"] = "5"
        headers["accept"] = "application/json; charset=utf-8,application/x-protobuf"
        headers["x-tt-dm-status"] = "login=0;ct=1;rt=8"
        headers["passport-sdk-version"] = "1"
        headers["x-vc-bdturing-sdk-version"] = "2.4.4.i18n"
        headers["X-Khronos"] = ts.toString()
        headers["X-Gorgon"] = MeloloSign.gorgonCalculate(pathQuery, stub, "", ts.toString())
        headers["X-Ladon"] = MeloloSign.ladonEncrypt(ts, licenseId, aid, randBytes)
        headers["X-Argus"] = MeloloSign.argusGetSign(
            MeloloSign.ArgusInput(
                query = u.query ?: "",
                stub = stub,
                ts = ts,
                rand = rand,
                deviceId = deviceId,
                installId = installId,
                appVersion = appVersion,
                sdkVersion = sdkVersion,
                sdkVersionInt = sdkVersionInt,
                aid = aid,
                licenseId = licenseId,
                deviceType = deviceType
            )
        )
        headers["x-ss-req-ticket"] = System.currentTimeMillis().toString()
        if (stub != null) headers["x-ss-stub"] = stub
        return headers
    }

    // ---- transport ------------------------------------------------------

    data class Resp(val status: Int, val body: ByteArray) {
        fun text(): String = String(body, Charsets.UTF_8)
    }

    fun request(method: String, url: String, headers: Map<String, String>, body: ByteArray? = null): Resp {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method.uppercase()
        conn.connectTimeout = 30000
        conn.readTimeout = 30000
        for ((k, v) in headers) conn.setRequestProperty(k, v)
        if (body != null && method.uppercase() == "POST") {
            conn.doOutput = true
            conn.outputStream.use { it.write(body) }
        }
        val status = conn.responseCode
        val stream = if (status < 400) conn.inputStream else conn.errorStream
        var bytes = stream?.readBytes() ?: ByteArray(0)
        val enc = (conn.getHeaderField("Content-Encoding") ?: "").lowercase()
        try {
            bytes = when {
                enc.contains("gzip") -> GZIPInputStream(ByteArrayInputStream(bytes)).readBytes()
                enc.contains("deflate") -> InflaterInputStream(ByteArrayInputStream(bytes)).readBytes()
                else -> bytes
            }
        } catch (_: Exception) {
        }
        conn.disconnect()
        return Resp(status, bytes)
    }

    fun get(epKey: String, overrides: Map<String, String?> = emptyMap()): Resp {
        val url = buildUrl(epKey, overrides)
        val headers = signHeaders("GET", url, null)
        return request("GET", url, headers)
    }

    fun post(epKey: String, overrides: Map<String, String?> = emptyMap(), jsonBody: String): Resp {
        val url = buildUrl(epKey, overrides)
        val body = jsonBody.toByteArray(Charsets.UTF_8)
        val headers = signHeaders("POST", url, body).toMutableMap()
        headers["content-type"] = "application/json; charset=utf-8"
        return request("POST", url, headers, body)
    }

    // video_detail (episode list) body — matches melolo.cjs `drama` command
    fun videoDetailBody(seriesId: String): String =
        """{"biz_param":{"detail_page_version":0,"disable_digg_stat":false,"page_count":300,"disable_video_relate_book":false,"from_video_id":"","need_all_video_definition":false,"need_mp4_align":false,"source":4,"use_os_player":false,"use_server_dns":false,"video_id_type":1},"series_id":"$seriesId"}"""
}
