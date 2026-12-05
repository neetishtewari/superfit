package com.superfit.app.domain

import org.junit.Assert.assertTrue
import org.junit.Test

class CoachChatContextRulesTest {

    @Test
    fun chatRulesKeepTheShortWordLimit() {
        assertTrue(CoachChatContext.RULES.contains("at most 16 words"))
    }

    @Test
    fun chatRulesTurnDownOffTopicQuestionsButLeanToAnswering() {
        assertTrue(CoachChatContext.RULES.contains("reply with the line OFF_TOPIC on its own first"))
        assertTrue(CoachChatContext.RULES.contains("When you're unsure whether it's on topic, treat it as on topic and answer."))
    }

    @Test
    fun chatRulesReplyInTheUsersOwnLanguageAndMix() {
        assertTrue(CoachChatContext.RULES.contains("Reply in the language they wrote their last message in"))
        assertTrue(CoachChatContext.RULES.contains("never pure or formal Hindi"))
    }
}
