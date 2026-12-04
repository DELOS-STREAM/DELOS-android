package com.limelight.display

data class Panel(val id: Int, val width: Int, val height: Int) {
    val pixels: Long get() = width.toLong() * height
}

data class PanelPair(val main: Panel, val companion: Panel) {
    fun otherThan(displayId: Int): Panel? = when (displayId) {
        main.id -> companion
        companion.id -> main
        else -> null
    }
}
