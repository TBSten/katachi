package com.example.service

import com.example.model.Task
import com.example.repository.TaskRepository

class TaskService(private val repository: TaskRepository) {
    fun openTasks(): List<Task> = repository.load().filterNot(Task::done)
}
