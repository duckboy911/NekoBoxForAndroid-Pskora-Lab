package io.nekohasekai.sagernet.ui

import com.google.common.net.InetAddresses
import com.google.gson.JsonParser

internal data class ExitIpReport(
    val ip: String,
    val location: String,
    val score: Int?,
    val residential: Boolean?,
    val broadcast: Boolean?,
    val asn: String?,
    val organization: String?,
    val timezone: String?,
) {
    val ipv6 get() = ':' in ip
}

internal fun parseExitIpReport(body: ByteArray): ExitIpReport {
    val json = JsonParser.parseString(body.decodeToString()).asJsonObject
    fun field(key: String) = json[key]?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
    fun text(key: String) = field(key)?.takeIf { it.isString }?.asString?.trim()?.takeIf { it.isNotEmpty() }
    fun flag(key: String) = field(key)?.takeIf { it.isBoolean }?.asBoolean
    val ip = requireNotNull(text("ip"))
    require(InetAddresses.isInetAddress(ip))
    val score = field("fraudScore")?.asString?.toIntOrNull()?.takeIf { ':' !in ip && it in 0..100 }
    val asn = field("asn")?.asString?.removePrefix("AS")?.toLongOrNull()?.takeIf { it in 1..4294967295L }
    return ExitIpReport(
        ip,
        listOfNotNull(text("country"), text("region"), text("city")).distinct().joinToString(" · "),
        score, flag("isResidential"), flag("isBroadcast"), asn?.let { "AS$it" },
        text("asOrganization"), text("timezone"),
    )
}
