package com.movir.tv.player

import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.net.URI

object AdShield {
    private val BLOCKED_HOSTS = setOf(
        "directyp.org",
        "asiafilm.org",
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "googletagmanager.com",
        "google-analytics.com",
        "popads.net",
        "popcash.net",
        "exoclick.com",
        "exosrv.com",
        "realsrv.com",
        "adsterra.com",
        "effectivegatecpm.com",
        "highperformanceformat.com",
        "hilltopads.net",
        "propellerads.com",
        "onclickalgo.com",
        "onclkds.com",
        "trafficjunky.net",
        "juicyads.com",
        "tsyndicate.com",
        "admaven.com",
        "mc.yandex.ru",
        "adnxs.com",
        "rubiconproject.com",
        "pubmatic.com",
        "criteo.com",
        "taboola.com",
        "outbrain.com",
        "bet365.com",
        "1xbet.com",
        "acscdn.com",
        "dtscout.com",
        "monetag.com",
        "a-ads.com",
        "pushame.com",
        "notifpush.com",
        "adskeeper.co.uk",
        "mgid.com",
        "bidgear.com",
        "onclickperformance.com",
        "adtng.com",
        "adsco.re",
        "betteradsystem.com",
        "profitablegatecpm.com",
        "highcpmgate.com",
        "histats.com",
        "whos.amung.us",
        "3lift.com",
        "casalemedia.com",
        "openx.net",
        "sharethrough.com",
        "smartadserver.com",
        "teads.tv",
        "yieldmo.com"
    )

    private val BLOCKED_KEYWORDS = listOf(
        "/popunder",
        "/popup",
        "popads",
        "adserver",
        "vast.xml",
        "vmap.xml",
        "preroll",
        "midroll",
        "disable-devtool",
        "/adunit",
        "pagead",
        "clicktrack"
    )

    private val AD_STREAM_SEGMENT_REGEX = Regex(
        """(^|[/_.-])(ads?|adserv|preroll|midroll|postroll|promo|sponsor|vast|vmap)([/_.-]|$)"""
    )

    private val PLAYER_BASE_HOSTS = setOf(
        "vidy.st",
        "www.vidy.st",
        "flaxmovies.xyz",
        "vidlink.pro",
        "embedmaster.link",
        "cinemaos.tech"
    )

    fun isBlockedRequest(url: String): Boolean {
        val lower = url.lowercase()
        val host = runCatching { URI(lower).host }.getOrNull() ?: return false

        if (BLOCKED_HOSTS.any { host == it || host.endsWith(".$it") }) {
            return true
        }
        if (BLOCKED_KEYWORDS.any { lower.contains(it) }) {
            return true
        }
        return false
    }

    fun isMediaStreamUrl(url: String): Boolean {
        val lower = url.lowercase()
        if (isBlockedRequest(lower)) return false
        val path = runCatching { URI(lower).path ?: "" }.getOrDefault("")
        val isHls = path.endsWith(".m3u8") || lower.contains(".m3u8?")
        return isHls && !AD_STREAM_SEGMENT_REGEX.containsMatchIn(path)
    }

    fun isSubtitleUrl(url: String): Boolean {
        val lower = url.lowercase()
        if (isBlockedRequest(lower)) return false
        val path = runCatching { URI(lower).path ?: "" }.getOrDefault("")
        return path.endsWith(".vtt") || lower.contains(".vtt?") ||
            path.endsWith(".srt") || lower.contains(".srt?")
    }

    fun inferSubtitleMimeType(url: String): String {
        val lower = url.lowercase()
        val path = runCatching { URI(lower).path ?: "" }.getOrDefault("")
        return if (path.endsWith(".srt") || lower.contains(".srt?")) {
            "application/x-subrip"
        } else {
            "text/vtt"
        }
    }

    fun isAllowedNavigation(targetUrl: String, activeHost: String?): Boolean {
        val uri = runCatching { URI(targetUrl.lowercase()) }.getOrNull() ?: return false
        val scheme = uri.scheme ?: return false
        if (scheme != "http" && scheme != "https") return false
        if (isBlockedRequest(targetUrl)) return false

        val host = uri.host ?: return false
        if (activeHost != null && (host == activeHost || host.endsWith(".$activeHost"))) {
            return true
        }
        return PLAYER_BASE_HOSTS.any { host == it || host.endsWith(".$it") }
    }

    fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            204,
            "No Content",
            emptyMap(),
            ByteArrayInputStream(ByteArray(0))
        )
    }

    const val ANTI_AD_JS = """
        (function() {
            try {
                window.open = function() { return null; };
                const isQrOrVerification = (el) => {
                    try {
                        if (el.querySelector('canvas, svg, img[src*="qr" i], img[alt*="qr" i], [class*="qr" i], [id*="qr" i]')) {
                            return true;
                        }
                        const txt = (el.innerText || '').toLowerCase();
                        if (txt.includes('qr') || txt.includes('scan') || txt.includes('verify') || txt.includes('verification')) {
                            return true;
                        }
                    } catch (e) {}
                    return false;
                };
                const killOverlays = () => {
                    const vw = window.innerWidth || 1280;
                    const vh = window.innerHeight || 720;
                    document.querySelectorAll('a[target="_blank"], iframe[src*="ads"], div[id*="ad"], div[class*="popup"], div[class*="overlay"]').forEach(el => {
                        if (isQrOrVerification(el) || el.querySelector('video')) return;
                        const style = window.getComputedStyle(el);
                        const z = parseInt(style.zIndex || '0', 10);
                        if (z > 9000) {
                            el.remove();
                        }
                    });
                    // Remove transparent full-screen click-hijack overlays with high z-index
                    document.querySelectorAll('div, span, a').forEach(el => {
                        if (el.querySelector('video') || el.tagName === 'VIDEO' || isQrOrVerification(el)) return;
                        const style = window.getComputedStyle(el);
                        if (style.position !== 'fixed' && style.position !== 'absolute') return;
                        const z = parseInt(style.zIndex || '0', 10);
                        if (z < 1000) return;
                        const rect = el.getBoundingClientRect();
                        const coversScreen = rect.width >= vw * 0.7 && rect.height >= vh * 0.7;
                        const isTransparent = style.opacity === '0' || style.backgroundColor === 'rgba(0, 0, 0, 0)' || style.backgroundColor === 'transparent';
                        const hasNoText = (el.innerText || '').trim().length === 0;
                        if (coversScreen && isTransparent && hasNoText) {
                            el.remove();
                        }
                    });
                };
                killOverlays();
                setInterval(killOverlays, 1200);
            } catch (e) {}
        })();
    """

    const val CHECK_PLAYER_STATUS_JS = """
        (function() {
            try {
                const bodyText = (document.body && document.body.innerText ? document.body.innerText : '').toLowerCase();
                const hasQrVisual = !!document.querySelector('canvas, svg, img[src*="qr" i], img[alt*="qr" i], [class*="qr" i], [id*="qr" i]');
                if (hasQrVisual && (bodyText.indexOf("qr") !== -1 || bodyText.indexOf("scan") !== -1 || bodyText.indexOf("verify") !== -1 || bodyText.indexOf("verification") !== -1)) {
                    return "QR_VERIFY";
                }
                if (bodyText.indexOf("confirm you're not a robot") !== -1 ||
                    bodyText.indexOf("verify you are human") !== -1) {
                    return "BOT_CHECK";
                }
                const videos = document.querySelectorAll('video');
                for (let i = 0; i < videos.length; i++) {
                    const v = videos[i];
                    if (!v.paused && v.readyState >= 2 && v.currentTime > 0) {
                        return "PLAYING";
                    }
                }
                return "IDLE";
            } catch (e) {
                return "IDLE";
            }
        })();
    """
}
