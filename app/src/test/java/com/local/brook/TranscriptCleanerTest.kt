package com.local.brook

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptCleanerTest {

    @Test
    fun removesFillersAndStutters() {
        val out = TranscriptCleaner.clean("um i uh wanted to basically move the the launch to Friday you know")
        assertEquals("I wanted to move the launch to Friday.", out)
    }

    @Test
    fun handlesSimpleSelfCorrection() {
        val out = TranscriptCleaner.clean("let's meet on Tuesday no wait Thursday at 3 pm")
        assertEquals("Let's meet on Thursday at 3 pm.", out)
    }

    @Test
    fun addsQuestionMarkForQuestions() {
        val out = TranscriptCleaner.clean("how do I make the border lines go away")
        assertEquals("How do I make the border lines go away?", out)
    }

    @Test
    fun formatsOrdinalListAsBullets() {
        val out = TranscriptCleaner.clean(
            "I have three points first the design looks great second the speed is fast and third we launch tomorrow"
        )
        assertEquals(
            "I have three points:\n- The design looks great\n- The speed is fast\n- We launch tomorrow",
            out
        )
    }

    @Test
    fun returnsEmptyForBlankOrOnlyFillers() {
        assertEquals("", TranscriptCleaner.clean("   "))
        assertEquals("", TranscriptCleaner.clean("um uh er"))
    }
}
