package com.impuls.app.ai

import com.impuls.app.data.model.CardType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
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

    @Test
    fun parse_recognizesYoLettersInTimeAndTags() {
        val now = ZonedDateTime.parse("2026-12-19T10:00:00+07:00")

        val reportResult = LocalThoughtProcessor.parse("Завтра днём отправить отчёт", now)
        val reportCard = reportResult.cards.single()
        assertTrue(reportCard.tags.contains("работа"))
        assertNotNull(reportCard.remindAtMillis)
        val reportTime = Instant.ofEpochMilli(reportCard.remindAtMillis!!)
            .atZone(ZoneId.of("Asia/Krasnoyarsk"))
        assertEquals(14, reportTime.hour)

        val billResult = LocalThoughtProcessor.parse("Оплатить счёт за интернет", now)
        assertTrue(billResult.cards.single().tags.contains("финансы"))
    }

    @Test
    fun parse_doesNotTriggerWednesdayOnSimilarSubstrings() {
        val now = ZonedDateTime.parse("2026-12-19T11:00:00+07:00")

        val dishSoap = LocalThoughtProcessor.parse("Купить средство для посуды", now)
        assertNull(dishSoap.cards.single().remindAtMillis)

        val mediumSize = LocalThoughtProcessor.parse("Нужен средний размер куртки", now)
        assertNull(mediumSize.cards.single().remindAtMillis)

        val amongOther = LocalThoughtProcessor.parse("Среди прочего проверить почту", now)
        assertNull(amongOther.cards.single().remindAtMillis)
    }

    @Test
    fun parse_recognizesActualWednesday() {
        val now = ZonedDateTime.parse("2026-12-19T11:00:00+07:00")
        val result = LocalThoughtProcessor.parse("В среду позвонить врачу", now)
        val card = result.cards.single()
        assertNotNull(card.remindAtMillis)
        val date = Instant.ofEpochMilli(card.remindAtMillis!!).atZone(now.zone)
        assertEquals(DayOfWeek.WEDNESDAY, date.dayOfWeek)
    }
}
