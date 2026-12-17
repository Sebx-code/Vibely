package com.sebxcode.vibely.server.request

import kotlin.test.*
import com.sebxcode.vibely.server.exception.ValidationException

class ValidationTest {
    @Test fun profileDateAndBounds() {
        val profile = CreateUserRequest("Alex","1995-02-28")
        profile.validate()
        assertFailsWith<ValidationException> { profile.copy(birthDate="2023-02-29").validate() }
        assertFailsWith<ValidationException> { profile.copy(latitude=91.0).validate() }
        assertFailsWith<ValidationException> { profile.copy(minAge=40,maxAge=30).validate() }
        assertFailsWith<ValidationException> { UpdateUserRequest(displayName=" ").validate() }
    }

    @Test fun formsRejectMalformedIdsAndMessages() {
        assertFailsWith<ValidationException> { SwipeRequest("../x","LIKE").validate() }
        assertFailsWith<ValidationException> { SendMessageRequest(" ").validate() }
        assertFailsWith<ValidationException> { BlockRequest("a/b").validate() }
        assertFailsWith<ValidationException> { AddPhotoRequest("file:///private",0).validate() }
        assertFailsWith<ValidationException> { primaryFlag("yes") }
        assertFailsWith<ValidationException> { validateInterests(List(21) { "sport" }) }
        assertEquals(0, photoOrder(null))
    }
}
