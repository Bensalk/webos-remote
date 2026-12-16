package com.bensalk.lgremote.extras

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.bensalk.lgremote.tv.TvManager
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Appears as "Open on TV" in the phone's Share menu. Opens shared links on the TV. */
class ShareActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TvManager.init(this)
        val text = if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT) else null
        val link = text?.let { Regex("""https?://\S+""").find(it)?.value ?: it.trim().takeIf { t -> '.' in t && ' ' !in t } }
        if (link == null) {
            Toast.makeText(this, "No link found to open on the TV", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        Toast.makeText(this, "Opening on TV…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val ok = withTimeoutOrNull(12_000) { TvManager.openShared(link) } == true
            Toast.makeText(
                applicationContext,
                if (ok) "Opened on TV" else "Couldn't reach the TV. Is it on and on the same Wi-Fi?",
                Toast.LENGTH_SHORT,
            ).show()
            finish()
        }
    }
}
