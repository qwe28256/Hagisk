package com.luelue.hagisk.dialog

import android.net.Uri
import com.luelue.hagisk.MainDirections
import com.luelue.hagisk.core.Const
import com.luelue.hagisk.core.R
import com.luelue.hagisk.events.DialogBuilder
import com.luelue.hagisk.ui.module.ModuleViewModel
import com.luelue.hagisk.view.HagiskDialog

class LocalModuleInstallDialog(
    private val viewModel: ModuleViewModel,
    private val uri: Uri,
    private val displayName: String
) : DialogBuilder {
    override fun build(dialog: HagiskDialog) {
        dialog.apply {
            setTitle(R.string.confirm_install_title)
            setMessage(context.getString(R.string.confirm_install, displayName))
            setButton(HagiskDialog.ButtonType.POSITIVE) {
                text = android.R.string.ok
                onClick {
                    viewModel.apply {
                        MainDirections.actionFlashFragment(Const.Value.FLASH_ZIP, uri).navigate()
                    }
                }
            }
            setButton(HagiskDialog.ButtonType.NEGATIVE) {
                text = android.R.string.cancel
            }
        }
    }
}
