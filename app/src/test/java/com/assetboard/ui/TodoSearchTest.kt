package com.assetboard.ui

import com.assetboard.data.ChecklistItem
import com.assetboard.data.Todo
import com.assetboard.data.TodoData
import com.assetboard.ui.todo.findTodos
import org.junit.Assert.assertEquals
import org.junit.Test

class TodoSearchTest {
    @Test fun searchesAcrossListsAndHistoryWithoutReturningDeletedRows() {
        val title = Todo(id = "title", title = "核对发票", createdAt = 1)
        val note = title.copy(id = "notes", title = "报销", notes = "附上发票")
        val check = title.copy(id = "check", title = "出差", createdAt = 2)
        val done = title.copy(id = "done", completedAt = 100)
        val deleted = title.copy(id = "deleted", deletedAt = 12)
        val data = TodoData(emptyList(), emptyList(), listOf(done, note, deleted, check, title),
            listOf(ChecklistItem("item", check.id, "补开发票")))
        val hits = findTodos(data, " 发票 ")
        assertEquals(listOf("title", "check", "notes", "done"), hits.map { it.todo.id })
        assertEquals("补开发票", hits[1].detail)
        assertEquals(emptyList<String>(), findTodos(data, "  ").map { it.todo.id })
    }
}
