package app.flashcards.debug

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import app.flashcards.FlashApp
import app.flashcards.data.ai.AiClient
import app.flashcards.data.ai.AiEffort
import app.flashcards.data.ai.AiException
import app.flashcards.data.ai.AiRequest
import app.flashcards.data.ai.Assistant
import app.flashcards.data.ai.ClaudeClient
import app.flashcards.data.ai.IconStyle
import app.flashcards.domain.model.CardImage
import app.flashcards.ui.components.CardPictureView
import app.flashcards.ui.components.rememberCardPicture
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.FlashType
import app.flashcards.ui.theme.ThemeMode
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Debug only: draws one icon per word at medium and at low effort (interleaved, timed), writes
 * files/icon-bench.tsv and shows the icons side by side for judging. Uses the key saved in the app.
 * Start: adb shell am start -n app.flashcards/app.flashcards.debug.IconBenchActivity
 */
class IconBenchActivity : ComponentActivity() {
  private class Result(val ms: Long, val out: Long, val svg: String?, val error: String?)

  private class Row(val word: String, val style: IconStyle) {
    val results = mutableStateListOf<Pair<AiEffort, Result>>()
  }

  private val rows = mutableStateListOf<Row>()
  private val status = mutableStateOf("Starting…")

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContent { FlashTheme(ThemeMode.Light) { Screen() } }
    val c = (application as FlashApp).container
    val client = ClaudeClient(c.apiKeys, maxRetries = 0)
    val timed = Timed(client)
    val assistant = Assistant(timed, c.prefs)
    val out = File(filesDir, "icon-bench.tsv")
    lifecycleScope.launch {
      val decks = c.repository.observeDeckOverviews().first().map { it.deck }
      val cards =
        decks.flatMap { d -> c.repository.observeCards(d.id).first().map { d to it } }
          .distinctBy { it.second.front }
          .shuffled(kotlin.random.Random(11))
          .take(WORDS)
      out.writeText("word\tstyle\teffort\tms\tout\tsvg_or_error\n")
      // One warm-up so neither arm pays for opening the connection.
      cards.firstOrNull()?.let { (d, card) -> runCatching { assistant.drawIcons(card.front, card.back, d.front, listOf(IconStyle.Minimal), AiEffort.Low) } }
      cards.forEachIndexed { i, (deck, card) ->
        // Each word gets one style, so all four are seen; the arms alternate who goes first.
        val row = Row(card.front, IconStyle.entries[i % IconStyle.entries.size])
        rows += row
        status.value = "Drawing ${i + 1}/${cards.size}…"
        val order = if (i % 2 == 0) listOf(AiEffort.Medium, AiEffort.Low) else listOf(AiEffort.Low, AiEffort.Medium)
        for (effort in order) {
          val result =
            try {
              val icon = assistant.drawIcons(card.front, card.back.ifBlank { card.front }, deck.front, listOf(row.style), effort).first()
              Result(timed.lastMs, timed.lastOut, icon.svg, null)
            } catch (e: AiException) {
              Result(timed.lastMs, timed.lastOut, null, "${e.error} ${e.message}")
            }
          row.results += effort to result
          withContext(Dispatchers.IO) {
            out.appendText(listOf(card.front, row.style.name, effort.name, result.ms, result.out, result.svg ?: "ERROR ${result.error}").joinToString("\t") { it.toString().replace('\t', ' ').replace('\n', ' ') } + "\n")
          }
          Log.i(TAG, "${card.front} ${row.style} $effort ${result.ms} ms ${result.out} out ${result.error ?: ""}")
        }
      }
      status.value = "Done: ${cards.size} words. MEDIUM left, LOW right."
      Log.i(TAG, "DONE")
    }
  }

  @Composable
  private fun Screen() {
    val c = Flash.colors
    Column(Modifier.fillMaxSize().background(c.bg).safeDrawingPadding().padding(16.dp)) {
      Text(status.value, style = FlashType.mono(12f), color = c.ink)
      Row(Modifier.padding(top = 8.dp).fillMaxWidth()) {
        Text("WORD · STYLE", style = FlashType.mono(10f), color = c.muted, modifier = Modifier.weight(1f))
        Text("MEDIUM", style = FlashType.mono(10f), color = c.muted, modifier = Modifier.size(120.dp, 16.dp))
        Text("LOW", style = FlashType.mono(10f), color = c.muted, modifier = Modifier.size(120.dp, 16.dp))
      }
      LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        items(rows) { row ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
              Text(row.word, style = FlashType.body(14f, 600), color = c.ink)
              Text(row.style.label, style = FlashType.mono(10f), color = c.muted)
            }
            for (effort in listOf(AiEffort.Medium, AiEffort.Low)) Cell(row.results.firstOrNull { it.first == effort }?.second)
          }
        }
      }
    }
  }

  @Composable
  private fun Cell(result: Result?) {
    val c = Flash.colors
    Column(Modifier.size(120.dp).padding(4.dp).border(1.dp, c.line), horizontalAlignment = Alignment.CenterHorizontally) {
      Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        val picture = rememberCardPicture(result?.svg?.let { CardImage.Svg(it) })
        when {
          result == null -> Text("…", color = c.muted)
          picture != null -> CardPictureView(picture, 64.dp)
          else -> Text("✕", color = c.again)
        }
      }
      if (result != null) Text("${"%.1f".format(result.ms / 1000.0)} s · ${result.out} t", style = FlashType.mono(10f), color = c.muted, modifier = Modifier.padding(bottom = 4.dp))
    }
  }

  /** Times each request and keeps its output tokens. */
  private class Timed(private val inner: ClaudeClient) : AiClient {
    @Volatile var lastMs = 0L
    @Volatile var lastOut = 0L

    override suspend fun send(request: AiRequest): String {
      val t0 = System.nanoTime()
      try {
        return inner.send(request)
      } finally {
        lastMs = (System.nanoTime() - t0) / 1_000_000
        lastOut = inner.lastUsage.second
      }
    }
  }

  companion object {
    const val TAG = "FlashBench"
    const val WORDS = 8
  }
}
