package com.impuls.app.ai

import com.impuls.app.data.model.CardType
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/**
 * Fast 100% offline Russian brain-dump parser.
 * Splits a stream of thoughts into structured cards (type, title, checklist, tags, reminder).
 */
object LocalThoughtProcessor {

    private val splitRegex = Regex(
        pattern = """(?:\n+|;\s*|,\s*(?:а\s+ещ[её]|и\s+ещ[её]|ещ[её]\s+надо|кстати|также)(?=\s|,|$)|\.\s+(?=[А-ЯЁA-Z]))""",
        option = RegexOption.IGNORE_CASE,
    )

    private val fillerPrefixRegex = Regex(
        pattern = """^(?:блин|слушай|короче|кстати|а\s+ещ[её]|и\s+ещ[её]|ну|так|вот|о|эй)[,\s]+""",
        option = RegexOption.IGNORE_CASE,
    )

    private val ideaKeywords = listOf("идея", "идейка", "прикольно бы", "можно сделать", "концепт", "придумал", "фича", "проект")
    private val planKeywords = listOf("встреча", "записаться", "созвон", "врач", "стоматолог", "поездка", "пойти", "сходить", "билет")
    private val taskKeywords = listOf("купить", "надо", "нужно", "не забыть", "сделать", "забрать", "оплатить", "позвонить", "написать", "отправить", "починить", "убрать", "взять")

    private val checklistTriggerRegex = Regex(
        pattern = """(?:^|\s)(?:купить|взять|собрать|список|заказать)\s+(.+)""",
        option = RegexOption.IGNORE_CASE,
    )

    private val wednesdayRegex = Regex(
        pattern = """(?:^|\s)(?:в\s+)?сред[уыае](?=\s|$|[,.;!?])""",
        option = RegexOption.IGNORE_CASE,
    )

    private val tagRules: List<Pair<String, List<String>>> = listOf(
        "покупки" to listOf("купить", "заказать", "магазин", "корм", "молоко", "хлеб", "батарейк", "продукт"),
        "дом" to listOf("дом", "кот", "квартир", "уборк", "почин", "ламп", "кухн"),
        "здоровье" to listOf("врач", "стоматолог", "аптек", "таблет", "спорт", "зал", "анализ"),
        "проекты" to listOf("бот", "приложен", "код", "сайт", "фич", "дизайн", "проект"),
        "работа" to listOf("работ", "созвон", "митинг", "задач", "клиент", "отчет", "отчёт", "коллег"),
        "финансы" to listOf("оплат", "перевод", "счет", "счёт", "банк", "налог", "подписк"),
        "идеи" to listOf("идея", "идейк", "придумал", "концепт"),
    )

    fun parse(
        rawText: String,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): ThoughtParseResult {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) {
            return ThoughtParseResult(transcript = "", cards = emptyList())
        }

        val segments = splitRegex
            .split(cleaned)
            .map { stripFillers(it) }
            .filter { it.length >= 2 }

        val cards = (if (segments.isEmpty()) listOf(cleaned) else segments).map { segment ->
            parseSegment(segment, now)
        }

        return ThoughtParseResult(
            transcript = cleaned,
            cards = cards,
        )
    }

    private fun stripFillers(input: String): String {
        var result = input.trim().trimEnd('.', ',', ';')
        repeat(3) {
            result = fillerPrefixRegex.replace(result, "").trim()
        }
        return result.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    private fun parseSegment(segment: String, now: ZonedDateTime): ParsedThoughtCard {
        val lower = segment.lowercase()
        val remindAtMillis = extractReminderMillis(lower, now)
        val type = detectType(lower, remindAtMillis != null)
        val checklist = extractChecklist(segment)
        val tags = extractTags(lower)

        val title = if (segment.length <= 72) {
            segment
        } else {
            segment.take(72).substringBeforeLast(' ', segment.take(72)) + "…"
        }
        val body = if (segment.length > 72) segment else ""

        return ParsedThoughtCard(
            type = type,
            title = title,
            body = body,
            checklist = checklist,
            tags = tags,
            remindAtMillis = remindAtMillis,
        )
    }

    private fun detectType(lower: String, hasReminder: Boolean): CardType {
        if (ideaKeywords.any { lower.contains(it) }) return CardType.IDEA
        if (planKeywords.any { lower.contains(it) }) return CardType.PLAN
        if (taskKeywords.any { lower.contains(it) }) return CardType.TASK
        if (hasReminder) return CardType.PLAN
        return CardType.NOTE
    }

    private fun extractChecklist(segment: String): List<String> {
        val match = checklistTriggerRegex.find(segment) ?: return emptyList()
        val tail = match.groupValues[1].trim()
        val parts = tail
            .split(Regex("""\s*,\s*|\s+и\s+"""))
            .map { it.trim().trimEnd('.', ',', ';') }
            .filter { it.length in 2..45 }
            .map { it.replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase() else c.toString() } }
        return if (parts.size >= 2) parts.distinct() else emptyList()
    }

    private fun extractTags(lower: String): List<String> {
        return tagRules
            .filter { (_, keywords) -> keywords.any { kw -> lower.contains(kw) } }
            .map { it.first }
            .take(3)
    }

    private fun extractReminderMillis(lower: String, now: ZonedDateTime): Long? {
        // "через N минут / часов"
        Regex("""через\s+(\d+)\s*(?:мин|минут)""").find(lower)?.let { m ->
            val mins = m.groupValues[1].toLongOrNull() ?: return@let
            return now.plusMinutes(mins).toInstant().toEpochMilli()
        }
        Regex("""через\s+(\d+)?\s*час""").find(lower)?.let { m ->
            val hours = m.groupValues[1].toLongOrNull() ?: 1L
            return now.plusHours(hours).toInstant().toEpochMilli()
        }

        // Extract explicit time "в 15:30" or "в 15"
        val explicitTime = Regex("""(?:^|\s)в\s+(\d{1,2})(?::(\d{2}))?(?=\s|$|[,.;])""").find(lower)
        val explicitHour = explicitTime?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 23)
        val explicitMin = explicitTime?.groupValues?.get(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0

        val defaultHour = when {
            explicitHour != null -> explicitHour
            lower.contains("утр") -> 10
            lower.contains("днём") || lower.contains("днем") -> 14
            lower.contains("вечер") -> 19
            else -> 10
        }

        // Relative day
        val targetDate = when {
            lower.contains("послезавтра") -> now.plusDays(2)
            lower.contains("завтра") -> now.plusDays(1)
            lower.contains("сегодня") -> now
            lower.contains("понедельник") -> now.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            lower.contains("вторник") -> now.with(TemporalAdjusters.next(DayOfWeek.TUESDAY))
            wednesdayRegex.containsMatchIn(lower) -> now.with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY))
            lower.contains("четверг") -> now.with(TemporalAdjusters.next(DayOfWeek.THURSDAY))
            lower.contains("пятниц") -> now.with(TemporalAdjusters.next(DayOfWeek.FRIDAY))
            lower.contains("суббот") -> now.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
            lower.contains("воскресен") -> now.with(TemporalAdjusters.next(DayOfWeek.SUNDAY))
            explicitHour != null -> {
                val candidate = now.withHour(explicitHour).withMinute(explicitMin).withSecond(0).withNano(0)
                if (candidate.isAfter(now)) candidate else candidate.plusDays(1)
            }
            else -> return null
        }

        val resolved = targetDate
            .withHour(defaultHour)
            .withMinute(explicitMin)
            .withSecond(0)
            .withNano(0)

        return if (resolved.isAfter(now)) {
            resolved.toInstant().toEpochMilli()
        } else {
            resolved.plusDays(1).toInstant().toEpochMilli()
        }
    }
}
