// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.privilege.StoppedRule.Answer
import org.junit.Assert.assertEquals
import org.junit.Test

class StoppedRuleTest {
    private val app = "jp.naver.line.android"

    @Test fun appsThatTheSystemStoppedAreCleared() {
        val rule = StoppedRule()
        assertEquals(Answer.NOTHING, rule.decide(app, isStopped = false, hasRun = false, inSettings = false, now = 0))
        assertEquals(Answer.CLEAR, rule.decide(app, isStopped = true, hasRun = false, inSettings = false, now = 0))
    }

    @Test fun whatTheUserStoppedStaysSoUntilItIsOpened() {
        val rule = StoppedRule()
        assertEquals(Answer.LEFT_TO_USER, rule.decide(app, isStopped = true, hasRun = true, inSettings = true, now = 0))
        assertEquals(Answer.NOTHING, rule.decide(app, isStopped = true, hasRun = false, inSettings = false, now = 1))
        // Also after the background part was started anew.
        assertEquals(Answer.NOTHING, StoppedRule(rule.byUser).decide(app, isStopped = true, hasRun = false, inSettings = false, now = 1))
        assertEquals(Answer.NOTHING, rule.decide(app, isStopped = false, hasRun = false, inSettings = false, now = 2))
        assertEquals(Answer.CLEAR, rule.decide(app, isStopped = true, hasRun = false, inSettings = false, now = 3))
    }

    @Test fun aSystemThatInsistsWinsForAnHour() {
        val rule = StoppedRule()
        repeat(StoppedRule.MAX_PER_HOUR) { assertEquals(Answer.CLEAR, rule.decide(app, isStopped = true, hasRun = false, inSettings = false, now = it.toLong())) }
        assertEquals(Answer.TOO_OFTEN, rule.decide(app, isStopped = true, hasRun = false, inSettings = false, now = 100))
        assertEquals(Answer.CLEAR, rule.decide(app, isStopped = true, hasRun = false, inSettings = false, now = StoppedRule.HOUR_MS))
    }

    @Test fun anAppThatWasOpenedAgainIsNoLongerLeftToTheUser() {
        val rule = StoppedRule()
        assertEquals(Answer.LEFT_TO_USER, rule.decide(app, isStopped = true, hasRun = true, inSettings = true, now = 0))
        // Its second process ends a moment later.
        assertEquals(Answer.LEFT_TO_USER, rule.decide(app, isStopped = true, hasRun = true, inSettings = true, now = 1))
        // Opened and then stopped by the system, without anybody having looked in between.
        assertEquals(Answer.CLEAR, rule.decide(app, isStopped = true, hasRun = true, inSettings = false, now = 2))
    }

    @Test fun anAppThatIsChosenAgainStartsAnew() {
        val rule = StoppedRule(setOf(app))
        rule.keepOnly(emptySet())
        assertEquals(Answer.CLEAR, rule.decide(app, isStopped = true, hasRun = false, inSettings = false, now = 0))
    }
}
