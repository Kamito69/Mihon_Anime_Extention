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

    override fun popularAnimeSelector() = ".MovieList li.TPostMv, .MovieListTopCn .TPostMv"

    override fun popularAnimeRequest(page: Int): Request = GET("$baseUrl/bang-xep-hang.html", headers)

    override fun popularAnimeFromElement(element: Element): SAnime {
        val anime = SAnime.create()
        val a = element.selectFirst("a") ?: return anime
        anime.setUrlWithoutDomain(a.attr("href"))
        anime.title = a.selectFirst(".Title")?.text() ?: a.attr("title")
        anime.thumbnail_url = element.selectFirst("img")?.run {
            attr("abs:src").ifEmpty { attr("abs:data-src") }
        }
        return anime
    }

    override fun popularAnimeNextPageSelector(): String? = "ul.pagination li a.next"

    // ============================== Latest Anime ==============================

    override fun latestUpdatesSelector() = "section#single-home li.TPostMv"

    override fun latestUpdatesRequest(page: Int): Request =
        if (page == 1) GET(baseUrl, headers) else GET("$baseUrl/anime-moi/trang-$page.html", headers)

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

    override fun searchAnimeSelector() = ".MovieList li.TPostMv"

    override fun searchAnimeFromElement(element: Element) = popularAnimeFromElement(element)

    override fun searchAnimeNextPageSelector() = popularAnimeNextPageSelector()

    // ============================== Anime Details ==============================

    override suspend fun getAnimeDetails(anime: SAnime): SAnime {
        val document = client.newCall(GET(baseUrl + anime.url, headers)).execute().asJsoup()

        anime.title = document.selectFirst("h1.Title")?.text() ?: ""
        anime.genre = document.select("li.AAIco-adjust:contains(Thể loại) a").joinToString(", ") { it.text() }
        anime.description = document.selectFirst(".Description")?.text() ?: ""
        anime.thumbnail_url = document.selectFirst(".Image img")?.run {
            attr("abs:src").ifEmpty { attr("abs:data-src") }
        }

        val statusText = document.select("li.AAIco-adjust:contains(Trạng thái)").text()
        anime.status = parseStatus(statusText)

        anime.author = document.select("li.AAIco-adjust:contains(Đạo diễn)").text().substringAfter("Đạo diễn:").trim()
        anime.artist = document.select("li.AAIco-adjust:contains(Studio) a").text()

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

    override fun episodeListSelector(): String = "ul.list-episode li a"

    override fun episodeListParse(response: Response): List<SEpisode> {
        var document = response.asJsoup()

        val watchButton = document.selectFirst("a.watch_button_more, a[href*='/xem-phim.html']")
        if (watchButton != null) {
            document = client.newCall(GET(watchButton.attr("abs:href"), headers)).execute().asJsoup()
        }

        return document.select(episodeListSelector()).map { element ->
            SEpisode.create().apply {
                setUrlWithoutDomain(element.attr("href"))
                val epText = element.text().trim()
                name = if (epText.all { it.isDigit() }) "Tập $epText" else epText
                episode_number = epText.filter { it.isDigit() || it == '.' }.toFloatOrNull() ?: 1F
            }
        }.reversed()
    }

    override fun episodeFromElement(element: Element): SEpisode = throw UnsupportedOperationException()

    // ============================== Video List ==============================

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()
        val scriptHtml = document.select("script").html()

        // Extract PLAYER_DATA
        val playerDataJson = Regex("""window\.PLAYER_DATA\s*=\s*(\{.*?\});""").find(scriptHtml)?.groupValues?.get(1)
        if (playerDataJson != null) {
            val playerData = runCatching { json.decodeFromString<PlayerDataJson>(playerDataJson) }.getOrNull()
            if (playerData?.link != null) {
                val link = playerData.link
                if (link.contains("storage.googleapiscdn.com") || playerData.playTech == "iframe") {
                    val iframeResponse = client.newCall(GET(link, headers)).execute()
                    val iframeHtml = iframeResponse.body?.string().orEmpty()

                    val hlsUrl = Regex("""file:\s*"([^"]*\.m3u8[^"]*)"""").find(iframeHtml)?.groupValues?.get(1)
                        ?: Regex("""source:\s*"([^"]*\.m3u8[^"]*)"""").find(iframeHtml)?.groupValues?.get(1)

                    if (hlsUrl != null) {
                        return PlaylistUtils(client).extractFromHls(hlsUrl, referer = link)
                    }
                }
            }
        }

        return emptyList()
    }

    @Serializable
    data class PlayerDataJson(
        val link: String? = null,
        val playTech: String? = null,
    )

    override fun videoListSelector(): String = throw UnsupportedOperationException()
    override fun videoFromElement(element: Element): Video = throw UnsupportedOperationException()
    override fun videoUrlParse(document: Document): String = throw UnsupportedOperationException()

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
