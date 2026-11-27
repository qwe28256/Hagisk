package com.luelue.hagisk.ui.module

import android.net.Uri
import androidx.databinding.Bindable
import androidx.lifecycle.MutableLiveData
import com.luelue.hagisk.BR
import com.luelue.hagisk.MainDirections
import com.luelue.hagisk.R
import com.luelue.hagisk.arch.AsyncLoadViewModel
import com.luelue.hagisk.core.Const
import com.luelue.hagisk.core.Info
import com.luelue.hagisk.core.base.ContentResultCallback
import com.luelue.hagisk.core.model.module.LocalModule
import com.luelue.hagisk.core.model.module.OnlineModule
import com.luelue.hagisk.databinding.MergeObservableList
import com.luelue.hagisk.databinding.RvItem
import com.luelue.hagisk.databinding.bindExtra
import com.luelue.hagisk.databinding.diffList
import com.luelue.hagisk.databinding.set
import com.luelue.hagisk.dialog.LocalModuleInstallDialog
import com.luelue.hagisk.dialog.OnlineModuleInstallDialog
import com.luelue.hagisk.events.GetContentEvent
import com.luelue.hagisk.events.SnackbarEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.parcelize.Parcelize
import com.luelue.hagisk.core.R as CoreR

class ModuleViewModel : AsyncLoadViewModel() {

    val bottomBarBarrierIds = intArrayOf(R.id.module_update, R.id.module_remove)

    private val itemsInstalled = diffList<LocalModuleRvItem>()

    val items = MergeObservableList<RvItem>()
    val extraBindings = bindExtra {
        it.put(BR.viewModel, this)
    }

    val data get() = uri

    @get:Bindable
    var loading = true
        private set(value) = set(value, field, { field = it }, BR.loading)

    override suspend fun doLoadWork() {
        if (itemsInstalled.isEmpty()) {
            loading = true
        }
        val moduleLoaded = Info.env.isActive &&
                withContext(Dispatchers.IO) { LocalModule.loaded() }
        if (moduleLoaded) {
            loadInstalled()
            if (items.isEmpty()) {
                items.insertItem(InstallModule)
                    .insertList(itemsInstalled)
            }
        }
        loading = false
        loadUpdateInfo()
    }

    override fun onNetworkChanged(network: Boolean) = startLoading()

    private suspend fun loadInstalled() {
        val (installed, diff) = withContext(Dispatchers.Default) {
            val list = LocalModule.installed().map { LocalModuleRvItem(it) }
            list to itemsInstalled.calculateDiff(list)
        }
        itemsInstalled.update(installed, diff)
    }

    private suspend fun loadUpdateInfo() {
        withContext(Dispatchers.IO) {
            coroutineScope {
                itemsInstalled.toList().map { item ->
                    async {
                        if (item.item.fetch())
                            item.fetchedUpdateInfo()
                    }
                }.awaitAll()
            }
        }
    }

    fun downloadPressed(item: OnlineModule?) =
        if (item != null && Info.isConnected.value == true) {
            withExternalRW { OnlineModuleInstallDialog(item).show() }
        } else {
            SnackbarEvent(CoreR.string.no_connection).publish()
        }

    fun installPressed() = withExternalRW {
        GetContentEvent("application/zip", UriCallback()).publish()
    }

    fun requestInstallLocalModule(uri: Uri, displayName: String) {
        LocalModuleInstallDialog(this, uri, displayName).show()
    }

    @Parcelize
    class UriCallback : ContentResultCallback {
        override fun onActivityResult(result: Uri) {
            uri.value = result
        }
    }

    fun runAction(id: String, name: String) {
        MainDirections.actionActionFragment(id, name).navigate()
    }

    companion object {
        private val uri = MutableLiveData<Uri?>()
    }
}
