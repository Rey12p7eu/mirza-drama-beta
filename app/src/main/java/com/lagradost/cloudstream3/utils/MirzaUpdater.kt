package com.lagradost.cloudstream3.utils

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.lagradost.cloudstream3.BuildConfig
import com.lagradost.cloudstream3.CommonActivity.showToast
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.mvvm.safe
import com.lagradost.cloudstream3.utils.Coroutines.ioSafe
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import org.json.JSONObject

/**
 * Pemberitahuan update Mirza Stream by Mirza Dev.
 *
 * Menggantikan pemberitahuan update upstream CloudStream: versi baru dicek
 * dari update.json di repo kita sendiri (Rey12p7eu/mirza-drama-beta), dan
 * tombol update membuka Telegram Mirza, bukan unduhan upstream.
 *
 * versionCode Beta adalah menit epoch saat build, jadi update.json cukup
 * diisi versionCode build terbaru yang dirilis: instalasi lama (versionCode
 * lebih kecil) akan diberi tahu, build terbaru tidak memberi tahu dirinya
 * sendiri. Setiap rilis baru, naikkan versionCode di update.json.
 */
object MirzaUpdater {
    private const val LOG_TAG = "MirzaUpdater"
    private const val UPDATE_JSON_URL =
        "https://raw.githubusercontent.com/Rey12p7eu/mirza-drama-beta/main/update.json"
    const val TELEGRAM_URL = "https://t.me/mirzadevlop"

    data class MirzaUpdate(
        val versionCode: Int,
        val versionName: String,
        val message: String,
    )

    var pendingUpdate by mutableStateOf<MirzaUpdate?>(null)
        private set

    private var hasAutoChecked = false

    /**
     * Cek otomatis hanya pada login pertama setelah pasang/update versi,
     * bukan tiap login. Menghormati saklar notifikasi update: bila saklar
     * mati, login pertama belum ditandai selesai.
     */
    fun autoCheck(activity: Activity) {
        if (hasAutoChecked || BuildConfig.DEBUG) return
        hasAutoChecked = true
        ioSafe {
            val settings = accountAppSettings(activity)
            if (!settings.updates.showAppUpdates.get()) return@ioSafe
            if (settings.updates.mirzaFirstLoginVersion.get() == BuildConfig.VERSION_CODE) {
                return@ioSafe
            }
            check(activity, fromUser = false)
        }
    }

    /** Cek manual dari Pengaturan; selalu memberi umpan balik ke pengguna. */
    fun manualCheck(activity: Activity) {
        ioSafe {
            check(activity, fromUser = true)
        }
    }

    private suspend fun check(activity: Activity, fromUser: Boolean) {
        try {
            val json = JSONObject(app.get(UPDATE_JSON_URL).text)
            val remoteCode = json.optInt("versionCode", 0)
            val remoteName = json.optString("versionName", "")
            val message = json.optString("message", "")

            val settings = accountAppSettings(activity)
            val skipped = settings.updates.skipUpdate.get()

            if (!fromUser) {
                // Cek login pertama berhasil: tandai versi terpasang ini
                // selesai, apa pun hasilnya, supaya dialog otomatis tidak
                // muncul lagi pada login berikutnya. Gagal jaringan tidak
                // ditandai (lihat catch), jadi dicoba lagi login berikutnya.
                settings.updates.mirzaFirstLoginVersion.set(BuildConfig.VERSION_CODE)
            }

            // Cek manual selalu menampilkan dialog bila ada versi baru,
            // melewati tanda login pertama dan pilihan lewati sebelumnya.
            if (remoteCode > BuildConfig.VERSION_CODE &&
                (fromUser || skipped != "mirza:$remoteCode")
            ) {
                activity.runOnUiThread {
                    pendingUpdate = MirzaUpdate(remoteCode, remoteName, message)
                }
            } else if (fromUser) {
                activity.runOnUiThread {
                    showToast(activity, R.string.no_update_found, Toast.LENGTH_SHORT)
                }
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, Log.getStackTraceString(e))
            if (fromUser) {
                activity.runOnUiThread {
                    showToast(activity, R.string.download_failed, Toast.LENGTH_SHORT)
                }
            }
        }
    }

    fun dismiss() {
        pendingUpdate = null
    }

    fun skip(activity: Activity) {
        pendingUpdate?.let { update ->
            accountAppSettings(activity).updates.skipUpdate.set("mirza:${update.versionCode}")
        }
        pendingUpdate = null
    }

    fun openTelegram(activity: Activity) {
        openTelegramChannel(activity)
        pendingUpdate = null
    }

    /** Buka channel Telegram official (dari dialog update maupun Pengaturan). */
    fun openTelegramChannel(activity: Activity) {
        safe {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_URL)))
        }
    }

    @Composable
    fun UpdateDialog() {
        val update = pendingUpdate ?: return
        val activity = LocalContext.current as? Activity ?: return

        AlertDialog(
            containerColor = MaterialTheme.colorScheme.background,
            onDismissRequest = { dismiss() },
            title = {
                Text(
                    text = stringResource(
                        R.string.mirza_update_title,
                        BuildConfig.VERSION_NAME,
                        update.versionName.ifBlank { update.versionCode.toString() }
                    )
                )
            },
            text = {
                Text(
                    text = update.message.ifBlank {
                        stringResource(R.string.mirza_update_message)
                    }
                )
            },
            confirmButton = {
                WhiteButton(text = stringResource(R.string.mirza_update_button), onClick = {
                    openTelegram(activity)
                })
            },
            dismissButton = {
                BlackButton(text = stringResource(R.string.skip_update), onClick = {
                    skip(activity)
                })
                BlackButton(text = stringResource(R.string.cancel), onClick = {
                    dismiss()
                })
            }
        )
    }
}
