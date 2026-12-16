package com.traffic.escape.compat.screens

enum class ScreenRoute {
    HOME,
    LEVELS,
    TUTORIAL,
    ABOUT,
    GAMEPLAY,
    PAUSE,
    VICTORY,
    FAILED,
    SETTINGS,
    LOADING
}

internal fun dispatchBackAction(
    keycode: Int,
    backKeycode: Int,
    escapeKeycode: Int,
    action: () -> Unit
): Boolean {
    if (keycode != backKeycode && keycode != escapeKeycode) return false
    action()
    return true
}

class ScreenNavigation(initialRoute: ScreenRoute = ScreenRoute.HOME) {
    private val history = mutableListOf(initialRoute)

    val current: ScreenRoute
        get() = history.last()

    val previous: ScreenRoute?
        get() = history.getOrNull(history.lastIndex - 1)

    val isGameplayPaused: Boolean
        get() = current == ScreenRoute.PAUSE ||
            (current == ScreenRoute.SETTINGS && previous == ScreenRoute.PAUSE) ||
            (current == ScreenRoute.ABOUT && ScreenRoute.PAUSE in history.dropLast(1))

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
