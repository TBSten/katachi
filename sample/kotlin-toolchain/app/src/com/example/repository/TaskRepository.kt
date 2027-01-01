package com.example.repository

import com.example.model.Task

class TaskRepository {
    fun load(): List<Task> = listOf(
        Task(title = "Describe the project with katachi", done = true),
        Task(title = "Run ./kotlin test", done = false),
    )
}
