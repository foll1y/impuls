package com.impuls.app.export

import android.content.Intent
import android.provider.CalendarContract
import com.impuls.app.data.model.ImpulsCard
import java.time.ZonedDateTime

object CalendarHelper {

    fun createInsertEventIntent(card: ImpulsCard): Intent {
        val beginMillis = card.remindAtMillis ?: ZonedDateTime.now()
            .plusHours(1)
            .withMinute(0)
            .withSecond(0)
            .withNano(0)
            .toInstant()
            .toEpochMilli()

        val endMillis = beginMillis + 60L * 60L * 1_000L

        val description = buildString {
            if (card.body.isNotBlank()) {
                appendLine(card.body.trim())
            }
            if (card.checklist.isNotEmpty()) {
                if (isNotEmpty()) appendLine()
                card.checklist.forEach { item ->
                    val mark = if (item.isDone) "[x]" else "[ ]"
                    appendLine("$mark ${item.text}")
                }
            }
            if (card.tags.isNotEmpty()) {
                if (isNotEmpty()) appendLine()
                append(card.tags.joinToString(" ") { "#$it" })
            }
        }.trim()

        return Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, card.title)
            if (description.isNotEmpty()) {
                putExtra(CalendarContract.Events.DESCRIPTION, description)
            }
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
        }
    }
}
