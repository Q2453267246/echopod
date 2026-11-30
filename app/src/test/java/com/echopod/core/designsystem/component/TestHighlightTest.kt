package com.echopod.core.designsystem.component

import junit.framework.TestCase.assertEquals
import org.junit.Test

class TestHighlightTest {

    @Test
    fun keywordRanges_findsAllOccurrences() {
        assertEquals(listOf(0..1, 5..6), keywordRanges("代码与咖啡代码", "代码"))
    }

}