package app.duenorth.launcher.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class HandTest {

    @Test
    fun `the other hand swaps right and left`() {
        assertEquals(Hand.Left, Hand.Right.otherHand)
        assertEquals(Hand.Right, Hand.Left.otherHand)
    }

    @Test
    fun `off has no other hand and stays off`() {
        assertEquals(Hand.Both, Hand.Both.otherHand)
    }
}
