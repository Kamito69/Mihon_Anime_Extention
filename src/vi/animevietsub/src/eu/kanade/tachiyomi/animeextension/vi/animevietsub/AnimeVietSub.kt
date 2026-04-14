package eu.kanade.tachiyomi.animeextension.vi.animevietsub

import android.app.Application
import android.content.SharedPreferences
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.ParsedAnimeHttpSource
import eu.kanade.tachiyomi.lib.playlistutils.PlaylistUtils
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.util.asJsoup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Locale

class AnimeVietSub : ConfigurableAnimeSource, ParsedAnimeHttpSource() {

    override val name = "AnimeVietSub"

    override val baseUrl by lazy { preferences.getString(PREF_DOMAIN_KEY, DEFAULT_DOMAIN)!! }

    override val lang = "vi"

    override val supportsLatest = true

    override val client: OkHttpClient = network.cloudflareClient

    private val preferences: SharedPreferences by lazy {
        Injekt.get<Application>().getSharedPreferences("source_$id", 0x0000)
    }

    private val json = Json { ignoreUnknownKeys = true }

    override fun headersBuilder(): Headers.Builder = Headers.Builder().apply {
        add(
            "User-Agent",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        )
        add("Referer", "$baseUrl/")
    }

    // ============================== Popular Anime ==============================

    override fun popularAnimeSelector() = "div.TPostMv div.TPost.B > a"

    override fun popularAnimeRequest(page: Int): Request =
        GET("$baseUrl/anime-bo/page/$page/", headers)

    override fun popularAnimeFromElement(element: Element): SAnime {
        return SAnime.create().apply {
            setUrlWithoutDomain(element.attr("href"))
            title = element.selectFirst("div.Title")?.text() ?: element.attr("title")
            thumbnail_url = element.selectFirst("img")?.let {
                it.attr("abs:src").ifEmpty { it.attr("abs:data-src") }
            }
        }
    }

    override fun popularAnimeNextPageSelector() = "a.next.page-numbers, .pagination a.next"

    // ============================== Latest Anime ==============================

    override fun latestUpdatesSelector() = "div.TPostMv div.TPost.B > a"

    override fun latestUpdatesRequest(page: Int): Request =
        if (page == 1) {
            GET("$baseUrl/anime-moi/", headers)
        } else {
            GET("$baseUrl/anime-moi/trang-$page.html", headers)
        }

    override fun latestUpdatesFromElement(element: Element) = popularAnimeFromElement(element)

    override fun latestUpdatesNextPageSelector() = popularAnimeNextPageSelector()

    // ============================== Search Anime ==============================

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        return if (query.isNotEmpty()) {
            val formBody = FormBody.Builder()
                .add("keyword", query)
                .build()
            POST("$baseUrl/tim-kiem/", headers, formBody)
        } else {
            latestUpdatesRequest(page)
        }
    }

    override fun searchAnimeSelector() = "div.TPostMv div.TPost.B > a"

    override fun searchAnimeFromElement(element: Element) = popularAnimeFromElement(element)

    override fun searchAnimeNextPageSelector() = popularAnimeNextPageSelector()

    // ============================== Anime Details ==============================

    override suspend fun getAnimeDetails(anime: SAnime): SAnime {
        val document = client.newCall(GET(baseUrl + anime.url, headers)).execute().asJsoup()

        anime.title = document.selectFirst("h1.Title")?.text() ?: ""

        val subTitle = document.selectFirst("h2.SubTitle")?.text() ?: ""
        val description = document.selectFirst(".Description")?.text() ?: ""
        anime.description = if (subTitle.isNotEmpty()) "($subTitle)\n\n$description" else description

        // ul.InfoList li.AAIco-adjust xác nhận từ detail.html
        anime.genre = document.select("ul.InfoList li.AAIco-adjust:contains(Thể loại) a")
            .joinToString(", ") { it.text() }

        anime.thumbnail_url = document.selectFirst(".Image img")?.run {
            attr("abs:src").ifEmpty { attr("abs:data-src") }
        }

        val statusText = document.select("ul.InfoList li.AAIco-adjust:contains(Trạng thái)").text()
        anime.status = parseStatus(statusText)

        anime.author = document.select("ul.InfoList li.AAIco-adjust:contains(Đạo diễn)")
            .text().substringAfter("Đạo diễn:").trim()
        anime.artist = document.select("ul.InfoList li.AAIco-adjust:contains(Studio) a").text()

        anime.initialized = true
        return anime
    }

    override fun animeDetailsParse(document: Document): SAnime = throw UnsupportedOperationException()

    private fun parseStatus(blob: String): Int {
        val t = blob.lowercase(Locale.ROOT)
        return when {
            t.contains("hoàn") || t.contains("completed") -> SAnime.COMPLETED
            t.contains("đang") || t.contains("ongoing") -> SAnime.ONGOING
            else -> SAnime.UNKNOWN
        }
    }

    // ============================== Episode List ==============================

    override fun episodeListSelector() = "#list-server .list-episode li a.episode-link"

    override fun episodeListParse(response: Response): List<SEpisode> {
        var doc = response.asJsoup()

        // Detail page (/phim/{slug}/) KHÔNG có #list-server (xác nhận từ detail.html)
        // → Lấy link tập mới nhất từ li.latest_eps, hoặc follow watch_button_more
        if (doc.select("#list-server").isEmpty()) {
            val playUrl = doc.selectFirst("li.AAIco-adjust.latest_eps a")?.attr("abs:href")
                ?: doc.selectFirst("a.watch_button_more, a[href*='xem-phim.html']")?.attr("abs:href")
                ?: return emptyList()
            doc = client.newCall(GET(playUrl, headers)).execute().asJsoup()
        }

        return doc.select(episodeListSelector()).map { a ->
            SEpisode.create().apply {
                setUrlWithoutDomain(a.attr("href"))
                val titleAttr = a.attr("title")
                val epText = a.text().trim()
                name = when {
                    titleAttr.isNotEmpty() -> titleAttr
                    epText.all { it.isDigit() } -> "Tập $epText"
                    else -> epText
                }
                episode_number = epText.filter { it.isDigit() || it == '.' }
                    .toFloatOrNull() ?: 1F
            }
        }.reversed()
    }

    override fun episodeFromElement(element: Element): SEpisode = throw UnsupportedOperationException()

    // ============================== Video List ==============================

    override fun videoListParse(response: Response): List<Video> {
        val doc = response.asJsoup()
        val scriptText = doc.select("script:not([src])").joinToString("\n") { it.data() }

        val raw = Regex(
            """window\.PLAYER_DATA\s*=\s*(\{.+?\});""",
            setOf(RegexOption.DOT_MATCHES_ALL),
        ).find(scriptText)?.groupValues?.get(1) ?: return emptyList()

        val data = runCatching { json.decodeFromString<PlayerDataJson>(raw) }.getOrNull()
            ?: return emptyList()

        return when (data.playTech) {
            "iframe" -> {
                val iframeUrl = data.link?.jsonPrimitive?.contentOrNull ?: return emptyList()
                extractFromIframe(iframeUrl)
            }
            "api", "all" -> {
                // link có thể là Array hoặc String (thông báo lỗi)
                val arr = runCatching { data.link?.jsonArray }.getOrNull()
                    ?: return emptyList()
                arr.mapNotNull { el ->
                    runCatching {
                        val obj = el.jsonObject
                        val file = obj["file"]?.jsonPrimitive?.contentOrNull
                            ?.replace("&http", "http")
                            ?: return@mapNotNull null
                        val label = obj["label"]?.jsonPrimitive?.contentOrNull ?: "Unknown"
                        Pair(file, label)
                    }.getOrNull()
                }.flatMap { (file, label) ->
                    if (file.contains(".m3u8")) {
                        PlaylistUtils(client).extractFromHls(file, referer = baseUrl)
                            .map { v -> Video(v.url, "$label - ${v.quality}", v.url, v.headers) }
                    } else {
                        listOf(Video(file, label, file, headers))
                    }
                }
            }
            "embed" -> {
                val embedUrl = data.link?.jsonPrimitive?.contentOrNull ?: return emptyList()
                listOf(Video(embedUrl, "Embed", embedUrl, headers))
            }
            else -> emptyList()
        }
    }

    private fun extractFromIframe(iframeUrl: String): List<Video> {
        val body = runCatching {
            client.newCall(GET(iframeUrl, headers)).execute().body?.string()
        }.getOrNull() ?: return emptyList()

        // Thử tìm HLS URL trực tiếp trong HTML của iframe player
        val hls = Regex("""["']?(https?://[^"'\s]+\.m3u8[^"'\s]*)["']?""")
            .find(body)?.groupValues?.get(1)

        return if (hls != null) {
            PlaylistUtils(client).extractFromHls(hls, referer = iframeUrl)
        } else {
            emptyList()
        }
    }

    @Serializable
    data class PlayerDataJson(
        val link: JsonElement? = null,
        val playTech: String? = null,
    )

    override fun videoListSelector(): String = throw UnsupportedOperationException()
    override fun videoFromElement(element: Element): Video = throw UnsupportedOperationException()
    override fun videoUrlParse(document: Document): String = throw UnsupportedOperationException()

    // ============================== Preferences ==============================

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        ListPreference(screen.context).apply {
            key = PREF_DOMAIN_KEY
            title = "Tên miền (Domain)"
            entries = arrayOf("animevietsub.id")
            entryValues = arrayOf(DEFAULT_DOMAIN)
            setDefaultValue(DEFAULT_DOMAIN)
            summary = "%s"
            setOnPreferenceChangeListener { _, newValue ->
                preferences.edit().putString(key, newValue as String).commit()
            }
        }.also(screen::addPreference)
    }

    companion object {
        private const val PREF_DOMAIN_KEY = "override_domain_key"
        private const val DEFAULT_DOMAIN = "https://animevietsub.id"
    }
}
