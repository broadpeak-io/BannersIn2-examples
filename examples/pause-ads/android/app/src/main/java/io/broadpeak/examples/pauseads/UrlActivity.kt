package io.broadpeak.examples.pauseads

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.activity.ComponentActivity

/** A page of its own for typing or pasting the stream URL, so the keyboard never shifts the start screen. */
class UrlActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_url)

        val input = findViewById<EditText>(R.id.inputUrl)
        val empty = findViewById<View>(R.id.textEmpty)
        input.setText(BuildConfig.STREAM_URL)

        val load = {
            val url = input.text.toString().trim()
            if (url.isEmpty()) {
                empty.visibility = View.VISIBLE
            } else {
                empty.visibility = View.GONE
                startActivity(Intent(this, PlayerActivity::class.java).putExtra("url", url))
            }
        }
        findViewById<View>(R.id.buttonLoad).setOnClickListener { load() }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) { load(); true } else false
        }
    }
}
