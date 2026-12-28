package com.example

import com.example.model.TaskItem
import com.example.model.TaskMerge
import com.example.util.NovaSyncMerger
import com.example.model.NovaTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskMergeTest {
    private val early = "2026-12-01T09:00:00Z"

    private fun task(id: String, status: String = "Planned", desc: String = "Task $id", priority: String = "High") =
        TaskItem(id, "2026-12-01", status, "Acme", "P1", "IC1", desc, "", priority, "", 0, early)

    private fun row(t: TaskItem, withId: Boolean = true) =
        TaskMerge.core(t) + if (withId) listOf(t.id, t.updatedAt) else listOf("", "")

    @Test
    fun editsFromBothDevicesAreCombined() {
        val base = task("a")
        val merged = TaskMerge.merge(listOf(row(base)), listOf(base.copy(status = "Done")), listOf(base.copy(priority = "Low")))
        assertEquals(listOf("Done" to "Low"), merged.map { it.status to it.priority })
    }

    @Test
    fun webEditIsKeptWhenThePhoneDidNotTouchTheTask() {
        val base = task("a")
        assertEquals("Done", TaskMerge.merge(listOf(row(base)), listOf(base.copy(status = "Done")), listOf(base)).single().status)
    }

    @Test
    fun deletionsAreHonouredUnlessTheOtherSideEditedTheTask() {
        val a = task("a")
        val b = task("b")
        val base = listOf(row(a), row(b))
        assertEquals(listOf("b"), TaskMerge.merge(base, listOf(b), listOf(a, b)).map { it.id })
        assertEquals(listOf("a"), TaskMerge.merge(base, listOf(a, b), listOf(a)).map { it.id })
        val edited = a.copy(status = "Done")
        assertEquals(setOf("a", "b"), TaskMerge.merge(base, listOf(b), listOf(edited, b)).map { it.id }.toSet())
    }

    @Test
    fun lookAlikeTasksWithoutIdsStaySeparate() {
        val remote = listOf(task("r1", desc = "First"), task("r2", desc = "Second"))
        val merged = TaskMerge.merge(emptyList(), remote, listOf(task("l1", desc = "Third")))
        assertEquals(setOf("First", "Second", "Third"), merged.map { it.description }.toSet())
    }

    @Test
    fun rowThatGotItsIdFromTheOtherAppIsNotDuplicated() {
        val phone = task("phone-id", desc = "Typed in the Sheet")
        val base = listOf(row(phone, withId = false))
        val web = phone.copy(id = "web-id", status = "Done")
        val merged = TaskMerge.merge(base, listOf(web), listOf(phone.copy(priority = "Low"))).single()
        assertEquals(listOf("web-id", "Done", "Low"), listOf(merged.id, merged.status, merged.priority))
    }

    @Test
    fun sheetChangedReadsRowsStoredByOlderVersions() {
        val t = task("a")
        val full = row(t)
        val legacy = "[[" + full.take(9).joinToString(",") { "\"$it\"" } + "]]"
        assertFalse(TaskMerge.sheetChanged(legacy, listOf(full)))
        assertTrue(TaskMerge.sheetChanged(legacy, listOf(row(t.copy(status = "Done")))))
        assertTrue(TaskMerge.sheetChanged("", listOf(full)))
        assertFalse(TaskMerge.sheetChanged("", emptyList()))
    }

    @Test
    fun onlyChangedTasksAreStamped() {
        val a = task("a")
        val b = task("b")
        val now = "2026-12-02T00:00:00Z"
        val out = TaskMerge.stampEdited(listOf(a, b), listOf(a.copy(status = "Done"), b.copy(sortOrder = 5), task("c")), now)
        assertEquals(listOf(now, early, now), out.map { it.updatedAt })
    }

    @Test
    fun emojiIsNotSplitAcrossSheetCells() {
        val text = "a".repeat(9) + "\uD83D\uDE00" + "b".repeat(12)
        val rows = NovaSyncMerger.encodeNovaTabsToSheetRows(listOf(NovaTab(id = "n", name = "Emoji", content = text)), early, 10).first
        assertTrue(rows.drop(1).none { it[2].last().isHighSurrogate() || it[2].length > 10 })
        assertEquals(text, NovaSyncMerger.decodeNovaSheetRows(rows.drop(1)).first.single().content)
    }
}
