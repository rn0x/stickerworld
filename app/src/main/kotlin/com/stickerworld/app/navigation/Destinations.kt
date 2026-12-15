package com.stickerworld.app.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object LibraryRoute

@Serializable
data object SettingsRoute

@Serializable
data class CreatePackRoute(val animated: Boolean = false)

@Serializable
data class CreateSourceRoute(
    val targetPackId: String? = null,
    val targetAnimated: Boolean = false,
)

@Serializable
data class EditorRoute(
    val imageUri: String,
    val mediaType: String = "image",
    val targetPackId: String? = null,
)

@Serializable
data class SoundStudioRoute(
    val packId: String? = null,
    val record: Boolean = false,
)

@Serializable
data class PackDetailRoute(val packId: String)

@Serializable
data object AboutRoute

@Serializable
data object LicensesRoute
