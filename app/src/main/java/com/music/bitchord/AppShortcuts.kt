package com.music.bitchord

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.provider.MediaStore
import com.music.bitchord.data.DebugLog as Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The menu behind a long press on the home-screen icon: resume, search, library.
 *
 * Published from code rather than a manifest resource because shortcuts belong
 * to a launcher entry, and which entry is live follows [AppIcon].
 */
object AppShortcuts {

    enum class Page { SEARCH, LIBRARY }

    private const val EXTRA_PAGE = "bitchord.openPage"

    private val _pending = MutableStateFlow<Page?>(null)

    /** The page a shortcut asked for, until [handled]. */
    val pending = _pending.asStateFlow()

    fun publishAsync(context: Context) {
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { publish(app) }
                .onFailure { Log.w("BitChord", "shortcuts not published: ${it.message}") }
        }
    }

    /** Reads an incoming intent; the extra is taken off it so a recreated activity doesn't act on it again. */
    fun consume(intent: Intent?) {
        val page = intent?.getStringExtra(EXTRA_PAGE) ?: return
        intent.removeExtra(EXTRA_PAGE)
        _pending.value = Page.entries.firstOrNull { it.name == page }
    }

    fun handled() {
        _pending.value = null
    }

    private fun publish(context: Context) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        val launcher = AppIcon.current(context).component(context)
        fun shortcut(id: String, label: Int, icon: Int, intent: Intent) =
            ShortcutInfo.Builder(context, id)
                .setActivity(launcher)
                .setShortLabel(context.getString(label))
                .setIcon(Icon.createWithResource(context, icon))
                .setIntent(intent.setClass(context, MainActivity::class.java))
                .build()
        fun open(page: Page) = Intent(Intent.ACTION_VIEW).putExtra(EXTRA_PAGE, page.name)
        manager.dynamicShortcuts = listOf(
            // "Play music" with nothing named, which MusicLink already answers by resuming the queue.
            shortcut("resume", R.string.shortcut_resume, R.drawable.ic_shortcut_play, Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)),
            shortcut("search", R.string.search, R.drawable.ic_shortcut_search, open(Page.SEARCH)),
            shortcut("library", R.string.library, R.drawable.ic_shortcut_library, open(Page.LIBRARY)),
        )
    }
}
