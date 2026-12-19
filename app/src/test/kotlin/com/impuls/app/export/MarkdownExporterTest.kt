package com.impuls.app.export

import com.impuls.app.data.model.CardType
import com.impuls.app.data.model.ChecklistItem
import com.impuls.app.data.model.ImpulsCard
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownExporterTest {

    @Test
    fun formatCard_rendersChecklistTagsAndBody() {
        val card = ImpulsCard(
            id = 1,
            type = CardType.TASK,
            title = "Купить продукты",
            body = "Заехать после работы",
            checklist = listOf(
                ChecklistItem(id = "1", text = "Молоко", isDone = true),
                ChecklistItem(id = "2", text = "Корм коту", isDone = false),
            ),
            tags = listOf("дом", "покупки"),
        )

        val md = MarkdownExporter.formatCard(card)

        assertTrue(md.contains("## [Дело] Купить продукты"))
        assertTrue(md.contains("Заехать после работы"))
        assertTrue(md.contains("- [x] Молоко"))
        assertTrue(md.contains("- [ ] Корм коту"))
        assertTrue(md.contains("#дом #покупки"))
    }
}
