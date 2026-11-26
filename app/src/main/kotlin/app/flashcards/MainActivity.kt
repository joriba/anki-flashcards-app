package app.flashcards

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import app.flashcards.ui.components.ComponentGallery
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      FlashTheme {
        Box(Modifier.fillMaxSize().background(Flash.colors.bg)) {
          ComponentGallery(Modifier.safeDrawingPadding())
        }
      }
    }
  }
}
