package com.xiatree.agentguard

import com.xiatree.agentguard.engine.TokenBudgetAnalyzer
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class TokenBudgetAnalyzerTest {
    private val analyzer = TokenBudgetAnalyzer()
    @Test fun emptyAndWhitespace() { assertEquals(0, analyzer.estimate("").estimatedTokens); assertEquals(0, analyzer.estimate(" \n\t").estimatedTokens) }
    @Test fun cjkAndEnglishHaveDifferentWeights() {
        assertTrue(analyzer.estimate("测试中文语言").estimatedTokens > analyzer.estimate("abcdef").estimatedTokens)
        assertEquals(6, analyzer.estimate("测试中文语言").cjkCharacters)
    }
    @Test fun supplementaryCjkAndEmoji() {
        assertEquals(1, analyzer.estimate(String(Character.toChars(0x20000))).cjkCharacters)
        assertTrue(analyzer.estimate("😀").estimatedTokens > 0)
    }
    @Test fun codeMixedAndBudgets() {
        val e = analyzer.estimate("hello 世界\n```kotlin\nval x = 1\n```", 1)
        assertTrue(e.codeCharacters > 0); assertTrue(e.latinCharacters > 0); assertTrue(e.budgetExceeded)
        assertFalse(analyzer.estimate("hello", 100).budgetExceeded)
    }
    @Test fun duplicateParagraphsAndSize() {
        val paragraph = "Never commit credentials to source control. Always run tests before changing production."
        assertEquals(1, analyzer.estimate("$paragraph\n\n$paragraph").duplicateParagraphs)
        assertTrue(analyzer.estimate("word ".repeat(40_000)).oversized)
    }
    @Test fun invalidBudget() { assertThrows(IllegalArgumentException::class.java) { analyzer.estimate("x", 0) } }
}
