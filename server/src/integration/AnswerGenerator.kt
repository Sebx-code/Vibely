package org.example.tinder.server.integration

import org.example.tinder.server.dto.HelpSource

fun interface AnswerGenerator {
    suspend fun generate(question: String, sources: List<HelpSource>): String
}
