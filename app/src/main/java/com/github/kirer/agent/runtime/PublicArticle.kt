package com.github.kirer.agent.runtime

import java.net.InetAddress
import java.net.URI
import org.jsoup.Jsoup

object PublicArticle {
    fun extract(html: String): String? {
        val doc = Jsoup.parse(html)
        if (doc.select("input[type=password],input[autocomplete=one-time-code],iframe[src*=captcha]").isNotEmpty()) return null
        doc.select("script,style,noscript,nav,aside,footer,form,dialog,svg,template,[hidden],[aria-hidden=true],[role=navigation]").remove()
        val body = doc.selectFirst("article") ?: doc.selectFirst("main, [role=main]") ?: doc.body()
        val lines = body.select("h1,h2,h3,h4,p,li,blockquote,pre,tr").map {
            if (it.tagName() == "tr") it.children().joinToString(" | ") { cell -> cell.text() } else it.text()
        }
        val text = WebPage.article(listOf(doc.title()) + lines) ?: WebPage.article(listOf(body.text()))
        return text?.takeUnless { it.contains("验证码") || it.contains("安全验证") }
    }

    fun load(link: String): String? {
        if (!WebPage.accepts(link)) return null
        return runCatching {
            val addresses = InetAddress.getAllByName(URI(link).host)
            if (addresses.isEmpty() || addresses.any {
                    it.isAnyLocalAddress || it.isLoopbackAddress || it.isLinkLocalAddress || it.isSiteLocalAddress ||
                        it.isMulticastAddress || (it.address.size == 16 && it.address[0].toInt() and 254 == 252)
                }) return null
            val response = Jsoup.connect(link).timeout(8000).maxBodySize(800000)
                .followRedirects(false).execute()
            if (response.statusCode() != 200 || response.contentType()?.startsWith("text/html", true) != true) return null
            extract(response.body())
        }.getOrNull()
    }
}
