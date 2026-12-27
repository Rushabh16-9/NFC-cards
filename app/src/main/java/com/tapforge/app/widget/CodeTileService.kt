package com.tapforge.app.widget

import android.content.Intent
import android.service.quicksettings.TileService

class CodeTileService : TileService() {
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, ShowCodeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivityAndCollapse(intent)
    }
}
