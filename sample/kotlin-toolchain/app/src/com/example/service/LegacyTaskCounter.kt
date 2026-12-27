package com.example.service

import com.example.repository.TaskRepository

// Not `*Service.kt`: a violation that was here before katachi, held back by katachi-baseline.json.
class LegacyTaskCounter(private val repository: TaskRepository) {
    fun count(): Int = repository.load().size
}
