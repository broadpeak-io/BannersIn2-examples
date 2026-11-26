package io.broadpeak.examples.pauseads

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Started with extras (adb shell am start ... --es url <URL> --es delay 5): go straight to the player.
        // Without a url extra, the player falls back to streamUrl from local.properties
        if (intent.hasExtra("url") || (intent.extras != null && BuildConfig.STREAM_URL.isNotBlank())) {
            startActivity(Intent(this, PlayerActivity::class.java).putExtras(intent))
        }

        findViewById<View>(R.id.buttonEnterUrl).setOnClickListener {
            startActivity(Intent(this, UrlActivity::class.java))
        }

        // The stream URL is never in the code: streamUrl in local.properties, if set, gets a one-press button
        if (BuildConfig.STREAM_URL.isNotBlank()) {
            findViewById<View>(R.id.buttonLoad).apply {
                visibility = View.VISIBLE
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, PlayerActivity::class.java).putExtra("url", BuildConfig.STREAM_URL))
                }
                requestFocus()
            }
        }
    }
}
