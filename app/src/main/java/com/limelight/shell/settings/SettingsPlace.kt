package com.limelight.shell.settings

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue

/** Where the player stands in a settings tab with subpages: at its entries or on one [page], whose advanced rows are shown or not. */
@Stable
internal class SettingsPlace {
    var page by mutableStateOf<SettingsPage?>(null)
        private set
    var advanced by mutableStateOf(false)

    fun open(page: SettingsPage) {
        this.page = page
        advanced = false
    }

    /** Back to the entries: the entry the page was opened from, which takes the focus; null where no page is open. */
    fun close(): String? = page?.entry.also { leave() }

    /** To the entries of whatever tab comes next. */
    fun leave() {
        page = null
        advanced = false
    }

    /** To where the row [key] stands among [pages], its page's advanced rows shown when it is one of them; an entry or a row of no page: the entries. */
    fun reveal(key: String?, pages: List<SettingsPage>) {
        page = pages.firstOrNull { key in it.keys }
        advanced = page?.let { key in it.advanced } == true
    }

    companion object {
        fun saver(pages: List<SettingsPage>): Saver<SettingsPlace, Any> = Saver(
            save = { listOf(it.page?.id.orEmpty(), it.advanced.toString()) },
            restore = { saved ->
                val (id, advanced) = @Suppress("UNCHECKED_CAST") (saved as List<String>)
                SettingsPlace().apply { pages.firstOrNull { it.id == id }?.let { open(it); this.advanced = advanced.toBoolean() } }
            },
        )
    }
}
