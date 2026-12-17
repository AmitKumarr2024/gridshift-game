package com.traffic.escape.compat

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.traffic.escape.compat.screens.AboutAction
import com.traffic.escape.compat.screens.AboutActionHandler

class AndroidLauncher : AndroidApplication(), AboutActionHandler {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val configuration = AndroidApplicationConfiguration().apply {
            useImmersiveMode = true
        }
        initialize(
            TrafficEscapeGame(
                this,
                BuildConfig.DEBUG,
                BuildConfig.VERSION_NAME,
                BuildConfig.DEVELOPER_CREDIT
            ),
            configuration
        )
    }

    override fun launch(action: AboutAction, onUnavailable: () -> Unit) {
        runOnUiThread {
            val launched = when (action) {
                AboutAction.RATE -> openRatingPage()
                AboutAction.SHARE -> shareGame()
                AboutAction.CONTACT -> openContact()
            }
            if (!launched) onUnavailable()
        }
    }

    private fun openRatingPage(): Boolean {
        val appId = packageName
        if (startExternalIntent(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$appId")))) {
            return true
        }
        return startExternalIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$appId"))
        )
    }

    private fun shareGame(): Boolean {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "Check out Car Parking Puzzle! https://play.google.com/store/apps/details?id=$packageName"
            )
        }
        return startExternalIntent(Intent.createChooser(shareIntent, "Share Car Parking Puzzle"))
    }

    private fun openContact(): Boolean {
        val email = getString(R.string.contact_email).trim()
        if (email.isEmpty()) return false
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", email, null)).apply {
            putExtra(Intent.EXTRA_SUBJECT, "Car Parking Puzzle feedback")
        }
        return startExternalIntent(intent)
    }

    private fun startExternalIntent(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
