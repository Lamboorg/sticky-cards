package com.lamboorg.stickycards.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.lamboorg.stickycards.study.SrsConfig
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

private class PrefInt(private val sp: SharedPreferences, private val key: String, def: Int) : ReadWriteProperty<Any?, Int> {
    private val state = mutableIntStateOf(sp.getInt(key, def))
    override fun getValue(thisRef: Any?, property: KProperty<*>): Int = state.intValue
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
        state.intValue = value
        sp.edit().putInt(key, value).apply()
    }
}

private class PrefBool(private val sp: SharedPreferences, private val key: String, def: Boolean) : ReadWriteProperty<Any?, Boolean> {
    private val state = mutableStateOf(sp.getBoolean(key, def))
    override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean = state.value
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
        state.value = value
        sp.edit().putBoolean(key, value).apply()
    }
}

private class PrefString(private val sp: SharedPreferences, private val key: String, def: String) : ReadWriteProperty<Any?, String> {
    private val state = mutableStateOf(sp.getString(key, def) ?: def)
    override fun getValue(thisRef: Any?, property: KProperty<*>): String = state.value
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) {
        state.value = value
        sp.edit().putString(key, value).apply()
    }
}

/** App-wide settings (設定). Values are Compose state, so screens update by themselves. */
class Settings(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var currentDeck: String by PrefString(sp, "currentDeck", "jlpt_kanji_n5")
    var tab: Int by PrefInt(sp, "tab", 1)

    // 勉強
    var passMinusOne: Boolean by PrefBool(sp, "passMinusOne", false)
    var greySticky: Boolean by PrefBool(sp, "greySticky", false)
    var summary: Boolean by PrefBool(sp, "summary", true)
    var correctStrokes: Boolean by PrefBool(sp, "correctStrokes", false)
    var hideMinorRelated: Boolean by PrefBool(sp, "hideMinorRelated", false)

    // SRS
    var int1: Int by PrefInt(sp, "int1", 1)
    var int2: Int by PrefInt(sp, "int2", 3)
    var int3: Int by PrefInt(sp, "int3", 9)
    var int4: Int by PrefInt(sp, "int4", 30)
    var newPerSession: Int by PrefInt(sp, "newPerSession", 10)
    var recycleGreenDays: Int by PrefInt(sp, "recycleGreenDays", 0)
    var mostIncorrectFirst: Boolean by PrefBool(sp, "mostIncorrectFirst", true)

    // その他
    var autoAudio: Int by PrefInt(sp, "autoAudio", 1)        // 0 なし, 1 1回再生, 2 2回再生
    var kansaiVoice: Boolean by PrefBool(sp, "kansaiVoice", true)
    var ttsFallback: Boolean by PrefBool(sp, "ttsFallback", true)
    var miniAnim: Boolean by PrefBool(sp, "miniAnim", true)
    var listBadge: Boolean by PrefBool(sp, "listBadge", true)
    var saveToSaved: Boolean by PrefBool(sp, "saveToSaved", false)
    var writeAccuracy: Int by PrefInt(sp, "writeAccuracy", 0)  // 0 低い, 1 普通, 2 高い
    var darkMode: Int by PrefInt(sp, "darkMode", 2)            // 0 切, 1 入, 2 自動
    var defaultBrowse: String by PrefString(sp, "defaultBrowse", "")
    var libSort: Int by PrefInt(sp, "libSort", 0)
    var newsSource: Int by PrefInt(sp, "newsSource", 0)
    var bigRelated: Boolean by PrefBool(sp, "bigRelated", false)

    fun srs(): SrsConfig = SrsConfig(
        intervals = listOf(0, int1, int2, int3, int4),
        newPerSession = newPerSession,
        recycleGreenDays = recycleGreenDays,
        mostIncorrectFirst = mostIncorrectFirst,
        passMinusOne = passMinusOne,
    )

    fun browseDefault(): BrowseOpts {
        val p = defaultBrowse.split(',').mapNotNull { it.toIntOrNull() }
        if (p.size < 7) return BrowseOpts()
        return BrowseOpts(p[0], p[1], p[2] == 1, p[3], p[4] == 1, p[5], p[6] == 1)
    }

    fun setBrowseDefault(b: BrowseOpts) {
        defaultBrowse = listOf(b.sort, b.filter, if (b.numbers) 1 else 0, b.content, if (b.tile) 1 else 0, b.zoom, if (b.autoWidth) 1 else 0)
            .joinToString(",")
    }
}
