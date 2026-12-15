package com.traffic.escape.compat.screens

enum class ScreenRoute {
    HOME,
    LEVELS,
    GAMEPLAY,
    PAUSE,
    VICTORY,
    SETTINGS,
    LOADING
}

class ScreenNavigation(initialRoute: ScreenRoute = ScreenRoute.HOME) {
    private val history = mutableListOf(initialRoute)

    val current: ScreenRoute
        get() = history.last()

    val previous: ScreenRoute?
        get() = history.getOrNull(history.lastIndex - 1)

    val isGameplayPaused: Boolean
        get() = current == ScreenRoute.PAUSE || (current == ScreenRoute.SETTINGS && previous == ScreenRoute.PAUSE)

    fun navigate(route: ScreenRoute) {
        if (route != current) history += route
    }

    fun replace(route: ScreenRoute) {
        history[history.lastIndex] = route
    }

    fun back(): ScreenRoute {
        if (history.size > 1) history.removeAt(history.lastIndex)
        return current
    }

    fun goHome() {
        history.clear()
        history += ScreenRoute.HOME
    }
}
