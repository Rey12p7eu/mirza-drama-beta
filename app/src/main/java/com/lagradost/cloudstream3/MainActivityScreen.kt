package com.lagradost.cloudstream3

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.lagradost.cloudstream3.plugins.PluginManager
import com.lagradost.cloudstream3.utils.MirzaUpdater
import com.lagradost.cloudstream4.compose.Screen

object MainActivityScreen : Screen {

    @Composable
    override fun Content() {
        val activity = LocalContext.current as? Activity

        // Pemberitahuan update Mirza Stream by Mirza Dev (bukan upstream):
        // cek sekali per sesi ke update.json repo kita sendiri.
        LaunchedEffect(activity) {
            if (activity != null && !PluginManager.isSafeMode()) {
                MirzaUpdater.autoCheck(activity)
            }
        }

        MirzaUpdater.UpdateDialog()
    }
}
