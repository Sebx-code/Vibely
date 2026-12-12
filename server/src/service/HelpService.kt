package org.example.tinder.server.service

import org.example.tinder.server.dto.HelpResponse
import org.example.tinder.server.dto.HelpSource


import java.text.Normalizer

/** Fixed, reviewed public documentation only. No user records enter the corpus. */
class HelpService(document: String, private val generate: (suspend (String, List<HelpSource>)->String)? = null) {
    private val sources=document.split(Regex("(?m)^# ")).filter {it.isNotBlank()}.mapIndexed {i,part ->
        HelpSource("help-${i+1}",part.substringBefore('\n').trim(),part.substringAfter('\n',"").trim())
    }
    private fun terms(text: String): Set<String> = Normalizer.normalize(text.lowercase(),Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"),"").split(Regex("[^a-z0-9]+"))
        .filter {it.length>2 && it !in setOf("les","des","une","pour","dans","avec","comment","mon","mes","est","que","qui","sur","pas","vous","votre")}.toSet()
    fun score(question: String): Int = sources.sumOf {source -> terms(question).count {it in terms(source.excerpt)}}
    fun retrieve(question: String): List<HelpSource> {
        val query=terms(question)
        return sources.map {source -> source to query.sumOf {term ->
            (if(term in terms(source.title)) 3 else 0)+(if(term in terms(source.excerpt)) 1 else 0)
        }}.filter {it.second>0}.sortedByDescending {it.second}.take(3).map {it.first}
    }
    suspend fun answer(question: String): HelpResponse {
        require(question.trim().length in 3..500) {"Posez une question de 3 à 500 caractères."}
        val found=retrieve(question)
        if(found.isEmpty()) return HelpResponse("Je n’ai pas trouvé de passage pertinent. Essayez une question sur les photos, les matchs, les messages ou la ville.",false,emptyList())
        val generator=generate ?: return HelpResponse("Voici les passages de l’aide qui correspondent à votre question.",false,found)
        return try {
            HelpResponse(generator(question,found),true,found)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { HelpResponse("Voici les passages de l’aide qui correspondent à votre question.",false,found) }
    }
}
