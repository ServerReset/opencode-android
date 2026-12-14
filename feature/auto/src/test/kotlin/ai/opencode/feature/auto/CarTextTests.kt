package ai.opencode.feature.auto

import org.junit.Assert.assertEquals
import org.junit.Test

class CarTextTests {
    @Test
    fun emphasisAndInlineCodeGo() {
        assertEquals("Run the tests now.", carPlainText("Run **the** `tests` _now_."))
    }

    @Test
    fun linksKeepTheirText() {
        assertEquals("See the docs.", carPlainText("See [the docs](https://example.com)."))
        assertEquals("A picture.", carPlainText("A ![picture](https://example.com/a.png)."))
    }

    @Test
    fun headingsBulletsAndNumbersGo() {
        assertEquals("Title First item Second item Third item", carPlainText("# Title\n- First item\n* Second item\n1. Third item"))
    }

    @Test
    fun codeFencesKeepTheCodeOnOneLine() {
        assertEquals("Before val x = 1 After", carPlainText("Before\n```kotlin\nval x = 1\n```\nAfter"))
    }

    @Test
    fun whitespaceCollapses() {
        assertEquals("one two three", carPlainText("one\n\ntwo   three  "))
    }

    @Test
    fun underscoresInsideWordsStay() {
        assertEquals("server_key stays", carPlainText("server_key stays"))
    }
}
