package com.sebxcode.vibely.server.repository

import kotlin.test.*

class EmbeddingTest {
    @Test fun dimensionsMustMatchTheIndex() {
        assertEquals(2, SearchEmbedding(listOf(0.5, 0.1),2).values.size)
        assertFailsWith<IllegalArgumentException> { SearchEmbedding(listOf(1.0),2) }
        assertFailsWith<IllegalArgumentException> { SearchEmbedding(List(2049) { 0.0 },2049) }
        assertFailsWith<IllegalArgumentException> { SearchEmbedding(listOf(Double.NaN),1) }
    }
}
