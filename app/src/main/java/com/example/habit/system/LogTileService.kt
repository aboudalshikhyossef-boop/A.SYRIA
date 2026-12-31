package com.example.habit.system

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.asyria.v4.R
import com.example.habit.HabitConfig
import com.example.habit.HabitSource
import com.example.habit.data.HabitDatabase
import com.example.habit.data.HabitRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Bonus Quick Settings tile for one-tap logging — even while locked.
 * Never launches MainActivity, never requests PIN, never displays counts,
 * and initializes [HabitDatabase] safely from applicationContext.
 */
class LogTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val revertRunnable = Runnable {
        applyIdleTileState()
    }

    override fun onStartListening() {
        super.onStartListening()
        applyIdleTileState()
    }

    override fun onClick() {
        super.onClick()
        HabitNotifications.pulseShortHaptic(applicationContext)
        mainHandler.removeCallbacks(revertRunnable)
        applyConfirmedTileState()
        mainHandler.postDelayed(revertRunnable, HabitConfig.TILE_SUBTITLE_REVERT_MS)

        scope.launch {
            runCatching {
                val repo = HabitRepository(HabitDatabase.getInstance(applicationContext))
                repo.logSmoke(source = HabitSource.TILE, backdateMinutes = 0)
            }
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(revertRunnable)
        scope.cancel()
        super.onDestroy()
    }

    private fun applyIdleTileState() {
        val tile = qsTile ?: return
        tile.label = LABEL_AR
        tile.subtitle = SUBTITLE_IDLE_AR
        tile.state = Tile.STATE_INACTIVE
        tile.updateTile()
    }

    private fun applyConfirmedTileState() {
        val tile = qsTile ?: return
        tile.label = LABEL_AR
        tile.subtitle = SUBTITLE_CONFIRMED_AR
        tile.state = Tile.STATE_ACTIVE
        tile.updateTile()
    }

    companion object {
        const val LABEL_AR = "سجّل سيجارة"
        const val SUBTITLE_IDLE_AR = "تسجيل التدخين"
        const val SUBTITLE_CONFIRMED_AR = "تم التسجيل"

        fun requestAddTile(context: Context, onResult: (Int) -> Unit = {}) {
            runCatching {
                val statusBarManager = context.getSystemService(StatusBarManager::class.java)
                    ?: return@runCatching
                val componentName = ComponentName(context, LogTileService::class.java)
                val icon = Icon.createWithResource(context, R.drawable.ic_habit_rhythm)
                statusBarManager.requestAddTileService(
                    componentName,
                    LABEL_AR,
                    icon,
                    context.mainExecutor
                ) { resultCode ->
                    onResult(resultCode)
                }
            }
        }
    }
}
