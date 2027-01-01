package com.example

import com.example.repository.TaskRepository
import com.example.service.TaskService

fun main() {
    val service = TaskService(TaskRepository())
    for (task in service.openTasks()) println("- ${task.title}")
}
