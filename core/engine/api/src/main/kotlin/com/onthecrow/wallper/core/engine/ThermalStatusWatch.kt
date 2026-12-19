package com.onthecrow.wallper.core.engine

import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import java.util.concurrent.Executor

/**
 * The phone's thermal status as it changes (API 29+): the only thing that may hold a
 * `PowerManager.OnThermalStatusChangedListener`.
 *
 * The listener's class implements an interface that older Androids don't have, so they can't load it.
 * A lambda that captures it is cast to that class by R8, in a class that R8 shares between lambdas from
 * all over the app (Compose's, Firebase's, WorkManager's), and Android 8 and 9 then fail there
 * (`NoClassDefFoundError`, 3.1). This class implements nothing: every Android loads it, and a lambda
 * may capture it. `scripts/check_release_dex.py` checks a release build for such casts.
 *
 * [add] and [remove] on the main thread only: `PowerManager` keeps its listeners in a map without a lock.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class ThermalStatusWatch(private val powerManager: PowerManager, onStatus: (Int) -> Unit) {

    private val listener = PowerManager.OnThermalStatusChangedListener(onStatus)

    /** [onStatus] is called on the main thread. */
    fun add() = powerManager.addThermalStatusListener(listener)

    fun add(executor: Executor) = powerManager.addThermalStatusListener(executor, listener)

    fun remove() = powerManager.removeThermalStatusListener(listener)
}
