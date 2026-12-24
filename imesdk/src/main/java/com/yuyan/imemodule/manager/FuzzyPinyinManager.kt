package com.yuyan.imemodule.manager

import android.content.Context
import com.yuyan.imemodule.application.CustomConstant
import com.yuyan.imemodule.application.Launcher
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.service.InputDispatcher
import com.yuyan.imemodule.utils.thread.ThreadPoolUtils
import java.io.File

/**
 * 模糊音（zh/z、ch/c、sh/s）管理。
 *
 * 引擎内置的预编译 prism 不含模糊音规则，开启模糊音时用 assets/fuzzy_prism 下的
 * 模糊音 prism 覆盖 build/<schema>.prism.bin，关闭时从 .orig 备份恢复原始 prism。
 * 模糊音 prism 与原 prism 的 dict/schema 校验和一致，引擎会直接加载而不会重建。
 */
object FuzzyPinyinManager {
    private val SCHEMAS = listOf(
        "pinyin",
        "t9_pinyin",
        "double_pinyin_flypy",
        "double_pinyin_natural",
        "double_pinyin_abc",
        "double_pinyin_mspy",
        "double_pinyin_sogou",
        "double_pinyin_ziguang",
        "double_pinyin_ls17",
    )
    private const val BACKUP_SUFFIX = ".orig"

    private val buildDir: File
        get() = File(CustomConstant.RIME_DICT_PATH, "build")

    fun isEnabled(): Boolean = AppPrefs.getInstance().input.fuzzyPinyin.getValue()

    /**
     * 按当前开关状态同步 prism 文件。
     *
     * @param refreshBackup 词库资源刚被重新拷贝时传 true，以当前原始 prism 重新生成备份。
     * @return 是否有 prism 文件发生变化
     */
    fun apply(
        context: Context = Launcher.instance.context,
        refreshBackup: Boolean = false
    ): Boolean {
        val enabled = isEnabled()
        val dir = buildDir
        if (!dir.isDirectory) return false
        var changed = false
        for (schema in SCHEMAS) {
            val target = File(dir, "$schema.prism.bin")
            val backup = File(dir, "$schema.prism.bin$BACKUP_SUFFIX")
            if (enabled) {
                if (!target.exists()) continue
                if (refreshBackup || !backup.exists()) {
                    target.copyTo(backup, overwrite = true)
                }
                val bytes = context.assets.open("fuzzy_prism/$schema.prism.bin").use { it.readBytes() }
                if (!target.exists() || !target.readBytes().contentEquals(bytes)) {
                    target.writeBytes(bytes)
                    changed = true
                }
            } else if (backup.exists()) {
                backup.copyTo(target, overwrite = true)
                backup.delete()
                changed = true
            }
        }
        return changed
    }

    /** 设置页切换模糊音开关后调用：后台同步 prism 并重启引擎使其生效。 */
    fun onToggle() {
        ThreadPoolUtils.executeSingleton {
            if (apply()) {
                InputDispatcher.resetIme()
            }
        }
    }
}
