package com.hybrid87sg.bindertracker.update

import android.content.Context
import androidx.core.content.edit
import com.hybrid87sg.bindertracker.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

/** What the app knows about updates right now. */
data class UpdateState(
    // Me > App updates switches.
    val autoDownload: Boolean = true,
    val useMobileData: Boolean = false,
    // A newer version found on GitHub, or null when this is the latest.
    val available: UpdateInfo? = null,
    // The downloaded app file for [available], once it's complete.
    val readyPath: String? = null,
) {
    val ready: Boolean get() = available != null && readyPath != null
}

/**
 * Remembers update choices and progress on this phone (SharedPreferences
 * "updates"), so a download started yesterday is still known about today.
 * The screens and the background downloads share this one copy.
 */
object UpdateStore {
    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    @Volatile private var loaded = false

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("updates", Context.MODE_PRIVATE)

    /** Reads the saved state once. Safe to call often. */
    fun load(context: Context): UpdateState {
        if (loaded) return _state.value
        synchronized(this) {
            if (loaded) return _state.value
            val p = prefs(context)
            val code = p.getInt(KEY_CODE, 0)
            var available = if (code > 0) UpdateInfo(code, p.getString(KEY_NAME, "").orEmpty(), p.getString(KEY_URL, "").orEmpty()) else null
            var ready = p.getString(KEY_READY, null)?.takeIf { File(it).exists() }
            // Already on this version (or newer)? Then it's been installed: tidy up.
            if (available != null && available.versionCode <= BuildConfig.VERSION_CODE) {
                available = null
                ready = null
                deleteDownloads(context)
            }
            _state.value = UpdateState(
                autoDownload = p.getBoolean(KEY_AUTO, true),
                useMobileData = p.getBoolean(KEY_MOBILE, false),
                available = available,
                readyPath = if (available != null) ready else null,
            )
            loaded = true
            save(context)
            return _state.value
        }
    }

    fun setAutoDownload(context: Context, on: Boolean) = change(context) { it.copy(autoDownload = on) }
    fun setUseMobileData(context: Context, on: Boolean) = change(context) { it.copy(useMobileData = on) }

    /** GitHub has [info] (or nothing newer, when null). Keeps a finished download of the same version. */
    fun setAvailable(context: Context, info: UpdateInfo?) {
        val old = load(context).available
        if (info?.versionCode != old?.versionCode) deleteDownloads(context)
        change(context) {
            it.copy(available = info, readyPath = if (info != null && info.versionCode == old?.versionCode) it.readyPath else null)
        }
    }

    fun setReady(context: Context, info: UpdateInfo, file: File) = change(context) {
        if (it.available?.versionCode == info.versionCode) it.copy(readyPath = file.path) else it
    }

    /** The downloaded app file, if it's complete and still there. */
    fun readyFile(context: Context): File? {
        val path = load(context).readyPath ?: return null
        return File(path).takeIf { it.exists() } ?: run { change(context) { it.copy(readyPath = null) }; null }
    }

    /** True the first time it's asked about [what] for this version, so each notice shows only once. */
    fun firstNotice(context: Context, what: String, versionCode: Int): Boolean {
        val key = "$what:$versionCode"
        val p = prefs(context)
        if (p.getString(KEY_NOTICE + what, null) == key) return false
        p.edit { putString(KEY_NOTICE + what, key) }
        return true
    }

    private fun change(context: Context, how: (UpdateState) -> UpdateState) {
        load(context)
        _state.update(how)
        save(context)
    }

    private fun save(context: Context) {
        val s = _state.value
        prefs(context).edit {
            putBoolean(KEY_AUTO, s.autoDownload)
            putBoolean(KEY_MOBILE, s.useMobileData)
            putInt(KEY_CODE, s.available?.versionCode ?: 0)
            putString(KEY_NAME, s.available?.versionName)
            putString(KEY_URL, s.available?.apkUrl)
            putString(KEY_READY, s.readyPath)
        }
    }

    private fun deleteDownloads(context: Context) {
        File(context.cacheDir, "updates").listFiles()?.forEach { it.delete() }
    }

    private const val KEY_AUTO = "auto_download"
    private const val KEY_MOBILE = "use_mobile_data"
    private const val KEY_CODE = "available_code"
    private const val KEY_NAME = "available_name"
    private const val KEY_URL = "available_url"
    private const val KEY_READY = "ready_path"
    private const val KEY_NOTICE = "noticed_"
}
