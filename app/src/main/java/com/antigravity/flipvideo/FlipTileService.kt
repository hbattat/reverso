package com.antigravity.flipvideo

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class FlipTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val active = OverlaySessionState.isSessionActive
        val targetVisible = OverlaySessionState.isTargetVisible
        if (OverlayVisibilityDecider.shouldPromptAppPickerOnTrigger(active, targetVisible)) {
            val intent = Intent(this, ProjectionPermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                REQUEST_CODE_TILE,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            ProjectionForegroundService.toggleFlip(this)
            syncTile()
        }
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val presentation = resolveTilePresentation(
            isSessionActive = OverlaySessionState.isSessionActive,
            isTargetVisible = OverlaySessionState.isTargetVisible,
            isFlipEnabled = OverlaySessionState.isFlipEnabled
        )
        tile.state = presentation.tileState
        tile.label = getString(R.string.qs_tile_label)
        tile.subtitle = getString(presentation.subtitleResId)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_flip)
        tile.updateTile()
    }

    internal data class TilePresentation(
        val tileState: Int,
        val subtitleResId: Int
    )

    companion object {
        private const val REQUEST_CODE_TILE = 301

        internal fun resolveTilePresentation(
            isSessionActive: Boolean,
            isTargetVisible: Boolean,
            isFlipEnabled: Boolean
        ): TilePresentation {
            val state = if (isSessionActive && isTargetVisible && isFlipEnabled) {
                Tile.STATE_ACTIVE
            } else {
                Tile.STATE_INACTIVE
            }
            val subtitleRes = when {
                isSessionActive && !isTargetVisible -> R.string.qs_tile_sub_switch
                isSessionActive && isFlipEnabled -> R.string.qs_tile_sub_active
                isSessionActive -> R.string.qs_tile_sub_original
                else -> R.string.qs_tile_sub_start
            }
            return TilePresentation(state, subtitleRes)
        }

        fun requestSync(context: Context) {
            try {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, FlipTileService::class.java)
                )
            } catch (_: Throwable) {
                // Tile may not yet be pinned by the user
            }
        }
    }
}
