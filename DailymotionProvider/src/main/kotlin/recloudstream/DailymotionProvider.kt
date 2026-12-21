package recloudstream

import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SearchResponseList
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.toNewSearchResponseList
import com.lagradost.cloudstream3.utils.AppUtils.tryParseJson
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.StringUtils.encodeUri
import com.lagradost.cloudstream3.utils.loadExtractor

class DailymotionProvider : MainAPI() {
    data class VideoSearchResponse(@JsonProperty("list") val list: List<VideoItem>)
    data class VideoItem(
        @JsonProperty("id") val id: String,
        @JsonProperty("title") val title: String,
        @JsonProperty("thumbnail_360_url") val thumbnail360Url: String?
    )
    data class VideoDetailResponse(
        @JsonProperty("id") val id: String,
        @JsonProperty("title") val title: String,
        @JsonProperty("description") val description: String?,
        @JsonProperty("thumbnail_720_url") val thumbnail720Url: String?
    )

    override var mainUrl = "https://api.dailymotion.com"
    override var name = "Dailymotion"
    override val supportedTypes = setOf(TvType.Others)
    override var lang = "en"
    override val hasMainPage = true

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val response = app.get("$mainUrl/videos?fields=id,title,thumbnail_360_url&limit=26&page=$page").text
        val popular = tryParseJson<VideoSearchResponse>(response)?.list.orEmpty()
        return newHomePageResponse(
            listOf(HomePageList("Popular", popular.map { it.toSearchResponse() }, true))
        )
    }

    override suspend fun search(query: String, page: Int): SearchResponseList? {
        val response = app.get("$mainUrl/videos?fields=id,title,thumbnail_360_url&limit=26&page=$page&search=${query.encodeUri()}").text
        return tryParseJson<VideoSearchResponse>(response)?.list
            ?.map { it.toSearchResponse() }?.toNewSearchResponseList()
    }

    override suspend fun load(url: String): LoadResponse? {
        val videoId = extractVideoId(url) ?: return null
        val response = app.get("$mainUrl/video/$videoId?fields=id,title,description,thumbnail_720_url").text
        val video = tryParseJson<VideoDetailResponse>(response) ?: return null
        return newMovieLoadResponse(
            video.title,
            "https://www.dailymotion.com/video/${video.id}",
            TvType.Others,
            video.id
        ) {
            plot = video.description
            posterUrl = video.thumbnail720Url
        }
    }

    private fun extractVideoId(value: String): String? {
        val input = value.trim()
        return Regex("(?:dailymotion\\.com/video/|dai\\.ly/)([A-Za-z0-9]+)")
            .find(input)?.groupValues?.getOrNull(1)
            ?: input.takeIf { it.matches(Regex("[A-Za-z0-9]+")) }
    }

    private fun VideoItem.toSearchResponse(): SearchResponse {
        return newMovieSearchResponse(
            title,
            "https://www.dailymotion.com/video/$id",
            TvType.Others
        ) {
            posterUrl = thumbnail360Url
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val videoId = extractVideoId(data) ?: return false
        return loadExtractor(
            "https://www.dailymotion.com/embed/video/$videoId",
            subtitleCallback,
            callback
        )
    }
}
