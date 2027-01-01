package com.example.service

import com.example.repository.TaskRepository
import kotlin.test.Test
import kotlin.test.assertEquals

class TaskServiceTest {
    @Test
    fun `open tasks leave out the ones that are done`() {
        val titles = TaskService(TaskRepository()).openTasks().map { it.title }
        assertEquals(listOf("Run ./kotlin test"), titles)
    }
}
