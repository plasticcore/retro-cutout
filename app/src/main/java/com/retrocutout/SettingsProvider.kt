package com.retrocutout

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * 只读 ContentProvider：让注入在 RetroArch 进程里的 CutoutController
 * 和 Magisk 脚本都能读到设置 App 保存的配置（跨进程共享 SharedPreferences 不可行）。
 */
class SettingsProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val ctx = context ?: throw IllegalStateException("no context")
        val state = SettingsStore.load(ctx)
        val avoidCol = "avoidKey"
        val cols = if (projection != null && projection.isNotEmpty()) {
            projection
        } else {
            arrayOf(SettingsStore.KEY_MODE, SettingsStore.KEY_WIDTH, SettingsStore.KEY_SHIFT, avoidCol)
        }
        val cursor = MatrixCursor(cols)
        val row = arrayOfNulls<Any>(cols.size)
        cols.forEachIndexed { i, c ->
            row[i] = when (c) {
                SettingsStore.KEY_MODE -> state.mode
                SettingsStore.KEY_WIDTH -> state.width
                SettingsStore.KEY_SHIFT -> state.shift
                avoidCol -> state.avoidKey
                else -> null
            }
        }
        cursor.addRow(row)
        return cursor
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/vnd.retrocutout.settings"

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("read only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
