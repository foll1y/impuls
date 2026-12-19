package com.impuls.app.ai

import com.impuls.app.data.model.CardType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GeminiResponseParserTest {

    @Test
    fun parse_splitsMultipleCardsAndParsesIsoDate() {
        val raw = """
            ```json
            {
              "transcript": "Завтра купить корм коту и батарейки, а ещё идея сделать бота с мемами",
              "cards": [
                {
                  "type": "TASK",
                  "title": "Купить корм коту и батарейки",
                  "body": "",
                  "checklist": ["Корм коту", "Батарейки"],
                  "tags": ["#Покупки", "дом", "дом"],
                  "remindAtIso": "2026-12-20T10:00:00+07:00"
                },
                {
                  "type": "IDEA",
                  "title": "Телеграм-бот с мемами",
                  "body": "Скидывает мемы по расписанию",
                  "checklist": [],
                  "tags": ["проекты"],
                  "remindAtIso": null
                }
              ]
            }
            ```
        """.trimIndent()

        val result = GeminiResponseParser.parse(raw)

        assertEquals(2, result.cards.size)
        val first = result.cards[0]
        assertEquals(CardType.TASK, first.type)
        assertEquals("Купить корм коту и батарейки", first.title)
        assertEquals(listOf("Корм коту", "Батарейки"), first.checklist)
        assertEquals(listOf("покупки", "дом"), first.tags)
        assertNotNull(first.remindAtMillis)

        val second = result.cards[1]
        assertEquals(CardType.IDEA, second.type)
        assertNull(second.remindAtMillis)
    }

    @Test
    fun parse_fallsBackToNoteWhenCardsArrayIsEmpty() {
        val raw = """
            {
              "transcript": "Просто случайная мысль без структуры",
              "cards": []
            }
        """.trimIndent()

        val result = GeminiResponseParser.parse(raw)

        assertEquals(1, result.cards.size)
        assertEquals(CardType.NOTE, result.cards.first().type)
        assertEquals("Просто случайная мысль без структуры", result.cards.first().title)
    }
}
