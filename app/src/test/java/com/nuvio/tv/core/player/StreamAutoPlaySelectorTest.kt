package com.nuvio.tv.core.player

import com.nuvio.tv.core.build.AppFeaturePolicy
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.pluginBingeGroup
import com.nuvio.tv.domain.model.StreamBehaviorHints
import com.nuvio.tv.domain.model.StreamDebridCacheState
import com.nuvio.tv.domain.model.StreamDebridCacheStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamAutoPlaySelectorTest {

    @Test
    fun `orderAddonStreams follows installed addon order and leaves plugins last`() {
        val plugin = addonStreams("Plugin")
        val addonB = addonStreams("AddonB")
        val addonA = addonStreams("AddonA")
        val unknown = addonStreams("UnknownPlugin")

        val ordered = StreamAutoPlaySelector.orderAddonStreams(
            streams = listOf(plugin, addonB, addonA, unknown),
            installedOrder = listOf("AddonA", "AddonB")
        )

        assertEquals(listOf(addonA, addonB, plugin, unknown), ordered)
    }

    @Test
    fun `bingeGroup-first selects matching stream before first stream mode`() {
        val first = stream(
            addonName = "AddonA",
            url = "https://example.com/first.m3u8",
            name = "1080p",
            bingeGroup = "other-group"
        )
        val preferred = stream(
            addonName = "AddonB",
            url = "https://example.com/preferred.m3u8",
            name = "720p",
            bingeGroup = "same-group"
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(first, preferred),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "same-group",
            preferBingeGroupInSelection = true
        )

        assertEquals(preferred, selected)
    }

    @Test
    fun `falls back to normal mode when no bingeGroup match exists`() {
        val first = stream(
            addonName = "AddonA",
            url = "https://example.com/first.m3u8",
            name = "First",
            bingeGroup = "group-a"
        )
        val second = stream(
            addonName = "AddonB",
            url = "https://example.com/second.m3u8",
            name = "Second",
            bingeGroup = "group-b"
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(first, second),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "missing-group",
            preferBingeGroupInSelection = true
        )

        assertEquals(first, selected)
    }

    @Test
    fun `bingeGroup-first ignores source and addon plugin filters`() {
        val filteredOutAddonMatch = stream(
            addonName = "AddonFilteredOut",
            url = "https://example.com/addon-match.m3u8",
            bingeGroup = "same-group"
        )
        val allowedPluginMatch = stream(
            addonName = "PluginAllowed",
            url = "https://example.com/plugin-match.m3u8",
            bingeGroup = "same-group"
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(filteredOutAddonMatch, allowedPluginMatch),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ENABLED_PLUGINS_ONLY,
            installedAddonNames = setOf("AddonFilteredOut"),
            selectedAddons = emptySet(),
            selectedPlugins = setOf("PluginAllowed"),
            preferredBingeGroup = "same-group",
            preferBingeGroupInSelection = true
        )

        assertEquals(filteredOutAddonMatch, selected)
    }

    @Test
    fun `regex mode still works when bingeGroup missing or no match`() {
        val nonMatch = stream(
            addonName = "AddonA",
            url = "https://example.com/a.m3u8",
            name = "720p"
        )
        val regexMatch = stream(
            addonName = "AddonB",
            url = "https://example.com/b.m3u8",
            name = "2160p Remux"
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(nonMatch, regexMatch),
            mode = StreamAutoPlayMode.REGEX_MATCH,
            regexPattern = "2160p|Remux",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "unmatched-group",
            preferBingeGroupInSelection = true
        )

        assertEquals(regexMatch, selected)
    }

    @Test
    fun `blank preferredBingeGroup behaves as disabled`() {
        val first = stream(
            addonName = "AddonA",
            url = "https://example.com/first.m3u8",
            bingeGroup = "group-a"
        )
        val second = stream(
            addonName = "AddonB",
            url = "https://example.com/second.m3u8",
            bingeGroup = "group-b"
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(first, second),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "   ",
            preferBingeGroupInSelection = true
        )

        assertEquals(first, selected)
    }

    @Test
    fun `manual mode auto-selects matching bingeGroup when prefer enabled`() {
        // Binge-group continuity is intentionally allowed in MANUAL mode so
        // next-episode / resume can skip the picker when a group was locked in.
        val matched = stream(
            addonName = "AddonA",
            url = "https://example.com/match.m3u8",
            bingeGroup = "same-group"
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(matched),
            mode = StreamAutoPlayMode.MANUAL,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "same-group",
            preferBingeGroupInSelection = true
        )

        assertEquals(matched, selected)
    }

    @Test
    fun `plugin binge group is selected when the autoplay source only allows addons`() {
        val plugin = stream(
            addonName = "ExamplePlugin",
            url = "https://example.com/e6.mkv",
            name = "480p",
            bingeGroup = "local-plugin-example-plugin|480"
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(plugin),
            mode = StreamAutoPlayMode.MANUAL,
            regexPattern = "",
            source = StreamAutoPlaySource.INSTALLED_ADDONS_ONLY,
            installedAddonNames = setOf("ExampleAddon"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "local-plugin-example-plugin|480",
            preferBingeGroupInSelection = true
        )

        assertEquals(plugin, selected)
    }

    @Test
    fun `plugin binge group selects the played quality instead of the first stream`() {
        val fullHd = stream(
            addonName = "Example",
            url = "https://example.com/1080.m3u8",
            name = "1080p",
            bingeGroup = "local-plugin-example|1080p"
        )
        val hd = stream(
            addonName = "Example",
            url = "https://example.com/720.m3u8",
            name = "720p",
            bingeGroup = "local-plugin-example|720p"
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(fullHd, hd),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = emptySet(),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "local-plugin-example|720p",
            preferBingeGroupInSelection = true
        )

        assertEquals(hd, selected)
    }

    @Test
    fun `plugin binge group keeps the source and label when the episode title and host change`() {
        val saved = pluginBingeGroup(
            scraperId = "src",
            url = "https://cdn-a.example.net/ep1.m3u8",
            name = "ExampleHost",
            title = "Episode 1 Dual Audio",
            quality = "720p"
        )
        val otherLabel = pluginBingeGroup(
            scraperId = "src",
            url = "https://cdn-b.example.net/ep2.m3u8",
            name = "ExampleHost",
            title = "Episode 2 Original",
            quality = "720p"
        )
        val sameLabel = pluginBingeGroup(
            scraperId = "src",
            url = "https://cdn-c.example.net/ep2.m3u8",
            name = "ExampleHost",
            title = "Episode 2 Dual Audio",
            quality = "720p"
        )
        val original = stream(
            addonName = "Example",
            url = "https://example.com/original.m3u8",
            bingeGroup = otherLabel
        )
        val dual = stream(
            addonName = "Example",
            url = "https://example.com/dual.m3u8",
            bingeGroup = sameLabel
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(original, dual),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = emptySet(),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = saved,
            preferBingeGroupInSelection = true
        )

        assertEquals(dual, selected)
    }

    @Test
    fun `a different plugin quality falls back when that variant is missing`() {
        val fullHd = stream(
            addonName = "Example",
            url = "https://example.com/1080.m3u8",
            bingeGroup = "local-plugin-example|1080p"
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(fullHd),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = emptySet(),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "local-plugin-example|720p",
            preferBingeGroupInSelection = true
        )

        assertEquals(fullHd, selected)
    }

    @Test
    fun `legacy plugin binge group still matches the same provider`() {
        val other = stream(
            addonName = "Other",
            url = "https://example.com/other.m3u8",
            bingeGroup = "local-plugin-other|1080p"
        )
        val provider = stream(
            addonName = "Example",
            url = "https://example.com/1080.m3u8",
            bingeGroup = "local-plugin-example|1080p"
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(other, provider),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = emptySet(),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "local-plugin-example",
            preferBingeGroupInSelection = true
        )

        assertEquals(provider, selected)
    }

    @Test
    fun `addon binge group still matches a torrent while its debrid check is running`() {
        val nextFilename = "Show.S01E02.1080p.mkv"
        val checking = stream(
            addonName = "ExampleAddon",
            name = "1080p",
            infoHash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            bingeGroup = "example-addon|1080p",
            cacheState = StreamDebridCacheState.CHECKING,
            filename = nextFilename
        )
        val otherQuality = stream(
            addonName = "ExampleAddon",
            name = "720p",
            infoHash = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
            bingeGroup = "example-addon|720p",
            cacheState = StreamDebridCacheState.CACHED,
            filename = "Show.S01E02.720p.mkv"
        )

        val filenameMatches = listOf(otherQuality, checking).filter { candidate ->
            FilenameEpisodeMatcher.matches(candidate.behaviorHints?.filename, nextFilename)
        }
        val selected = StreamAutoPlaySelector.selectEarlyBingeGroupMatch(
            filenameMatches,
            "example-addon|1080p"
        )

        assertEquals(checking, selected)
        assertNull(
            StreamAutoPlaySelector.selectEarlyBingeGroupMatch(
                filenameMatches,
                "example-addon|720p"
            )
        )
    }

    @Test
    fun `first stream skips checking and not cached local debrid streams`() {
        val checking = stream(
            addonName = "AddonA",
            name = "Checking",
            infoHash = "abc123",
            cacheState = StreamDebridCacheState.CHECKING
        )
        val notCached = stream(
            addonName = "AddonA",
            name = "Not cached",
            infoHash = "def456",
            cacheState = StreamDebridCacheState.NOT_CACHED
        )
        val unknown = stream(
            addonName = "AddonA",
            name = "Unknown",
            infoHash = "unknown",
            cacheState = StreamDebridCacheState.UNKNOWN
        )
        val cached = stream(
            addonName = "AddonA",
            name = "Cached",
            infoHash = "ghi789",
            cacheState = StreamDebridCacheState.CACHED
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(checking, notCached, unknown, cached),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet()
        )

        assertEquals(cached, selected)
    }

    @Test
    fun `first stream selects a stream that only has a YouTube id`() {
        // The two streams an addon such as Newsio returns for a YouTube video: the bare ytId,
        // then the watch page as an external link.
        val youTube = stream(addonName = "AddonA", name = "Play video in app", ytId = "dQw4w9WgXcQ")
        val watchPage = stream(
            addonName = "AddonA",
            name = "Open in YouTube app",
            externalUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(youTube, watchPage),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet()
        )

        if (AppFeaturePolicy.inAppTrailerPlaybackEnabled) {
            assertEquals(youTube, selected)
        } else {
            // Without in-app playback the video would open externally, like the watch page.
            assertNull(selected)
        }
    }

    @Test
    fun `first stream skips a blank YouTube id`() {
        val blank = stream(addonName = "AddonA", name = "Blank", ytId = "  ")
        val direct = stream(addonName = "AddonA", url = "https://example.com/direct.m3u8")

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(blank, direct),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet()
        )

        assertEquals(direct, selected)
    }

    @Test
    fun `regex mode selects a matching stream that only has a YouTube id`() {
        val direct = stream(addonName = "AddonA", url = "https://example.com/direct.m3u8", name = "Mirror")
        val youTube = stream(addonName = "AddonA", name = "YouTube", ytId = "dQw4w9WgXcQ")

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(direct, youTube),
            mode = StreamAutoPlayMode.REGEX_MATCH,
            regexPattern = "youtube",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet()
        )

        if (AppFeaturePolicy.inAppTrailerPlaybackEnabled) {
            assertEquals(youTube, selected)
        } else {
            assertNull(selected)
        }
    }

    @Test
    fun `orderAddonStreams keeps cached local torrent groups in installed addon order`() {
        val regular = addonStreams(
            "AddonA",
            stream(
                addonName = "AddonA",
                url = "https://example.com/regular.m3u8"
            )
        )
        val cachedDebrid = addonStreams(
            "AddonB",
            stream(
                addonName = "AddonB",
                infoHash = "abc123",
                cacheState = StreamDebridCacheState.CACHED
            )
        )

        val ordered = StreamAutoPlaySelector.orderAddonStreams(
            streams = listOf(regular, cachedDebrid),
            installedOrder = listOf("AddonA", "AddonB")
        )

        assertEquals(listOf(regular, cachedDebrid), ordered)
    }

    @Test
    fun `same source pick only considers the current addon`() {
        val otherAddonMatch = stream(
            addonName = "OtherAddon",
            url = "https://example.com/other.m3u8",
            filename = "Show.S01E04.mkv"
        )
        val mine = stream(
            addonName = "Mine",
            url = "https://example.com/mine.m3u8",
            filename = "Show.S01E04.LATINO.mkv"
        )

        val selected = StreamAutoPlaySelector.selectSameSourceStream(
            streams = listOf(otherAddonMatch, mine),
            addonName = "Mine",
            nextFilename = "Show.S01E04.mkv"
        )

        assertEquals(mine, selected)
    }

    @Test
    fun `same source pick prefers filename language quality and size match`() {
        val wrongLanguage = stream(
            addonName = "Mine",
            url = "https://example.com/wrong.m3u8",
            name = "English 720p",
            filename = "Show.S01E04.ENG.720p.mkv",
            videoSize = 400_000_000L,
            qualityValue = 2
        )
        val rightOne = stream(
            addonName = "Mine",
            url = "https://example.com/right.m3u8",
            name = "Latino 1080p",
            filename = "Show.S01E04.LATINO.1080p.mkv",
            videoSize = 1_100_000_000L,
            qualityValue = 3
        )

        val selected = StreamAutoPlaySelector.selectSameSourceStream(
            streams = listOf(wrongLanguage, rightOne),
            addonName = "Mine",
            nextFilename = "Show.S01E04.LATINO.1080p.mkv",
            currentText = "Latino 1080p Show.S01E03.LATINO.1080p.mkv",
            currentSizeBytes = 1_000_000_000L,
            currentQualityValue = 3
        )

        assertEquals(rightOne, selected)
    }

    @Test
    fun `same source pick prefers binge group over first playable`() {
        val first = stream(
            addonName = "Mine",
            url = "https://example.com/first.m3u8",
            name = "First"
        )
        val binge = stream(
            addonName = "Mine",
            url = "https://example.com/binge.m3u8",
            name = "Binge",
            bingeGroup = "same-group"
        )

        val selected = StreamAutoPlaySelector.selectSameSourceStream(
            streams = listOf(first, binge),
            addonName = "Mine",
            bingeGroup = "same-group"
        )

        assertEquals(binge, selected)
    }

    @Test
    fun `same source pick returns null when the source has no playable stream`() {
        val uncached = stream(
            addonName = "Mine",
            infoHash = "0123456789abcdef0123456789abcdef01234567",
            cacheState = StreamDebridCacheState.NOT_CACHED
        )
        val other = stream(
            addonName = "OtherAddon",
            url = "https://example.com/other.m3u8"
        )

        val selected = StreamAutoPlaySelector.selectSameSourceStream(
            streams = listOf(uncached, other),
            addonName = "Mine"
        )

        assertNull(selected)
    }

    private fun stream(
        addonName: String,
        url: String? = null,
        name: String? = null,
        title: String? = null,
        description: String? = null,
        bingeGroup: String? = null,
        infoHash: String? = null,
        cacheState: StreamDebridCacheState? = null,
        ytId: String? = null,
        externalUrl: String? = null,
        filename: String? = null,
        videoSize: Long? = null,
        qualityValue: Int = -1
    ): Stream = Stream(
        name = name,
        title = title,
        description = description,
        url = url,
        ytId = ytId,
        infoHash = infoHash,
        fileIdx = null,
        externalUrl = externalUrl,
        behaviorHints = StreamBehaviorHints(
            notWebReady = null,
            bingeGroup = bingeGroup,
            countryWhitelist = null,
            proxyHeaders = null,
            filename = filename,
            videoSize = videoSize,
        ),
        addonName = addonName,
        addonLogo = null,
        qualityValue = qualityValue,
        debridCacheStatus = cacheState?.let {
            StreamDebridCacheStatus(
                providerId = "torbox",
                providerName = "Torbox",
                state = it
            )
        }
    )

    private fun addonStreams(
        addonName: String,
        vararg streams: Stream
    ): AddonStreams = AddonStreams(
        addonName = addonName,
        addonLogo = null,
        streams = streams.toList()
    )
}
