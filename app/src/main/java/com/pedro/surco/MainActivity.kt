package com.pedro.surco

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.pedro.surco.data.FAVORITES_PLAYLIST_ID
import com.pedro.surco.ui.SurcoRoot
import com.pedro.surco.ui.theme.Bg
import com.pedro.surco.ui.theme.SurcoTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        handleOpenIntent(intent)
        setContent {
            SurcoTheme {
                Box(Modifier.fillMaxSize().background(Bg)) {
                    SurcoRoot()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenIntent(intent)
    }

    /** Atajos estáticos del lanzador y enlaces surco://... */
    private fun handleOpenIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (!data.scheme.equals("surco", ignoreCase = true)) return
        val app = application as SurcoApp
        val host = data.host?.lowercase().orEmpty()
        when (host) {
            "favorites" -> app.requestOpen(OpenRequest.Playlist(FAVORITES_PLAYLIST_ID))
            "shuffle" -> app.requestOpen(OpenRequest.ShuffleAll)
            "stats" -> app.requestOpen(OpenRequest.Stats)
            "playlist" -> data.lastPathSegment?.takeIf { it.isNotBlank() }?.let { app.requestOpen(OpenRequest.Playlist(it)) }
            "smart" -> data.lastPathSegment?.takeIf { it.isNotBlank() }?.let { app.requestOpen(OpenRequest.SmartPlaylist(it)) }
            "mix" -> data.lastPathSegment?.takeIf { it.isNotBlank() }?.let { app.requestOpen(OpenRequest.Mix(it)) }
        }
    }
}
