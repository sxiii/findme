package com.findme.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [buildPoiMarkersJs] — the Leaflet marker script generator
 * that `MapView` embeds in its in-app WebView — and its escape layering.
 *
 * The generated script lives inside an HTML `<script>` block, so every
 * dynamic value must survive TWO encoding layers:
 *  1. the JS single-quoted string literal (escape `\\`, `'`, and — because the
 *     script block itself is HTML — `<`/`>` must become `\u003C`/`\u003E` so
 *     a POI name like `</script>` cannot terminate the block);
 *  2. the HTML inside the popup body (user data escaped with [escapeForHtml];
 *     the template's structural tags — `<strong>`, `<br/>`, `<a>` — must
 *     survive as real markup so Leaflet's `bindPopup(html)` renders them).
 */
class MapMarkersTest {

    private fun poi(
        name: String = "Café",
        category: String = "cafe",
        rating: Double? = null,
        reviewCount: Int? = null,
        osmUrl: String? = "https://www.openstreetmap.org/node/12345"
    ) = NearbyPoi(
        name = name,
        category = category,
        latitude = 48.8584,
        longitude = 2.2945,
        distanceMeters = 120.0,
        rating = rating,
        reviewCount = reviewCount,
        osmUrl = osmUrl
    )

    @Test
    fun markersJs_emptyList_producesNoScript() {
        assertEquals("", buildPoiMarkersJs(emptyList()))
    }

    @Test
    fun markersJs_popupKeepsStructuralTags() {
        // Regression (2026-12-30): the popup template was entity-escaped in
        // whole, so the browser rendered literal text like
        // "<strong>Café</strong><br/>cafe" instead of formatted HTML.
        val js = buildPoiMarkersJs(listOf(poi()))
        val popupHtml = decodePopupJs(js)
        assertTrue("popup must contain a real <strong> tag: $popupHtml", popupHtml.contains("<strong>Café</strong>"))
        assertTrue("popup must contain real <br/> line breaks: $popupHtml", popupHtml.contains("<br/>"))
        assertTrue("popup must contain a real OSM source link: $popupHtml", popupHtml.contains("<a href="))
    }

    @Test
    fun markersJs_ampersandInName_escapesHtmlButNotStructuralTags() {
        val js = buildPoiMarkersJs(listOf(poi(name = "O'Brien & Sons")))
        val popupHtml = decodePopupJs(js)
        assertTrue("ampersand must be entity-escaped: $popupHtml", popupHtml.contains("O'Brien &amp; Sons"))
        assertTrue("escaped name must sit inside the structural tags: $popupHtml",
            popupHtml.startsWith("<strong>O'Brien &amp; Sons</strong>"))
    }

    @Test
    fun markersJs_scriptClosingTagInName_cannotTerminateGeneratedScript() {
        // A POI named `</script>` must not break out of the inline <script>
        // block the WebView executes (JS is enabled).
        val js = buildPoiMarkersJs(listOf(poi(name = "</script><script>alert(1)</script>")))
        assertFalse("raw </script> must not appear in the generated marker JS: $js", js.contains("</script>"))
        val title = decodeJsStringLiteral(titleFromMarkerJs(js))
        assertEquals("</script><script>alert(1)</script>", title)
    }

    @Test
    fun markersJs_titleAttributeShowsPlainTextNoEntities() {
        // The marker tooltip must NOT contain HTML entities — it only passes
        // through the JS-string layer, so `A & B` decodes back to itself.
        val js = buildPoiMarkersJs(listOf(poi(name = "A & B")))
        val title = decodeJsStringLiteral(titleFromMarkerJs(js))
        assertEquals("A & B", title)
    }

    @Test
    fun markersJs_ratingAndOsmLink_renderedInPopup() {
        val js = buildPoiMarkersJs(listOf(poi(rating = 4.5, reviewCount = 12)))
        val popupHtml = decodePopupJs(js)
        assertTrue(popupHtml.contains("★ 4.5 (12)"))
        assertTrue(popupHtml.contains("https://www.openstreetmap.org/node/12345"))
    }

    @Test
    fun markersJs_htmlInjectionInName_staysText() {
        val js = buildPoiMarkersJs(listOf(poi(name = "<img src=x onerror=alert(1)>")))
        val popupHtml = decodePopupJs(js)
        // The raw markup must be entity-escaped in the popup HTML…
        assertTrue("img tag must be entity-escaped: $popupHtml", popupHtml.contains("&lt;img src=x onerror=alert(1)&gt;"))
        // …and the generated script must not contain a raw <img (no script-breakout,
        // no accidental tag execution).
        assertFalse(js.contains("<img"))
    }

    // --- decode helpers: mirror what the JS engine + browser actually do ---

    /** Extracts the `bindPopup('...')` argument and decodes the JS literal. */
    private fun decodePopupJs(js: String): String {
        val marker = ".bindPopup('"
        val start = js.indexOf(marker) + marker.length
        val end = js.lastIndexOf("');")
        assertTrue("no bindPopup literal found: $js", start > 0 && end > start)
        return decodeJsStringLiteral(js.substring(start, end))
    }

    /** Extracts the `title: '...'` argument of the generated marker call. */
    private fun titleFromMarkerJs(js: String): String {
        val marker = "title: '"
        val start = js.indexOf(marker) + marker.length
        val end = js.indexOf("' })", start)
        assertTrue("no title literal found: $js", start > 0 && end > start)
        return js.substring(start, end)
    }

    /** Minimal decoder for the JS single-quoted literals this generator emits. */
    private fun decodeJsStringLiteral(body: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < body.length) {
            val c = body[i]
            if (c == '\\' && i + 1 < body.length) {
                val nxt = body[i + 1]
                when (nxt) {
                    '\\' -> sb.append('\\')
                    '\'' -> sb.append('\'')
                    '"' -> sb.append('"')
                    'u' -> {
                        // \uXXXX — the < / > hardening escapes
                        val hex = body.substring(i + 2, i + 6)
                        sb.append(hex.toInt(16).toChar())
                        i += 4
                    }
                    else -> sb.append("\u0000") // unexpected escape — flag as decode failure
                }
                i += 2
            } else {
                sb.append(c)
                i += 1
            }
        }
        val decoded = sb.toString()
        assertFalse("undecodable sequence present in: $body", decoded.contains("\u0000"))
        return decoded
    }
}
