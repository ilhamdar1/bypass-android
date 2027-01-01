package com.bypass.app

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import android.util.Base64
import kotlin.math.max
import kotlin.math.roundToInt

data class ResolveResult(
    val success: Boolean,
    val url: String? = null,
    val via: String = "",
    val error: String? = null,
    val webFallback: Boolean = false,
)

object Resolver {
    const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    val IGNORE_HOSTS = listOf(
        "doubleclick.net", "googlesyndication.com", "google-analytics.com",
        "googletagmanager.com", "adnxs.com", "criteo.com", "taboola.com",
        "outbrain.com", "propellerads.com", "adsterra.com", "exoclick.com",
        "juicyads.com", "hilltopads.net", "monetag.com", "popunder.net",
        "revcontent.com", "mgid.com", "trafficjunky.com", "galaksion.com",
        "a-ads.com", "pushame.com", "tamilserut.cfd", "taboolanews.com",
        "gstatic.com", "googleapis.com", "cloudflare.com", "jsdelivr.net",
        "bootstrapcdn.com", "fontawesome.com", "wordpress.org",
    )

    val SOCIAL = listOf(
        "facebook.com", "twitter.com", "x.com", "instagram.com", "t.me",
        "telegram.me", "wa.me", "whatsapp.com", "youtube.com",
        "linkedin.com", "pinterest.com", "pinterest.co.uk", "tiktok.com", "reddit.com",
    )

    val JUNK_HOSTS = listOf("safelinku.com", "linkpays.in", "sfl.gl")
    val LOOTLABS_HOSTS = listOf("loot-link.com", "lootlabs.gg")
    val SUB2UNLOCK_HOSTS = listOf("sub2unlock.io")
    val SUBTOUNLOCK_HOSTS = listOf("subtounlock.com")
    val GATED_HOSTS = listOf("rank1st.in")
    val KHADDAVI_HOSTS = listOf("sfl.gl", "khaddavi.net")
    val GENERIC_HOSTS = JUNK_HOSTS + LOOTLABS_HOSTS + SUB2UNLOCK_HOSTS +
        SUBTOUNLOCK_HOSTS + GATED_HOSTS + KHADDAVI_HOSTS + listOf(
        "sub4unlock.com", "sub4unlock.pro", "shorte.be", "work.ink",
        "linkvertise.net", "safelinku.net", "safelinku.org",
    )

    init {
        CookieHandler.setDefault(CookieManager(null, CookiePolicy.ACCEPT_ALL))
    }

    val LINKVERTISE_HOSTS = listOf(
        "linkvertise.com", "linkvertise.net", "link-center.net",
        "link-target.net", "link-to.net", "link-hub.net",
        "direct-link.net", "up-to-down.net",
    )

    val PLAIN_SKIP_HOSTS = listOf("linkpays.in", "sfl.gl", "khaddavi.net") +
        GATED_HOSTS + SUB2UNLOCK_HOSTS

    val GATE_HOSTS = GENERIC_HOSTS + LINKVERTISE_HOSTS

    fun isGateHost(host: String): Boolean = hostIn(host, GATE_HOSTS)

    const val LV_GQL = "https://publisher.linkvertise.com/graphql"

    const val LV_GET_Q = """query getContent(${'$'}identifier: PublicLinkIdentificationInput!, ${'$'}task_args: TaskArgument) {
  getContent(input: ${'$'}identifier, task_args: ${'$'}task_args) {
    ... on ContentAccessTaskSet { __typename tasks { __typename id
      ... on WaitTask { __typename id remainingWaitingTime status adsTotal }
      ... on AdTask { __typename id status payloadBag { taboola { session_id } } ads { completion_token } adIndex adsTotal }
      ... on PremiumTask { __typename status id }
    } }
    ... on DetailPageTargetData { type url paste __typename }
    __typename
  }
}"""

    const val LV_MUT_Q = """mutation completeTask(${'$'}identifier: PublicLinkIdentificationInput!, ${'$'}task_id: String!, ${'$'}task_args: TaskArgument) {
  completeTask(input: ${'$'}identifier, task_id: ${'$'}task_id, task_args: ${'$'}task_args) {
    id ... on AdTask { __typename id status } ... on PremiumTask { __typename status id }
    ... on WaitTask { __typename id status remainingWaitingTime adsTotal } __typename
  }
}"""

    private val OPEN_RE = Regex("""window\.open\(\s*['"](https?://[^'"]+)['"]""")
    private val DEST_RE = Regex("""var\s+destUrl\s*=\s*"([^"]+)"""")
    private val JS_DEST_RES = listOf(
        Regex("""location(?:\.href)?\s*(?:=|\.replace\(|\.assign\()\s*["'](https?://[^"']+)["']"""),
        OPEN_RE,
        Regex("""(?:var|let|const)\s+\w*(?:url|link|dest|target|redirect)\w*\s*=\s*["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE),
        Regex("""<meta[^>]+http-equiv=["']?refresh["']?[^>]*content=["'][^"']*url=([^"'>\s]+)""", RegexOption.IGNORE_CASE),
    )
    private val ATB_RE = Regex("""atob\(\s*["']([A-Za-z0-9+/=]{16,})["']\s*\)""")
    private val FORM_RE = Regex("""<form[^>]*action=["']([^"']+)["'][^>]*>(.*?)</form>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val INPUT_RE = Regex("""<input[^>]*name=["']([^"']+)["'][^>]*value=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val LP_RE = Regex("""https?://linkpays\.in/[^"'\s<>]+""", RegexOption.IGNORE_CASE)
    private val ANCHOR_RE = Regex("""<a[^>]*>""", RegexOption.IGNORE_CASE)
    private val HREF_RE = Regex("""href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val GOOGLE_HOST_RE = Regex("""(^|\.)google\.[a-z]{2,3}(\.[a-z]{2})?$""")
    private val RTG_RE = Regex("""name=["']rtg["']""", RegexOption.IGNORE_CASE)
    private val SLUG_RE = Regex("""(?:newwpsafelink|slug)=([A-Za-z0-9_-]+)""")
    private val SFL_PREFIX_RE = Regex("""^https?://sfl\.gl/""")
    private val LP_SKIP_HOSTS = listOf(
        "linkpays.in", "mblink.in", "recaptcha.net", "google.com", "gstatic.com",
        "googleapis.com", "cloudflare.com", "fontawesome.com",
    )

    private data class Resp(val code: Int, val body: String, val location: String?)

    fun hostOf(url: String): String = try {
        Uri.parse(url).host?.lowercase()?.trimEnd('.') ?: ""
    } catch (_: Exception) {
        ""
    }

    fun hostIn(host: String, domains: List<String>): Boolean {
        val h = host.lowercase().trimEnd('.')
        return domains.any { h == it || h.endsWith(".$it") }
    }

    private fun readLimited(input: InputStream, limit: Int = 2_000_000): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            val take = minOf(n, limit - total)
            if (take > 0) out.write(buf, 0, take)
            total += n
            if (total >= limit) break
        }
        return out.toString("UTF-8")
    }

    private fun fetch(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
        timeoutMs: Int = 15_000,
    ): Resp {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.instanceFollowRedirects = false
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.setRequestProperty("User-Agent", UA)
            for ((k, v) in headers) conn.setRequestProperty(k, v)
            if (body != null) {
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            val loc = conn.getHeaderField("Location")
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = try {
                stream?.use { readLimited(it) } ?: ""
            } catch (_: Exception) {
                ""
            }
            return Resp(code, text, loc)
        } finally {
            conn.disconnect()
        }
    }

    private fun getText(
        url: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 15_000,
    ): String {
        var cur = url
        for (i in 0 until 6) {
            val r = fetch(cur, "GET", headers, timeoutMs = timeoutMs)
            if (r.code in 300..399 && !r.location.isNullOrBlank()) {
                cur = URL(URL(cur), r.location).toString()
                continue
            }
            if (r.code !in 200..299) throw RuntimeException("HTTP ${r.code}")
            return r.body
        }
        throw RuntimeException("terlalu banyak redirect")
    }

    private fun follow(url: String, maxHops: Int = 10, timeoutMs: Int = 10_000): String? {
        var cur = url
        for (i in 0 until maxHops) {
            val r = fetch(cur, "GET", timeoutMs = timeoutMs)
            if (r.code in 300..399 && !r.location.isNullOrBlank()) {
                val next = URL(URL(cur), r.location).toString()
                if (next == cur) return cur
                if (!next.startsWith("http://") && !next.startsWith("https://")) return null
                cur = next
                continue
            }
            if (r.code in 200..299) return cur
            return null
        }
        return null
    }

    private fun unwrapOne(url: String): String? {
        val p = Uri.parse(url)
        val h = hostOf(url)
        val keys = when {
            hostIn(h, listOf("youtube.com", "youtu.be")) ->
                listOf("q", "u", "url", "redir_url")
            GOOGLE_HOST_RE.containsMatchIn(h) &&
                p.path?.startsWith("/url") == true -> listOf("q", "url")
            else -> return null
        }
        for (k in keys) {
            val v = p.getQueryParameter(k)
            if (v != null && (v.startsWith("http://") || v.startsWith("https://"))) return v
        }
        return null
    }

    fun normalize(raw: String): String {
        var url = raw.trim().trim('"', '\'', '<', '>', '[', ']', '(', ')')
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://$url"
        }
        val h = hostOf(url)
        if (h.isEmpty() || !h.contains(".")) throw IllegalArgumentException("URL tidak valid")
        repeat(3) {
            val n = unwrapOne(url)
            if (n != null) url = n
        }
        return url
    }

    fun unwrapRedirector(url: String): String {
        return try {
            val p = Uri.parse(url)
            if (!GOOGLE_HOST_RE.containsMatchIn(hostOf(url)) || p.path?.startsWith("/url") != true) {
                return url
            }
            val t = p.getQueryParameter("url") ?: p.getQueryParameter("q")
            if (t != null && (t.startsWith("http://") || t.startsWith("https://")) &&
                hostOf(t).isNotEmpty()
            ) t else url
        } catch (_: Exception) {
            url
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("cache", Context.MODE_PRIVATE)

    private fun cacheGet(ctx: Context, url: String): String? =
        prefs(ctx).getString("url:$url", null)

    private fun cachePut(ctx: Context, url: String, target: String) {
        prefs(ctx).edit().putString("url:$url", target).apply()
    }

    fun saveResult(ctx: Context, raw: String, target: String) {
        try {
            if (target.startsWith("http://") || target.startsWith("https://")) {
                cachePut(ctx, normalize(raw), target)
            }
        } catch (_: Exception) {
        }
    }

    private fun lvCacheGet(ctx: Context, key: String): String? =
        prefs(ctx).getString("lv:$key", null)

    private fun lvCachePut(ctx: Context, key: String, target: String) {
        prefs(ctx).edit().putString("lv:$key", target).apply()
    }

    fun resolve(ctx: Context, raw: String): ResolveResult {
        val url = try {
            normalize(raw)
        } catch (e: Exception) {
            return ResolveResult(false, error = e.message ?: "URL tidak valid")
        }
        cacheGet(ctx, url)?.let { return ResolveResult(true, it, "cache") }
        val res = try {
            resolveUncached(ctx, url)
        } catch (e: Exception) {
            ResolveResult(false, error = e.message ?: e.javaClass.simpleName)
        }
        if (res.success && !res.webFallback && res.url != null) cachePut(ctx, url, res.url)
        return res
    }

    private fun resolveUncached(ctx: Context, url: String): ResolveResult {
        val host = hostOf(url)

        if (hostIn(host, listOf("sub4unlock.com", "sub4unlock.pro"))) {
            val final = try {
                sub4unlock(url)
            } catch (_: Exception) {
                null
            }
            if (final != null) return ResolveResult(true, final, "sub4unlock")
        }

        if (hostIn(host, LINKVERTISE_HOSTS)) {
            val final = linkvertise(ctx, url)
            val fh = hostOf(final)
            if (!final.startsWith("http://") && !final.startsWith("https://") || fh.isEmpty()) {
                return ResolveResult(false, error = "linkvertise: target tidak valid")
            }
            return ResolveResult(true, final, "linkvertise")
        }

        if (hostIn(host, SUBTOUNLOCK_HOSTS)) {
            val dest = subtounlockTarget(url)
            val res = resolve(ctx, dest)
            return res.copy(via = "subtounlock")
        }

        if (hostIn(host, SUB2UNLOCK_HOSTS)) {
            val target = try {
                sub2unlockTarget(url)
            } catch (_: Exception) {
                null
            }
            if (target != null) return ResolveResult(true, target, "sub2unlock")
        }

        if (hostIn(host, listOf("linkpays.in"))) {
            val target = try {
                linkpaysTarget(url)
            } catch (_: Exception) {
                null
            }
            if (target != null) return ResolveResult(true, target, "linkpays")
        }

        if (hostIn(host, KHADDAVI_HOSTS)) {
            val target = try {
                khaddaviTarget(url)
            } catch (_: Exception) {
                null
            }
            if (target != null) return ResolveResult(true, target, "khaddavi")
        }

        if (hostIn(host, GATED_HOSTS)) {
            val target = try {
                rank1stTarget(url)
            } catch (_: Exception) {
                null
            }
            if (target != null) return ResolveResult(true, target, "wpsafelink")
        }

        if (hostIn(host, GENERIC_HOSTS) || url.contains("oplink=")) {
            val target = try {
                genericResolve(url)
            } catch (_: Exception) {
                null
            }
            if (target != null) return ResolveResult(true, target, "auto")
        }

        val redirect = httpRedirect(url)
        if (redirect != null) return ResolveResult(true, redirect, "redirect")

        return ResolveResult(
            false,
            via = "webview",
            webFallback = true,
            error = "Perlu buka halaman di WebView",
        )
    }

    private fun cleanText(s: String): String = s
        .replace("\\/", "/")
        .replace("&amp;", "&")
        .replace("\\u0026", "&")
        .replace("\\u003D", "=")
        .replace("\\u002F", "/")

    private fun goodDest(candidate: String, fromHost: String): String? {
        var t = cleanText(candidate).trim()
        if (!t.startsWith("http://") && !t.startsWith("https://")) return null
        t = unwrapRedirector(t)
        val h = hostOf(t)
        if (h.isEmpty() || h == fromHost) return null
        if (hostIn(h, IGNORE_HOSTS)) return null
        if (hostIn(h, SOCIAL + JUNK_HOSTS + LOOTLABS_HOSTS + SUB2UNLOCK_HOSTS + SUBTOUNLOCK_HOSTS + GATED_HOSTS + KHADDAVI_HOSTS)) return null
        return t
    }

    private fun getLinkHref(html: String, base: String): String? {
        for (m in ANCHOR_RE.findAll(cleanText(html))) {
            val tag = m.value
            if (!tag.contains("get-link", ignoreCase = true)) continue
            val href = HREF_RE.find(tag)?.groupValues?.get(1) ?: continue
            if (href.isBlank() || href.startsWith("#") || href.startsWith("javascript:", true)) continue
            return try {
                URL(URL(base), href).toString()
            } catch (_: Exception) {
                href
            }
        }
        return null
    }

    // sub2unlock: short link 307s to an ad/landing page (via google.com/url or JS)
    // where the real target is the a.get-link[href] button.
    private fun sub2unlockTarget(url: String): String? {
        var cur = url
        val seen = HashSet<String>()
        for (hop in 0 until 12) {
            if (!seen.add(cur)) return null
            val fromHost = hostOf(cur)
            val r = fetch(cur, headers = mapOf("Referer" to "https://$fromHost/", "Accept-Language" to "en-US,en;q=0.9"))
            if (r.code in 300..399 && !r.location.isNullOrBlank()) {
                cur = try {
                    URL(URL(cur), r.location).toString()
                } catch (_: Exception) {
                    return null
                }
                cur = unwrapRedirector(cur)
                continue
            }
            if (r.code !in 200..299) return null
            getLinkHref(r.body, cur)?.let { href -> goodDest(href, fromHost)?.let { return it } }
            val nxt = extractDestinations(r.body, cur).firstOrNull { cand ->
                val h = hostOf(cand)
                h.isNotEmpty() && h != fromHost &&
                    !hostIn(h, IGNORE_HOSTS + SOCIAL + JUNK_HOSTS + LOOTLABS_HOSTS)
            } ?: return null
            cur = nxt
        }
        return null
    }

    private fun extractDestinations(html: String, base: String): List<String> {
        val text = cleanText(html)
        val out = ArrayList<String>()
        for (re in JS_DEST_RES) {
            for (m in re.findAll(text)) {
                val raw = m.groupValues[1]
                val abs = try {
                    URL(URL(base), raw).toString()
                } catch (_: Exception) {
                    raw
                }
                out.add(abs)
            }
        }
        for (m in ANCHOR_RE.findAll(text)) {
            val tag = m.value
            if (!tag.contains("get-link", ignoreCase = true)) continue
            HREF_RE.find(tag)?.let {
                val abs = try {
                    URL(URL(base), it.groupValues[1]).toString()
                } catch (_: Exception) {
                    it.groupValues[1]
                }
                out.add(0, abs)
            }
        }
        for (m in ATB_RE.findAll(text)) {
            try {
                val dec = String(Base64.decode(m.groupValues[1], Base64.DEFAULT), Charsets.UTF_8).trim()
                if (dec.startsWith("http://") || dec.startsWith("https://")) out.add(dec)
            } catch (_: Exception) {
            }
        }
        out.addAll(0, LP_RE.findAll(text).map { it.value }.toList())
        return out
    }

    private fun genericResolve(url: String): String? {
        var cur = url
        var redirectCandidate: String? = null
        val seen = HashSet<String>()
        for (hop in 0 until 8) {
            if (!seen.add(cur)) return redirectCandidate
            val fromHost = hostOf(cur)
            val ref = "${Uri.parse(cur).scheme}://$fromHost/"
            val r = fetch(cur, headers = mapOf("Referer" to ref, "Accept-Language" to "en-US,en;q=0.9"))
            if (r.code in 300..399 && !r.location.isNullOrBlank()) {
                val loc0 = try {
                    URL(URL(cur), r.location).toString()
                } catch (_: Exception) {
                    return redirectCandidate
                }
                val loc = unwrapRedirector(loc0)
                goodDest(loc, fromHost)?.let { redirectCandidate = it }
                cur = loc
                continue
            }
            if (r.code !in 200..299) return redirectCandidate
            // Unlock button on gate/landing pages (sub2unlock-style overlays)
            getLinkHref(r.body, cur)?.let { href ->
                goodDest(href, fromHost)?.let { return it }
            }
            // RTG hidden-form chain (wpsafelink family)
            if (RTG_RE.containsMatchIn(r.body)) {
                val nxt = postRtgChain(cur, r.body) ?: return redirectCandidate
                LP_RE.find(nxt)?.value?.let { lp ->
                    return linkpaysTarget(lp) ?: goodDest(lp, fromHost)
                }
                cur = nxt
                continue
            }
            for (cand in extractDestinations(r.body, cur)) {
                goodDest(cand, fromHost)?.let { return it }
                if (hostIn(hostOf(cand), listOf("linkpays.in"))) {
                    linkpaysTarget(cand)?.let { return it }
                }
            }
            return redirectCandidate
        }
        return redirectCandidate
    }

    private fun postRtgChain(base: String, html0: String): String? {
        var baseUrl = base
        var html = html0
        for (i in 0 until 8) {
            val m = FORM_RE.findAll(html).firstOrNull {
                it.value.contains("name=\"rtg\"", true) || it.value.contains("name='rtg'", true)
            } ?: return html
            val action = try {
                URL(URL(baseUrl), m.groupValues[1]).toString()
            } catch (_: Exception) {
                return null
            }
            val fields = INPUT_RE.findAll(m.groupValues[2]).map {
                it.groupValues[1] to it.groupValues[2]
            }.toList()
            if (fields.isEmpty()) return null
            val body = fields.joinToString("&") { (k, v) ->
                URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
            }.toByteArray(Charsets.UTF_8)
            val r = fetch(
                action, "POST",
                mapOf(
                    "Content-Type" to "application/x-www-form-urlencoded",
                    "Referer" to baseUrl,
                ),
                body,
            )
            if (r.code !in 200..299) return null
            html = r.body
            baseUrl = action
            if (!RTG_RE.containsMatchIn(html)) return html
        }
        return html
    }

    private fun postForm(base: String, fields: List<Pair<String, String>>): String {
        val body = fields.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
        }.toByteArray(Charsets.UTF_8)
        val r = fetch(
            base, "POST",
            mapOf(
                "Content-Type" to "application/x-www-form-urlencoded",
                "Referer" to base,
                "Accept-Language" to "en-US,en;q=0.9",
            ),
            body,
        )
        if (r.code !in 200..299) throw RuntimeException("HTTP ${r.code}")
        return r.body
    }

    private data class Follow(val code: Int, val url: String, val body: String)

    private fun followFetch(
        url: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 20_000,
    ): Follow {
        var cur = url
        for (i in 0 until 8) {
            val r = fetch(cur, "GET", headers, timeoutMs = timeoutMs)
            if (r.code in 300..399 && !r.location.isNullOrBlank()) {
                val nxt = try {
                    URL(URL(cur), r.location).toString()
                } catch (_: Exception) {
                    return Follow(r.code, cur, "")
                }
                if (nxt == cur) return Follow(r.code, cur, r.body)
                cur = nxt
                continue
            }
            return Follow(r.code, cur, r.body)
        }
        return Follow(0, cur, "")
    }

    private fun cookieValue(uri: String, name: String): String? {
        val cm = CookieHandler.getDefault() as? CookieManager ?: return null
        val c = cm.cookieStore.get(URI(uri)).firstOrNull { it.name == name } ?: return null
        return Uri.decode(c.value)
    }

    private fun postJson(path: String, json: JSONObject, referer: String): JSONObject {
        val uri = "https://app.khaddavi.net"
        val r = fetch(
            uri + path, "POST",
            mapOf(
                "Content-Type" to "application/json",
                "Accept" to "application/json",
                "X-Requested-With" to "XMLHttpRequest",
                "X-XSRF-TOKEN" to (cookieValue(uri, "XSRF-TOKEN") ?: ""),
                "Origin" to uri,
                "Referer" to referer,
            ),
            json.toString().toByteArray(Charsets.UTF_8),
            timeoutMs = 20_000,
        )
        return try {
            JSONObject(r.body)
        } catch (_: Exception) {
            throw RuntimeException("khaddavi $path: HTTP ${r.code}")
        }
    }

    private fun khaddaviTarget(url: String): String? {
        var page = url
        val h = hostOf(url)
        val referer0 = "https://khaddavi.net/"
        if (hostIn(h, listOf("sfl.gl"))) {
            val code = Uri.parse(url).path?.trim('/')?.split('/')?.firstOrNull() ?: return null
            if (code.isEmpty()) return null
            page = "https://khaddavi.net/$code"
        }
        val lang = mapOf("Referer" to referer0, "Accept-Language" to "en-US,en;q=0.9")
        val pageResp = followFetch(page, lang)
        if (pageResp.code !in 200..299) return null
        var body = pageResp.body
        var base = pageResp.url
        // Wait page: form action + hidden fields (ray_id, alias) -> article
        val form = FORM_RE.find(body)
        if (form != null) {
            val action = try {
                URL(URL(base), cleanText(form.groupValues[1])).toString()
            } catch (_: Exception) {
                return null
            }
            val fields = INPUT_RE.findAll(form.groupValues[2]).map {
                it.groupValues[1] to it.groupValues[2]
            }.toList()
            if (fields.isNotEmpty() && hostIn(hostOf(action), listOf("khaddavi.net"))) {
                val q = fields.joinToString("&") {
                    URLEncoder.encode(it.first, "UTF-8") + "=" + URLEncoder.encode(it.second, "UTF-8")
                }
                val f = followFetch("$action?$q", mapOf("Referer" to base, "Accept-Language" to "en-US,en;q=0.9"))
                if (f.code !in 200..299) return null
                base = f.url
                body = f.body
            }
        }
        // Article page: API verify -> target article -> go -> ready/go -> final location
        postJson("/api/session", JSONObject().put("_token", ""), base)
        val verify = postJson("/api/verify", JSONObject().put("_a", 0), base)
        val target = verify.optString("target", "")
        if (target.isEmpty()) return null
        val targetUrl = URL(URL("https://app.khaddavi.net"), target).toString()
        val art = followFetch(targetUrl, mapOf("Referer" to base, "Accept-Language" to "en-US,en;q=0.9"))
        if (art.code !in 200..299) return null
        val go = postJson(
            "/api/go",
            JSONObject().put("key", 123).put("size", "1366.768").put("ado", JSONObject.NULL),
            base,
        )
        var rurl = go.optString("url", "")
        if (rurl.isEmpty()) return null
        rurl = URL(URL(base), cleanText(rurl)).toString()
        val rh = hostOf(rurl)
        if (hostIn(rh, listOf("sfl.gl"))) {
            rurl = rurl.replaceFirst(SFL_PREFIX_RE, "https://khaddavi.net/")
        }
        val ready = followFetch(rurl, mapOf("Referer" to referer0, "Accept-Language" to "en-US,en;q=0.9"))
        if (ready.code !in 200..299) return null
        for (cand in extractDestinations(ready.body, ready.url)) {
            goodDest(cand, hostOf(ready.url))?.let { return it }
        }
        return null
    }

    private fun rank1stTarget(url: String): String? {
        val p = Uri.parse(url)
        var slug = p.getQueryParameter("oplink").orEmpty()
        if (slug.isEmpty()) {
            val m = SLUG_RE.find(url)
            if (m != null) slug = m.groupValues[1]
        }
        if (slug.isEmpty()) return null
        val html0 = postForm(url, listOf("newwpsafelink" to slug))
        val html = postRtgChain(url, html0) ?: return null
        val lp = LP_RE.find(html)?.value ?: return null
        return linkpaysTarget(lp.replace("&amp;", "&"))
    }

    private fun httpRedirect(url: String): String? {
        val p = Uri.parse(url)
        val host = hostOf(url)
        if (hostIn(host, PLAIN_SKIP_HOSTS) || url.contains("oplink=")) return null
        val raw = try {
            follow(url)
        } catch (_: Exception) {
            null
        } ?: return null
        val final = unwrapRedirector(raw)
        if (final.split("#")[0] == url.split("#")[0]) return null
        if (!final.startsWith("http://") && !final.startsWith("https://")) return null
        val fh = hostOf(final)
        if (fh.isEmpty() || fh == host) return null
        if (hostIn(fh, IGNORE_HOSTS + SOCIAL + JUNK_HOSTS + LOOTLABS_HOSTS)) return null
        if (p.scheme != "http" && p.scheme != "https") return null
        return final
    }

    private fun linkpaysTarget(url: String): String? {
        val html = getText(
            url,
            mapOf(
                "Referer" to "https://rank1st.in/",
                "Accept-Language" to "en-US,en;q=0.9",
            ),
        )
        val text = html.replace("\\/", "/").replace("&amp;", "&")
        for (re in JS_DEST_RES) {
            for (m in re.findAll(text)) {
                val t = m.groupValues[1]
                val h = hostOf(t)
                if (h.isEmpty() || hostIn(h, LP_SKIP_HOSTS) || hostIn(h, IGNORE_HOSTS)) continue
                if (t.startsWith("http://") || t.startsWith("https://")) return t
            }
        }
        return null
    }

    private fun jsSlice(html: String, fn: String, size: Int = 900): String {
        val idx = html.indexOf("function $fn")
        if (idx < 0) return ""
        return html.substring(idx, minOf(html.length, idx + size))
    }

    private fun sub4unlock(url: String): String {
        var cur = url
        repeat(4) {
            val html = getText(cur)
            OPEN_RE.find(jsSlice(html, "fun2"))?.let { m ->
                val target = m.groupValues[1]
                if (!hostIn(hostOf(target), listOf("sub4unlock.com", "sub4unlock.pro", "shorte.be"))) {
                    return target
                }
            }
            val urls = OPEN_RE.findAll(jsSlice(html, "fun9")).map { it.groupValues[1] }.toList()
            val curNetloc = Uri.parse(cur).authority?.lowercase() ?: ""
            val nxt = urls.firstOrNull { Uri.parse(it).authority?.lowercase() == curNetloc }
                ?: urls.firstOrNull()
                ?: throw RuntimeException("sub4unlock: URL tujuan tidak ditemukan di $cur")
            cur = nxt
        }
        throw RuntimeException("sub4unlock: terlalu banyak hop")
    }

    private fun subtounlockTarget(url: String): String {
        val body = getText(url, mapOf("Accept-Language" to "en-US,en;q=0.9"))
        val m = DEST_RE.find(body)
            ?: throw RuntimeException("subtounlock: destUrl tidak ditemukan di halaman")
        val dest = m.groupValues[1].replace("\\/", "/")
        val h = hostOf(dest)
        if ((!dest.startsWith("http://") && !dest.startsWith("https://")) || h.isEmpty()) {
            throw RuntimeException("subtounlock: destUrl tidak valid")
        }
        if (hostIn(h, SUBTOUNLOCK_HOSTS)) {
            throw RuntimeException("subtounlock: destUrl mengarah ke subtounlock lagi")
        }
        return dest
    }

    private fun lvIds(url: String): Pair<String, String>? {
        val segs = Uri.parse(url).path?.split("/")?.filter { it.isNotEmpty() } ?: emptyList()
        if (segs.size >= 3 && segs[0] == "access" && segs[1].all { it.isDigit() }) {
            return segs[1] to segs[2]
        }
        if (segs.size >= 2 && segs[0].all { it.isDigit() }) {
            return segs[0] to segs[1]
        }
        return null
    }

    private fun lvActionId(): String {
        val r = UUID.randomUUID().toString().replace("-", "")
        return r.take(8) + "-" + UUID.randomUUID().toString() + r.takeLast(8)
    }

    private fun lvArgs(acc: String, session: String): JSONObject {
        val taboola = JSONObject()
            .put("user_id", "fallbackUserId")
            .put("consent_string", "")
            .put("url", acc)
            .put("external_referrer", "")
            .put("session_id", session)
        return JSONObject()
            .put("action_id", lvActionId())
            .put("additional_data", JSONObject().put("taboola", taboola))
    }

    private fun lvGql(op: String, query: String, variables: JSONObject, referer: String): JSONObject {
        val payload = JSONObject()
            .put("operationName", op)
            .put("variables", variables)
            .put("query", query)
            .toString()
        val r = fetch(
            "$LV_GQL?name=$op",
            "POST",
            mapOf(
                "Content-Type" to "application/json",
                "Origin" to "https://linkvertise.com",
                "Referer" to referer,
            ),
            payload.toByteArray(Charsets.UTF_8),
        )
        return try {
            JSONObject(r.body)
        } catch (_: Exception) {
            throw RuntimeException("linkvertise GQL HTTP ${r.code}")
        }
    }

    private fun linkvertise(ctx: Context, url: String): String {
        val ids = lvIds(url)
            ?: throw RuntimeException("Format link linkvertise tidak dikenali (butuh /<user_id>/<kode>)")
        val (uid, slug) = ids
        val key = "$uid/$slug"
        lvCacheGet(ctx, key)?.let { return it }

        val ident = JSONObject().put(
            "userIdAndUrl",
            JSONObject().put("url", slug).put("user_id", uid),
        )
        val acc = "https://linkvertise.com/access/$uid/$slug"
        var session = ""
        var lastErr = ""
        for (i in 0 until 12) {
            val getVars = JSONObject()
                .put("identifier", ident)
                .put("task_args", lvArgs(acc, session))
            val j = lvGql("getContent", LV_GET_Q, getVars, acc)
            j.optJSONArray("errors")?.let { errs ->
                if (errs.length() > 0) {
                    val e0 = errs.opt(0)
                    lastErr = if (e0 is JSONObject) e0.optString("message", e0.toString()) else e0.toString()
                }
            }
            val c = j.optJSONObject("data")?.optJSONObject("getContent") ?: break
            val final = (if (c.isNull("url")) "" else c.optString("url"))
                .ifBlank { if (c.isNull("paste")) "" else c.optString("paste") }
            if (final.isNotBlank()) {
                lvCachePut(ctx, key, final)
                return final
            }
            val tasks = c.optJSONArray("tasks")
            var task: JSONObject? = null
            if (tasks != null) {
                for (k in 0 until tasks.length()) {
                    val t = tasks.optJSONObject(k) ?: continue
                    val tn = t.optString("__typename")
                    if (tn == "WaitTask" || tn == "AdTask") {
                        task = t
                        break
                    }
                }
            }
            task ?: break
            val sid = task.optJSONObject("payloadBag")
                ?.optJSONObject("taboola")
                ?.optString("session_id")
            if (!sid.isNullOrBlank()) session = sid
            val args = lvArgs(acc, session)
            val tn = task.optString("__typename")
            if (tn == "AdTask") {
                val ads = task.optJSONArray("ads")
                if (ads == null || ads.length() == 0) continue
                val idx = task.optInt("adIndex", 0)
                val ad = ads.optJSONObject(if (idx < ads.length()) idx else 0) ?: continue
                args.put("completion_token", ad.optString("completion_token"))
            }
            val mutVars = JSONObject()
                .put("identifier", ident)
                .put("task_id", task.optString("id"))
                .put("task_args", args)
            val m = lvGql("completeTask", LV_MUT_Q, mutVars, acc)
            val merr = m.optJSONArray("errors")
            val mt = m.optJSONObject("data")?.optJSONObject("completeTask")
            if ((merr != null && merr.length() > 0) || mt == null) {
                lastErr = (if (merr != null && merr.length() > 0) merr.toString() else m.toString()).take(200)
                if (tn == "AdTask") break
                continue
            }
            if (tn == "WaitTask" && mt.optString("status") != "DONE") {
                var wait = mt.optLong("remainingWaitingTime", 0L)
                if (wait <= 0) wait = task.optLong("remainingWaitingTime", 0L)
                if (wait > 0) {
                    throw RuntimeException(
                        "linkvertise: kena rate limit IP, coba lagi ~${max(1, (wait / 60.0).roundToInt())} menit lagi",
                    )
                }
            }
        }
        throw RuntimeException("linkvertise: " + lastErr.ifBlank { "target tidak muncul" })
    }
}
