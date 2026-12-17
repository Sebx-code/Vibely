package com.sebxcode.vibely.server.integration

import com.sebxcode.vibely.server.dto.HelpSource

fun interface AnswerGenerator {
    suspend fun generate(question: String, sources: List<HelpSource>): String
}
