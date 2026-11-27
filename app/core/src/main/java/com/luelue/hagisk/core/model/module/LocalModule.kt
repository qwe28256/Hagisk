package com.luelue.hagisk.core.model.module

import com.squareup.moshi.JsonDataException
import com.luelue.hagisk.core.Const
import com.luelue.hagisk.core.di.ServiceLocator
import com.luelue.hagisk.core.utils.RootSh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import java.util.Locale

/**
 * A module installed under /data/adb/modules.
 *
 * The app has no root file system access of its own: everything is read with a
 * single `hu -c` dump, and flags are flipped with one-shot root calls. The old
 * implementation went through libsu's RootService file system, which never
 * bound in the hu environnment and left the module tab loading forever.
 */
class LocalModule private constructor(
    val dirName: String,
    private val disableFlag: Boolean,
    private val removeFlag: Boolean,
    private val updateFlag: Boolean,
    private val actionFlag: Boolean,
    private val zygiskFlag: Boolean,
    private val zygiskUnloadedFlag: Boolean,
    private val riruFlag: Boolean,
) : Module() {
    private val svc get() = ServiceLocator.networkService

    override var id: String = ""
    override var name: String = ""
    override var version: String = ""
    override var versionCode: Int = -1
    var author: String = ""
    var description: String = ""
    var updateInfo: OnlineModule? = null
    var outdated = false
    private var updateUrl: String = ""

    val updated get() = updateFlag
    val isRiru get() = id == "riru-core" || riruFlag
    val isZygisk get() = zygiskFlag
    val zygiskUnloaded get() = zygiskFlag && zygiskUnloadedFlag
    val hasAction get() = actionFlag

    var enable: Boolean
        get() = !disableFlag
        set(enable) {
            if (enable) {
                RootSh.execDetached("rm -f ${Const.MODULE_PATH}/$dirName/disable")
            } else {
                RootSh.execDetached("touch ${Const.MODULE_PATH}/$dirName/disable")
            }
        }

    var remove: Boolean
        get() = removeFlag
        set(remove) {
            if (remove) {
                if (updateFlag) return
                RootSh.execDetached("touch ${Const.MODULE_PATH}/$dirName/remove")
            } else {
                RootSh.execDetached("rm -f ${Const.MODULE_PATH}/$dirName/remove")
            }
        }

    @Throws(NumberFormatException::class)
    private fun parseProps(props: List<String>) {
        for (line in props) {
            val prop = line.split("=".toRegex(), 2).map { it.trim() }
            if (prop.size != 2)
                continue

            val key = prop[0]
            val value = prop[1]
            if (key.isEmpty() || key[0] == '#')
                continue

            when (key) {
                "id" -> id = value
                "name" -> name = value
                "version" -> version = value
                "versionCode" -> versionCode = value.toInt()
                "author" -> author = value
                "description" -> description = value
                "updateJson" -> updateUrl = value
            }
        }
    }

    suspend fun fetch(): Boolean {
        if (updateUrl.isEmpty())
            return false

        try {
            val json = svc.fetchModuleJson(updateUrl)
            updateInfo = OnlineModule(this, json)
            outdated = json.versionCode > versionCode
            return true
        } catch (e: IOException) {
            Timber.w(e)
        } catch (e: JsonDataException) {
            Timber.w(e)
        }

        return false
    }

    companion object {

        private const val DUMP = """
for d in /data/adb/modules/*; do
  [ -d "${'$'}d" ] || continue
  m="${'$'}{d##*/}"
  f() { [ -e "${'$'}d/${'$'}1" ] && echo 1 || echo 0; }
  echo "MOD|${'$'}m|${'$'}(f disable)|${'$'}(f remove)|${'$'}(f update)|${'$'}(f action.sh)|${'$'}(f zygisk)|${'$'}(f zygisk/unloaded)|${'$'}(f riru)"
  [ -f "${'$'}d/module.prop" ] && sed 's/^/PROP|/' "${'$'}d/module.prop"
done
"""

        fun loaded() = RootSh.exec("test -d ${Const.MODULE_PATH}", 5_000).success

        suspend fun installed(): List<LocalModule> = withContext(Dispatchers.IO) {
            val out = RootSh.exec(DUMP, 15_000).out
            val modules = ArrayList<LocalModule>()
            var current: LocalModule? = null
            var props = mutableListOf<String>()

            fun flush() {
                current?.let {
                    runCatching { it.parseProps(props) }
                    if (it.id.isEmpty()) it.id = it.dirName
                    if (it.name.isEmpty()) it.name = it.id
                    modules.add(it)
                }
                props = mutableListOf()
            }

            for (line in out) {
                when {
                    line.startsWith("MOD|") -> {
                        flush()
                        val p = line.split('|')
                        current = LocalModule(
                            dirName = p.getOrElse(1) { "" },
                            disableFlag = p.getOrElse(2) { "0" } == "1",
                            removeFlag = p.getOrElse(3) { "0" } == "1",
                            updateFlag = p.getOrElse(4) { "0" } == "1",
                            actionFlag = p.getOrElse(5) { "0" } == "1",
                            zygiskFlag = p.getOrElse(6) { "0" } == "1",
                            zygiskUnloadedFlag = p.getOrElse(7) { "0" } == "1",
                            riruFlag = p.getOrElse(8) { "0" } == "1",
                        )
                    }
                    line.startsWith("PROP|") -> props.add(line.substring(5))
                }
            }
            flush()

            modules
                .filter { it.dirName.isNotEmpty() }
                .sortedBy { it.name.lowercase(Locale.ROOT) }
        }
    }
}
