package com.impuls.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object FeedRoute : NavKey

@Serializable data class EditorRoute(val cardId: Long? = null) : NavKey

@Serializable data object QueueRoute : NavKey

@Serializable data object SettingsRoute : NavKey
