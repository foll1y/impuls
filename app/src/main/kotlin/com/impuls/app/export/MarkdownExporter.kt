package com.impuls.app.export

import com.impuls.app.data.model.ImpulsCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object MarkdownExporter {
    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault())

    fun formatCard(card: ImpulsCard): String = buildString {
        appendLine("## [${card.type.labelRu}] ${card.title}")
        if (card.body.isNotBlank()) {
            appendLine()
            appendLine(card.body.trim())
        }
        if (card.checklist.isNotEmpty()) {
            appendLine()
            card.checklist.forEach { item ->
                val mark = if (item.isDone) "x" else " "
                appendLine("- [$mark] ${item.text}")
            }
        }
        if (card.remindAtMillis != null) {
            appendLine()
            appendLine("⏰ Напоминание: ${dateFormatter.format(Instant.ofEpochMilli(card.remindAtMillis))}")
        }
        if (card.tags.isNotEmpty()) {
            appendLine()
            appendLine(card.tags.joinToString(" ") { "#$it" })
        }
    }.trim()

    fun formatAll(cards: List<ImpulsCard>): String {
        if (cards.isEmpty()) return "# Impuls\n\nКарточек пока нет."
        return buildString {
            appendLine("# Экспорт Impuls (${cards.size})")
            appendLine()
            cards.forEachIndexed { index, card ->
                append(formatCard(card))
                if (index < cards.lastIndex) {
                    appendLine()
                    appendLine()
                    appendLine("---")
                    appendLine()
                }
            }
        }.trim()
    }
}
