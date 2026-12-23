package com.theglobe.core.network

import com.theglobe.core.model.ConnectionRoute
import com.theglobe.core.model.GlobeResult
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceSecrets
import com.theglobe.core.model.ServiceType
import com.theglobe.core.network.clients.ArrApiClient
import com.theglobe.core.network.clients.BazarrApiClient
import com.theglobe.core.network.clients.DiscoverFeedKind
import com.theglobe.core.network.clients.DownloadClientsApiClient
import com.theglobe.core.network.clients.SeerrApiClient
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GlobeNetworkTest {
    private lateinit var server: MockWebServer
    private lateinit var router: EndpointRouter
    private lateinit var http: GlobeHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        router = EndpointRouter(context = null)
        http = GlobeHttpClient(router)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `sonarr client sends X-Api-Key and tolerates unknown JSON fields`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"appName":"Sonarr","version":"4.0.20.3014","branch":"main","brandNewV5Field":{"nested":[1,2,3]}}"""),
        )
        val instance = ServiceInstance("sonarr-test", "Sonarr", ServiceType.SONARR, server.url("").toString().trimEnd('/'))
        val result = ArrApiClient(http).testConnection(instance, ServiceSecrets(apiKey = "secret-key-42"))
        assertTrue(result.success)
        assertEquals("4.0.20.3014", result.detectedVersion)
        assertEquals("secret-key-42", server.takeRequest().getHeader("X-Api-Key"))
    }

    @Test
    fun `sonarr toggleMonitored performs real read-modify-write PUT`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":3,"title":"Halt and Catch Fire","monitored":true,"qualityProfileId":4}"""))
        server.enqueue(MockResponse().setResponseCode(202).setBody("""{"id":3,"title":"Halt and Catch Fire","monitored":false,"qualityProfileId":4}"""))
        val instance = ServiceInstance("sonarr-put", "Sonarr", ServiceType.SONARR, server.url("").toString().trimEnd('/'))
        val res = ArrApiClient(http).toggleMonitored(instance, ServiceSecrets(apiKey = "k"), 3, false)
        assertTrue(res.isSuccess)
        assertEquals("GET", server.takeRequest().method)
        val putReq = server.takeRequest()
        assertEquals("PUT", putReq.method)
        val body = putReq.body.readUtf8()
        assertTrue(body.contains("\"monitored\":false"))
        assertTrue(body.contains("\"title\":\"Halt and Catch Fire\""))
    }

    @Test
    fun `transmission client retries on HTTP 409 and sends integer torrent ids`() = runTest {
        server.enqueue(MockResponse().setResponseCode(409).addHeader("X-Transmission-Session-Id", "session-xyz-999"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"result":"success","arguments":{"version":"4.1.1"}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"result":"success"}"""))
        val instance = ServiceInstance("tr-test", "Transmission", ServiceType.TRANSMISSION, server.url("").toString().trimEnd('/'))
        val client = DownloadClientsApiClient(http)
        val result = client.testConnection(instance, ServiceSecrets())
        assertTrue(result.success)
        assertEquals("4.1.1", result.detectedVersion)
        val stopRes = client.pauseOrResumeItem(instance, ServiceSecrets(), "tr-test:tr:42", pause = true)
        assertTrue(stopRes.isSuccess)
        server.takeRequest()
        val second = server.takeRequest()
        assertEquals("session-xyz-999", second.getHeader("X-Transmission-Session-Id"))
        val stopReq = server.takeRequest()
        assertTrue(stopReq.body.readUtf8().contains("\"ids\":[42]"))
    }

    @Test
    fun `seerr client resolves TMDB poster URLs and parses real nested mediaInfo`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"results":[{"id":693134,"mediaType":"movie","title":"Dune: Part Two","releaseDate":"2024-02-27","posterPath":"/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg","backdropPath":"/xOMo8BRK7PfcJv9JCnx7s5hj0PX.jpg","voteAverage":8.3,"mediaInfo":{"status":5}}]}""",
            ),
        )
        val instance = ServiceInstance("seerr", "Seerr", ServiceType.SEERR, server.url("").toString().trimEnd('/'))
        val res = SeerrApiClient(http).getDiscoverFeed(instance, ServiceSecrets(apiKey = "k"), DiscoverFeedKind.TRENDING)
        assertTrue(res is GlobeResult.Success)
        val item = (res as GlobeResult.Success).data.first()
        assertEquals("https://image.tmdb.org/t/p/w500/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg", item.posterUrl)
        assertEquals("https://image.tmdb.org/t/p/w1280/xOMo8BRK7PfcJv9JCnx7s5hj0PX.jpg", item.backdropUrl)
        assertEquals("AVAILABLE", item.requestStatus.name)
    }

    @Test
    fun `bazarr client parses snake_case version and episode wanted`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{"bazarr_version":"1.6.3"}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[{"sonarrSeriesId":3,"sonarrEpisodeId":101,"seriesTitle":"Halt and Catch Fire","episodeTitle":"I/O","episode_number":"1x1","missing_subtitles":[{"name":"English","code2":"en"}]}]}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[]}"""))
        val instance = ServiceInstance("bazarr", "Bazarr", ServiceType.BAZARR, server.url("").toString().trimEnd('/'))
        val client = BazarrApiClient(http)
        val conn = client.testConnection(instance, ServiceSecrets(apiKey = "k"))
        assertTrue(conn.success)
        assertEquals("1.6.3", conn.detectedVersion)
        val wanted = client.getMissingSubtitles(instance, ServiceSecrets(apiKey = "k"))
        assertTrue(wanted is GlobeResult.Success)
        assertEquals(1, (wanted as GlobeResult.Success).data.size)
        assertEquals(listOf("en"), wanted.data.first().missingLanguages)
    }

    @Test
    fun `endpoint router falls back to remote URL when LAN is unreachable`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"appName":"Radarr","version":"7.0.3"}"""))
        val instance = ServiceInstance(
            id = "radarr-fallback",
            name = "Radarr",
            type = ServiceType.RADARR,
            lanUrl = "http://127.0.0.1:1",
            remoteUrl = server.url("").toString().trimEnd('/'),
            connectTimeoutMs = 2_000L,
        )
        val result = ArrApiClient(http).testConnection(instance, ServiceSecrets(apiKey = "k"))
        assertTrue(result.success)
        assertEquals(ConnectionRoute.REMOTE, result.routeUsed)
        assertEquals(ConnectionRoute.REMOTE, router.activeRouteFor("radarr-fallback"))
    }

    @Test
    fun `unauthorized 401 maps to typed GlobeError Unauthorized`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("Unauthorized"))
        val instance = ServiceInstance("sonarr-401", "Sonarr", ServiceType.SONARR, server.url("").toString().trimEnd('/'))
        val res = ArrApiClient(http).getSystemStatus(instance, ServiceSecrets(apiKey = "bad"))
        assertTrue(res is GlobeResult.Failure)
        assertTrue((res as GlobeResult.Failure).error is com.theglobe.core.model.GlobeError.Unauthorized)
    }
}
