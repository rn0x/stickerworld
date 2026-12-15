package com.stickerworld.core.whatsapp

/** What the "add to WhatsApp" action should do with the installed apps. */
sealed interface AddTargetChoice {
    data object NoneInstalled : AddTargetChoice

    data class Single(val target: WhatsAppTarget) : AddTargetChoice

    data class Multiple(val targets: List<WhatsAppTarget>) : AddTargetChoice
}

/**
 * One WhatsApp needs no question, several do: a pack lives inside one app at a
 * time and always opening the first one looks like the user's choice was lost.
 */
fun chooseAddTarget(targets: List<WhatsAppTarget>): AddTargetChoice =
    when {
        targets.isEmpty() -> AddTargetChoice.NoneInstalled
        targets.size == 1 -> AddTargetChoice.Single(targets.first())
        else -> AddTargetChoice.Multiple(targets)
    }
