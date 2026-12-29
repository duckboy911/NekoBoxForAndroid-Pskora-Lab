package io.nekohasekai.sagernet.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExitIpReportTest {
    private fun report(json: String) = parseExitIpReport(json.toByteArray())

    @Test
    fun readsPublicFieldsWithoutInventingMissingValues() {
        val parsed = report("""{"ip":"192.0.2.3","fraudScore":0,"country":"Test","region":"A","city":"A",
            "asn":64496,"asOrganization":"Example","timezone":"Etc/UTC","isResidential":false,"isBroadcast":true}""")
        assertEquals(ExitIpReport("192.0.2.3", "Test · A", 0, false, true, "AS64496", "Example", "Etc/UTC"), parsed)
        val partial = report("""{"ip":"198.51.100.5","isResidential":null}""")
        assertNull(partial.score)
        assertNull(partial.residential)
        assertNull(partial.broadcast)
        assertNull(partial.asn)
    }

    @Test
    fun ipv6IsAlwaysUnscored() {
        val parsed = report("""{"ip":"2001:db8::42","fraudScore":0}""")
        assertTrue(parsed.ipv6)
        assertNull(parsed.score)
    }

    @Test
    fun rejectsMissingIpAndHostnamesWithoutDns() {
        for (body in listOf("{}", """{"ip":"example.invalid"}""", """{"ip":"192.0.2.300"}""")) {
            assertThrows(IllegalArgumentException::class.java) { report(body) }
        }
        assertNull(report("""{"ip":"203.0.113.7","fraudScore":-1}""").score)
    }
}
