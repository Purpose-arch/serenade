package dev.purpose.serenade

import android.app.Activity
import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle

/**
 * Lightweight, invisible trampoline matching Chromium's IntentDispatcher and
 * Firefox's IntentReceiverActivity. Keeps external link launches isolated
 * from the caller's task stack (Telegram, messengers, dictation, system menus)
 * and forwards cleanly into the singleTask MainActivity.
 */
class IntentReceiverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val incoming = intent
        val target = IncomingLinkExtractor.extract(incoming)
        val forward = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION,
            )
            if (target != null) {
                val parsed = Uri.parse(target)
                val scheme = parsed.scheme?.lowercase(java.util.Locale.ROOT)
                if (scheme == "http" || scheme == "https") {
                    action = Intent.ACTION_VIEW
                    data = parsed
                } else {
                    action = Intent.ACTION_WEB_SEARCH
                    putExtra(SearchManager.QUERY, target)
                }
            } else if (incoming != null) {
                action = incoming.action
                data = incoming.data
                incoming.extras?.let { putExtras(it) }
                clipData = incoming.clipData
            }
        }
        runCatching { startActivity(forward) }
        finish()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
