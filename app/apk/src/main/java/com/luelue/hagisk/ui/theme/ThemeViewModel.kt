package com.luelue.hagisk.ui.theme

import com.luelue.hagisk.arch.BaseViewModel
import com.luelue.hagisk.core.Config
import com.luelue.hagisk.dialog.DarkThemeDialog
import com.luelue.hagisk.events.RecreateEvent
import com.luelue.hagisk.view.TappableHeadlineItem

class ThemeViewModel : BaseViewModel(), TappableHeadlineItem.Listener {

    val themeHeadline = TappableHeadlineItem.ThemeMode

    override fun onItemPressed(item: TappableHeadlineItem) = when (item) {
        is TappableHeadlineItem.ThemeMode -> DarkThemeDialog().show()
    }

    fun saveTheme(theme: Theme) {
        if (!theme.isSelected) {
            Config.themeOrdinal = theme.ordinal
            RecreateEvent().publish()
        }
    }
}
