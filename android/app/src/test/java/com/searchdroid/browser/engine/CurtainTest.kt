package com.searchdroid.browser.engine

import org.junit.Assert.assertTrue
import org.junit.Test

class CurtainTest {

    @Test
    fun buildsHideStylesheetAndAutofillJs() {
        val cssJs = Curtain.buildHideStylesheetJs(listOf(".cookie-banner", "#promo-modal"))
        assertTrue(cssJs.contains(".cookie-banner,#promo-modal"))
        assertTrue(cssJs.contains("display: none !important"))

        val fillJs = Curtain.buildAutofillJs("user@example.com", "p@ss\"word")
        assertTrue(fillJs.contains("user@example.com"))
        assertTrue(fillJs.contains("p@ss\\\"word"))
    }
}
