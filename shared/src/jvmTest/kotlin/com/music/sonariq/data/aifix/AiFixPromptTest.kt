package com.music.sonariq.data.aifix

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * [AiFixPrompt]: the prompt is the contract the parser and validator
 * enforce, so it must name every tool, the exact JSON keys, and carry
 * the snapshot it was handed.
 */
class AiFixPromptTest {

    @Test
    fun promptContainsAllToolsKeysAndSnapshot() {
        val snapshot = "App version: 2.7.0-beta\nCrashes recorded: 1"
        val prompt = AiFixPrompt.systemPrompt(snapshot)

        for (tool in FixTools.ALL) {
            assertTrue(prompt.contains(tool), "prompt is missing tool $tool")
        }
        for (group in FixTools.SETTINGS_GROUPS) {
            assertTrue(prompt.contains(group), "prompt is missing settings group $group")
        }
        assertTrue(prompt.contains("\"diagnosis\""))
        assertTrue(prompt.contains("\"actions\""))
        assertTrue(prompt.contains("\"explanation\""))
        assertTrue(prompt.contains("\"tool\""))
        assertTrue(prompt.contains("\"args\""))
        assertTrue(prompt.contains(snapshot))
    }
}
