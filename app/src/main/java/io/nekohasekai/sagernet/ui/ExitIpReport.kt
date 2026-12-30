package io.nekohasekai.sagernet.ui

import com.google.common.net.InetAddresses
import org.json.JSONObject

/** The alpha.12 service returns a normalized, multi-source report, not raw IPPure JSON. */
internal data class ExitIpReport(
    val ip: String,
    val location: String,
    val score: Int?,
    val tier: String,
    val attribute: String,
    val source: String,
    val asn: String,
    val organization: String,
    val asDomain: String,
    val ipRange: String,
    val traffic: Pair<Double, Double>?,
    val timezone: String,
)

internal fun parseExitIpReport(json: String): ExitIpReport {
    val value = JSONObject(json)
    value.optString("error").takeIf { it.isNotBlank() }?.let { error(it) }
    val ip = value.optString("ip").trim()
    require(InetAddresses.isInetAddress(ip)) { "Invalid exit IP" }
    val score = value.optString("score").toIntOrNull()?.takeIf { ':' !in ip && it in 0..100 }
    val locations = value.optJSONArray("locations")
    val location = buildList {
        if (locations != null) for (index in 0 until locations.length()) {
            val place = locations.optJSONObject(index) ?: continue
            val detail = listOf("country", "region", "city").map { place.optString(it).trim() }
                .filter { it.isNotEmpty() }.distinct().joinToString(" · ")
            if (detail.isEmpty()) continue
            val flag = countryFlag(place.optString("countryCode"))
            add("$flag " + listOf(place.optString("provider"), detail).filter { it.isNotBlank() }.joinToString(": "))
        }
    }.joinToString("\n")
    // The service joins the AS number and organization with one space.
    val asn = value.optString("asn").trim()
    val range = listOf(value.optString("ipRangeStart"), value.optString("ipRangeEnd"))
        .filter { it.isNotBlank() }.joinToString(" – ")
    val traffic = if (value.optBoolean("trafficKnown")) {
        val human = value.optDouble("humanTraffic")
        val bot = value.optDouble("botTraffic")
        if (human in 0.0..100.0 && bot in 0.0..100.0) human to bot else null
    } else null
    return ExitIpReport(
        ip = ip, location = location, score = score,
        tier = if (score == null) "unknown" else value.optString("scoreTier", "unknown"),
        attribute = value.optString("ipAttribute"), source = value.optString("ipSource"),
        asn = asn.substringBefore(' '), organization = asn.substringAfter(' ', "").trim(),
        asDomain = value.optString("asDomain"), ipRange = range, traffic = traffic,
        timezone = value.optString("timezone"),
    )
}
