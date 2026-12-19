package com.impuls.app.ai

import com.impuls.app.data.model.CardType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class LocalThoughtProcessorTest {

    @Test
    fun parse_splitsThoughtsExtractsChecklistTagsAndReminder() {
        val now = ZonedDateTime.parse("2026-12-19T11:00:00+07:00")
        val input = "Блин, надо завтра утром купить корм коту, молоко и батарейки, а ещё идея сделать телеграм бота для мемов"

        val result = LocalThoughtProcessor.parse(input, now)

        assertEquals(2, result.cards.size)

        val first = result.cards[0]
        assertEquals(CardType.TASK, first.type)
        assertEquals(listOf("Корм коту", "Молоко", "Батарейки"), first.checklist)
        assertTrue(first.tags.contains("покупки"))
        assertNotNull(first.remindAtMillis)

        val second = result.cards[1]
        assertEquals(CardType.IDEA, second.type)
        assertTrue(second.tags.contains("проекты") || second.tags.contains("идеи"))
    }
}
