package com.tapforge.app.data

import java.net.URI

/** Analyzes scanned URLs for security risks and strips common tracking query parameters. */
object UrlSafety {
    private val TRACKING_PARAMS = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
        "fbclid", "gclid", "dclid", "msclkid", "mc_cid", "mc_eid", "igshid", "si", "ref_src",
    )

    data class Report(
        val original: String,
        val cleaned: String,
        val strippedCount: Int,
        val host: String,
        val warnings: List<String>,
    )

    fun inspect(rawUrl: String): Report {
        val warnings = mutableListOf<String>()
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull()
        val scheme = uri?.scheme?.lowercase().orEmpty()
        val host = uri?.host.orEmpty()

        if (scheme == "http") warnings += "Unencrypted HTTP link"
        if (host.startsWith("xn--") || host.contains(".xn--")) warnings += "Punycode/IDN domain detected"
        if (Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$").matches(host)) warnings += "Direct IP address instead of domain"
        if (uri?.userInfo != null) warnings += "URL contains embedded credentials (@)"

        val query = uri?.rawQuery
        if (query.isNullOrBlank()) {
            return Report(rawUrl, rawUrl, 0, host, warnings)
        }
        val parts = query.split('&')
        val kept = mutableListOf<String>()
        var stripped = 0
        for (p in parts) {
            val key = p.substringBefore('=').lowercase()
            if (key in TRACKING_PARAMS) stripped++ else kept += p
        }
        val cleaned = if (stripped > 0) {
            val base = rawUrl.substringBefore('?')
            val frag = if ('#' in rawUrl) "#" + rawUrl.substringAfter('#') else ""
            if (kept.isEmpty()) "$base$frag" else "$base?${kept.joinToString("&")}$frag"
        } else {
            rawUrl
        }
        return Report(rawUrl, cleaned, stripped, host, warnings)
    }
}
