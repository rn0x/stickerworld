package com.stickerworld.core.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddTargetChoiceTest {
    @Test
    fun `no installed app asks for nothing`() {
        assertEquals(AddTargetChoice.NoneInstalled, chooseAddTarget(emptyList()))
    }

    @Test
    fun `single installed app is used directly`() {
        val choice = chooseAddTarget(listOf(WhatsAppTarget.BUSINESS))

        assertTrue(choice is AddTargetChoice.Single)
        assertEquals(WhatsAppTarget.BUSINESS, (choice as AddTargetChoice.Single).target)
    }

    @Test
    fun `both installed apps are offered in order`() {
        val targets = listOf(WhatsAppTarget.WHATSAPP, WhatsAppTarget.BUSINESS)
        val choice = chooseAddTarget(targets)

        assertTrue(choice is AddTargetChoice.Multiple)
        assertEquals(targets, (choice as AddTargetChoice.Multiple).targets)
    }
}
