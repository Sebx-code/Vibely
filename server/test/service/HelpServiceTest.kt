package com.sebxcode.vibely.server.service

import kotlin.test.*
import kotlinx.coroutines.runBlocking
import com.sebxcode.vibely.server.service.HelpService

class HelpServiceTest {
    private val corpus="# Ville\nChoisissez une ville puis Enregistrer.\n# Photos\nAjoutez vos photos par un lien HTTPS."
    @Test fun retrievalNormalizesAccentsAndAbstains()=runBlocking {
        val service=HelpService(corpus)
        assertEquals("Ville",service.retrieve("Ma villé").first().title)
        assertTrue(service.answer("astronomie quantique").sources.isEmpty())
        assertFalse(service.answer("photos").generated)
        assertFailsWith<IllegalArgumentException> {service.answer("a".repeat(501))}
        Unit
    }
    @Test fun generationReceivesOnlyRetrievedDocumentation()=runBlocking {
        var calls=0
        val service=HelpService(corpus) {question,sources ->
            calls++;assertEquals("photos",question);assertEquals(listOf("Photos"),sources.map {it.title});"Utilisez un lien HTTPS (Photos)."
        }
        assertTrue(service.answer("photos").generated)
        assertFalse(service.answer("astronomie quantique").generated)
        assertEquals(1,calls)
    }
    @Test fun recommendationsRankOnlySuppliedCandidates() {
        fun profile(id: String,bio: String)=com.sebxcode.vibely.server.dto.DiscoveryProfile(
            com.sebxcode.vibely.server.dto.UserResponse(id,id,25,null,bio),3)
        val candidates=listOf(profile("a","musique"),profile("b","musique voyages"),profile("c","sport"))
        val result=com.sebxcode.vibely.server.service.rankProfiles("musique voyages",candidates)
        assertEquals(listOf("b","a"),result.map {it.user.uid})
        assertTrue(com.sebxcode.vibely.server.service.rankProfiles("astronomie",candidates).isEmpty())
    }

}
