package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface AppRoute {
    @Serializable
    data object Splash : AppRoute

    @Serializable
    data object Onboarding : AppRoute

    @Serializable
    data object Home : AppRoute

    @Serializable
    data object ImageSelection : AppRoute

    @Serializable
    data object LiveVideo : AppRoute

    @Serializable
    data object Processing : AppRoute

    @Serializable
    data object Editor : AppRoute

    @Serializable
    data object Batch : AppRoute

    @Serializable
    data object Templates : AppRoute

    @Serializable
    data object Export : AppRoute

    @Serializable
    data object Projects : AppRoute

    @Serializable
    data object Settings : AppRoute

    @Serializable
    data object Premium : AppRoute
}
