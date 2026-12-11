package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface JarvisRoute {
    @Serializable data object Home : JarvisRoute
    @Serializable data object ControlHub : JarvisRoute
    @Serializable data object History : JarvisRoute
    @Serializable data object Permissions : JarvisRoute
    @Serializable data object AppAutomation : JarvisRoute
    @Serializable data object AlarmsAndReminders : JarvisRoute
    @Serializable data object Timer : JarvisRoute
    @Serializable data object Memory : JarvisRoute
    @Serializable data object AiConfig : JarvisRoute
    @Serializable data object VoiceSettings : JarvisRoute
    @Serializable data object PrivacySecurity : JarvisRoute
    @Serializable data object About : JarvisRoute
}
