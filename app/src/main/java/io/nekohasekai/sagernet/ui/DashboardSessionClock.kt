package io.nekohasekai.sagernet.ui

import android.os.RemoteException
import android.os.SystemClock
import android.widget.TextView
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.aidl.ISagerNetService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun formatSessionDuration(elapsedMillis: Long): String {
    val seconds = elapsedMillis.coerceAtLeast(0L) / 1_000
    fun digits(value: Long) = value.toString().padStart(2, '0')
    return "${digits(seconds / 3600)}:${digits(seconds / 60 % 60)}:${digits(seconds % 60)}"
}

/** The background service owns the time base. Only the visible home screen needs a ticker. */
internal class DashboardSessionClock(private val view: TextView, private val scope: CoroutineScope) {
    private var service: ISagerNetService? = null
    private var ticker: Job? = null

    init {
        display(0L)
    }

    fun pause() {
        ticker?.cancel()
        ticker = null
        service = null
    }

    fun bind(current: ISagerNetService?) {
        if (current === service && ticker?.isActive == true) return
        pause()
        if (current == null) {
            display(0L)
            return
        }
        service = current
        ticker = scope.launch {
            val started = withContext(Dispatchers.IO) {
                try {
                    current.connectedAtElapsedRealtime
                } catch (_: RemoteException) {
                    0L
                }
            }
            if (started <= 0L) {
                display(0L)
                return@launch
            }
            while (isActive) {
                val elapsed = (SystemClock.elapsedRealtime() - started).coerceAtLeast(0L)
                display(elapsed)
                delay(1_000L - elapsed % 1_000L)
            }
        }
    }

    private fun display(elapsed: Long) {
        val duration = formatSessionDuration(elapsed)
        if (view.text != duration) {
            view.text = duration
            view.contentDescription = view.context.getString(R.string.a_session_duration, duration)
        }
    }
}
