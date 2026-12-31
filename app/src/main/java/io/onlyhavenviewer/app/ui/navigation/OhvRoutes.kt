package io.onlyhavenviewer.app.ui.navigation

sealed interface OhvRoute {
    data object Feed : OhvRoute
    data object Search : OhvRoute
    data object Favorites : OhvRoute
    data object Downloads : OhvRoute
    data object Settings : OhvRoute
}
