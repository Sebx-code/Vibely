package com.sebxcode.vibely.server.repository

/** Future Firestore vector adapter, scoped to candidate IDs authorized by discovery. */
fun interface ProfileVectorRepository {
    suspend fun nearest(embedding: SearchEmbedding, candidateIds: Set<String>, limit: Int): List<String>
}

class SearchEmbedding(values: List<Double>, indexDimensions: Int) {
    val values = values.toList()
    init {
        require(indexDimensions in 1..2048 && values.size == indexDimensions) { "Embedding and index dimensions must match." }
        require(values.all(Double::isFinite)) { "Embedding contains a non-finite value." }
    }
}
