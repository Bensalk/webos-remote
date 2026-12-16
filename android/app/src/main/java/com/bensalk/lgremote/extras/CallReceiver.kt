package com.bensalk.lgremote.extras

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import com.bensalk.lgremote.tv.TvManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Mutes and pauses the TV while the phone rings or a call is on, if turned on in Settings. */
class CallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        TvManager.init(context)
        if (!TvManager.settings.value.quietOnCalls) return
        val phoneState = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val result = goAsync()
        scope.launch {
            try {
                withTimeoutOrNull(9_000) {
                    when (phoneState) {
                        TelephonyManager.EXTRA_STATE_RINGING, TelephonyManager.EXTRA_STATE_OFFHOOK -> TvManager.callStarted()
                        TelephonyManager.EXTRA_STATE_IDLE -> TvManager.callEnded()
                    }
                }
            } finally {
                result.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
