package io.nekohasekai.sagernet.ui

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class ExitIpReportTest {
    @Test fun keepsTheNativeAssessmentAndAllLocationSources() {
        val report = parseExitIpReport("""{
            "ip":"203.0.113.4", "score":0, "scoreTier":"green",
            "asn":"AS64496 Example Network", "asDomain":"example.org",
            "ipAttribute":"residential", "ipSource":"native",
            "ipRangeStart":"203.0.113.0", "ipRangeEnd":"203.0.113.255",
            "trafficKnown":true, "humanTraffic":91.5, "botTraffic":8.5,
            "locations":[{"provider":"DB-IP", "countryCode":"jp", "city":"Tokyo"},
                         {"provider":"ipwho.is", "countryCode":"jp", "city":"Osaka"}]
        }""")
        assertEquals(0, report.score)
        assertEquals("green", report.tier)
        assertEquals("AS64496", report.asn)
        assertEquals("Example Network", report.organization)
        assertEquals("example.org", report.asDomain)
        assertEquals("residential", report.attribute)
        assertEquals("native", report.source)
        assertEquals("203.0.113.0 – 203.0.113.255", report.ipRange)
        assertEquals(91.5 to 8.5, report.traffic)
        assertTrue(report.location.contains("DB-IP: Tokyo"))
        assertTrue(report.location.contains("ipwho.is: Osaka"))
    }

    @Test fun missingOrInvalidScoresAndIpv6NeverAppearAsZeroRisk() {
        for (json in listOf(
            """{"ip":"192.0.2.1","score":-1,"scoreTier":"green"}""",
            """{"ip":"192.0.2.1","score":101}""",
            """{"ip":"192.0.2.1","score":0.5}""",
            """{"ip":"2001:db8::1","score":0}""",
            """{"ip":"192.0.2.1","trafficKnown":false,"botTraffic":0,"humanTraffic":0}""",
        )) {
            val report = parseExitIpReport(json)
            assertNull(report.score)
            assertEquals("unknown", report.tier)
            assertNull(report.traffic)
            assertTrue(report.timezone.isEmpty())
        }
    }

    @Test fun invalidResponsesAndServiceErrorsAreNotRenderedAsReports() {
        val error = runCatching { parseExitIpReport("""{"error":"Service disconnected"}""") }.exceptionOrNull()
        assertEquals("Service disconnected", error?.message)
        for (body in listOf("", "{}", """{"ip":"example.org"}""", """{"ip":"999.2.3.4"}""")) {
            assertTrue(runCatching { parseExitIpReport(body) }.isFailure)
        }
    }
}
