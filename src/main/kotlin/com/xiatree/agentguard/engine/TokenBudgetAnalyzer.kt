package com.xiatree.agentguard.engine

import com.xiatree.agentguard.model.TokenEstimate
import kotlin.math.ceil

/** Deterministic multilingual heuristic; no provider tokenizer can be exact without its model vocabulary. */
class TokenBudgetAnalyzer {
    fun estimate(text: String, budget: Int = 32_000): TokenEstimate {
        require(budget > 0)
        var cjk = 0; var latin = 0; var code = 0; var other = 0; var inCode = false
        for (line in text.lineSequence()) {
            if (line.trimStart().startsWith("```") || line.trimStart().startsWith("~~~")) { inCode = !inCode; code += 3; continue }
            val points = line.codePoints().toArray()
            for (cp in points) {
                if (Character.isWhitespace(cp)) continue
                val script = Character.UnicodeScript.of(cp)
                if (script in setOf(Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL)) cjk++
                else if (inCode || line.startsWith("    ")) code++
                else if (cp < 128 && Character.isLetterOrDigit(cp)) latin++
                else other++
            }
        }
        val tokens = ceil(cjk * 1.5 + latin / 3.8 + code / 2.8 + other * 0.8).toInt()
        val paragraphs = text.split(Regex("\\n\\s*\\n")).map { it.trim().replace(Regex("\\s+"), " ").lowercase() }.filter { it.length >= 40 }
        val duplicates = paragraphs.size - paragraphs.toSet().size
        return TokenEstimate(tokens, cjk, latin, code, duplicates, tokens > 16_000 || text.length > 100_000, tokens > budget)
    }
}
