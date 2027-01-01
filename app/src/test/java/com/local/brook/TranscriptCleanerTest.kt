package com.local.brook

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptCleanerTest {

    @Test
    fun stripsFillersAndPunctuates() {
        val out = TranscriptCleaner.clean("um so i think uh we should ship this today")
        assertEquals("So I think we should ship this today.", out)
    }

    @Test
    fun removesStutters() {
        val out = TranscriptCleaner.clean("the the app is really fast")
        assertEquals("The app is really fast.", out)
    }

    @Test
    fun appliesSelfCorrection() {
        val out = TranscriptCleaner.clean("let us meet on Tuesday no wait Thursday")
        assertEquals("Let us meet on Thursday.", out)
    }

    @Test
    fun formatsOrdinalListIntoBullets() {
        val out = TranscriptCleaner.clean(
            "we need three things first milk, second eggs, and third bread"
        )
        assertEquals("We need three things:\n- Milk\n- Eggs\n- Bread", out)
    }

    @Test
    fun preservesQuestionMarkWithoutAnswering() {
        val out = TranscriptCleaner.clean("how do i refresh this page")
        assertEquals("How do I refresh this page?", out)
    }

    @Test
    fun polishesCasualSlangAndContractionsProfessionally() {
        val out = TranscriptCleaner.clean("im gonna send the report cause i dont wanna miss the deadline")
        assertEquals("I'm going to send the report cause I don't want to miss the deadline.", out)
    }

    @Test
    fun handlesEmptyInputCleanly() {
        assertEquals("", TranscriptCleaner.clean("   um uh  "))
    }
}
