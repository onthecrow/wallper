package com.onthecrow.wallper.core.engine.impl.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.onthecrow.wallper.core.engine.ThermalStatusWatch
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import timber.log.Timber

/**
 * Whether the phone asks apps to save power: Battery Saver is on, or it is hot (severe thermal status
 * and up, API 29+; the black hole goes still at the same point).
 *
 * Listens on the main thread whatever thread collects: `PowerManager` keeps its thermal listeners in a
 * map without a lock, and engines collect on threads of their own. An engine released on one while the
 * next one started on another crashed the process (`ConcurrentModificationException`, 3.0).
 */
internal class PowerSaving @Inject constructor(@param:ApplicationContext private val context: Context) {

    val isSaving: Flow<Boolean> = callbackFlow {
        val powerManager = context.getSystemService(PowerManager::class.java)
        fun current(): Boolean {
            val batterySaver = powerManager.isPowerSaveMode
            val hot = isHot(powerManager)
            // The first thing to look for when a video stands still.
            Timber.i("Battery Saver is %s, the phone %s", if (batterySaver) "on" else "off", if (hot) "too hot" else "isn't hot")
            return batterySaver || hot
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(current())
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // The listener stays inside the watch: a lambda that held it would be cast to its class, which
        // Androids before 29 can't load (see ThermalStatusWatch).
        val thermalWatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ThermalStatusWatch(powerManager) { trySend(current()) }.also { it.add() }
        } else {
            null
        }
        trySend(current())

        awaitClose {
            context.unregisterReceiver(receiver)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) thermalWatch?.remove()
        }
    }.flowOn(Dispatchers.Main).distinctUntilChanged()

    private fun isHot(powerManager: PowerManager): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            powerManager.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
}
