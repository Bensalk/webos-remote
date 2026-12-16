package com.bensalk.lgremote.extras

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.bensalk.lgremote.tv.TvManager

/** Runs a scene from a home-screen or app-icon shortcut without opening the app. */
class SceneActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TvManager.init(this)
        val id = intent?.getStringExtra(EXTRA_SCENE)
        val scene = TvManager.automation.scenes().firstOrNull { it.id == id }
        val app = applicationContext
        if (scene == null) {
            Toast.makeText(app, "This scene was deleted", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(app, "Running \"${scene.name}\"…", Toast.LENGTH_SHORT).show()
            TvManager.runSceneInBackground(scene) { ok ->
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(
                        app,
                        if (ok) "\"${scene.name}\" done" else "Couldn't reach the TV. Is it on and on the same Wi-Fi?",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
        finish()
    }

    companion object {
        const val EXTRA_SCENE = "scene_id"
    }
}
