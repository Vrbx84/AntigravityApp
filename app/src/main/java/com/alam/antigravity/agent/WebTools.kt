package com.alam.antigravity.agent

import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Lightweight web search (DuckDuckGo Lite) & URL reader (r.jina.ai / direct)
 * with <tool_data> prompt-injection delimiters.
 */
class WebTools(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    fun webSearch(query: String): String {
        val clean = query.trim()
        if (clean.isEmpty()) return "Empty search query."
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val req = Request.Builder()
            .url("https://lite.duckduckgo.com/lite/?q=$encoded")
            .header("User-Agent", "Mozilla/5.0 (Android) AntigravityBYOK/1.0")
            .get()
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return "Search HTTP ${resp.code}"
                val html = resp.body?.string().orEmpty()
                val linkRegex = Regex("<a[^>]*class='result-link'[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>", RegexOption.IGNORE_CASE)
                val snippetRegex = Regex("<td class='result-snippet'>(.*?)</td>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                val links = linkRegex.findAll(html).toList()
                val snippets = snippetRegex.findAll(html).toList()
                if (links.isEmpty()) return "No search results parsed."
                val body = buildString {
                    links.take(6).forEachIndexed { idx, m ->
                        val href = m.groupValues[1]
                        val title = stripTags(m.groupValues[2])
                        val snip = snippets.getOrNull(idx)?.groupValues?.get(1)?.let(::stripTags).orEmpty()
                        appendLine("${idx + 1}. $title")
                        appendLine("   $href")
                        if (snip.isNotBlank()) appendLine("   $snip")
                    }
                }.trim()
                "<tool_data>\n$body\n</tool_data>"
            }
        }.getOrElse { "Search error: ${it.message ?: "network failure"}" }
    }

    fun fetchUrl(rawUrl: String, allowlistCsv: String = "", denylistCsv: String = ""): String {
        val url = rawUrl.trim()
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            return "Invalid URL: must start with http:// or https://"
        }
        val host = runCatching { java.net.URI(url).host.orEmpty().lowercase() }.getOrDefault("")
        val denied = denylistCsv.split(',').map { it.trim().lowercase() }.filter { it.isNotBlank() }
        if (denied.any { host.contains(it) }) {
            return "Blocked by Browser denylist rule: $host"
        }
        val allowed = allowlistCsv.split(',').map { it.trim().lowercase() }.filter { it.isNotBlank() }
        if (allowed.isNotEmpty() && allowed.none { host.contains(it) }) {
            return "Blocked by Browser allowlist rule: $host"
        }

        val target = if (url.startsWith("https://")) "https://r.jina.ai/$url" else url
        val req = Request.Builder()
            .url(target)
            .header("User-Agent", "Mozilla/5.0 (Android) AntigravityBYOK/1.0")
            .get()
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return "Fetch HTTP ${resp.code}"
                val text = resp.body?.string().orEmpty().take(5000)
                "<tool_data>\n$text\n</tool_data>"
            }
        }.getOrElse { "Fetch error: ${it.message ?: "network failure"}" }
    }

    private fun stripTags(html: String): String = html
        .replace(Regex("<[^>]+>"), " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}
