package app.flashcards.debug

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import app.flashcards.FlashApp
import app.flashcards.data.ai.AiException
import app.flashcards.data.ai.Assistant
import app.flashcards.data.ai.ClaudeClient
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Debug only: translates the same words with several model setups, interleaved, and writes time,
 * tokens and the result of each to files/ai-bench.tsv. Uses the key saved in the app.
 * Start: adb shell am start -n app.flashcards/app.flashcards.debug.AiBenchActivity
 */
class AiBenchActivity : Activity() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val view = TextView(this).apply { text = "Running AI benchmark…"; setPadding(40, 120, 40, 40) }
    setContentView(view)
    val c = (application as FlashApp).container
    val arms =
      listOf(
        // Arms of the current comparison; earlier runs also had "haiku" (model = "claude-haiku-5-5").
        "sonnet" to ClaudeClient(c.apiKeys, maxRetries = 0),
        "sonnet-nothink" to ClaudeClient(c.apiKeys, maxRetries = 0, thinkingOff = true),
      ).map { (name, client) -> name to Assistant(Timed(client), c.prefs) }
    val out = File(filesDir, "ai-bench.tsv")
    scope.launch {
      val decks = c.repository.observeDeckOverviews().first().map { it.deck }
      val words =
        decks.flatMap { d -> c.repository.observeCards(d.id).first().map { d to it } }
          .distinctBy { it.second.front }
          .shuffled(kotlin.random.Random(7))
          .take(WORDS)
      out.writeText("word\tdirection\tarm\tms\tin\tout\ttranslation\talternatives\tnote\tpronunciation\n")
      // One connection warm-up per arm, not recorded, so no arm pays for opening the connection.
      words.firstOrNull()?.let { (d, card) -> for ((_, a) in arms) runCatching { a.translate(card.back, d.back, d.front) } }
      words.forEachIndexed { i, (deck, card) ->
        // Alternate directions; toward the front is the demanding one (article, IPA).
        val (text, from, to) = if (i % 2 == 0) Triple(card.back, deck.back, deck.front) else Triple(card.front, deck.front, deck.back)
        // Rotate the order of the arms so none always goes first.
        val order = arms.indices.map { arms[(it + i) % arms.size] }
        for ((name, a) in order) {
          val line =
            try {
              val t = a.translate(text, from, to)
              val (ms, tin, tout) = Timed.last
              listOf(text, "${from.tag}>${to.tag}", name, ms, tin, tout, t.text, t.alternatives.joinToString(" | "), t.note, t.pronunciation)
            } catch (e: AiException) {
              listOf(text, "${from.tag}>${to.tag}", name, -1, 0, 0, "ERROR ${e.error} ${e.message}", "", "", "")
            }
          withContext(Dispatchers.IO) { out.appendText(line.joinToString("\t") { it.toString().replace('\t', ' ').replace('\n', ' ') } + "\n") }
          Log.i(TAG, line.take(6).joinToString(" "))
        }
        view.text = "Running AI benchmark… ${i + 1}/${words.size}"
      }
      view.text = "Done: ${words.size} words."
      Log.i(TAG, "DONE")
    }
  }

  override fun onDestroy() {
    super.onDestroy()
    scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
  }

  /** Wraps a client to time each request. */
  private class Timed(private val inner: ClaudeClient) : app.flashcards.data.ai.AiClient {
    override suspend fun send(request: app.flashcards.data.ai.AiRequest): String {
      val t0 = System.nanoTime()
      val r = inner.send(request)
      last = Triple((System.nanoTime() - t0) / 1_000_000, inner.lastUsage.first, inner.lastUsage.second)
      return r
    }

    companion object {
      @Volatile var last = Triple(0L, 0L, 0L)
    }
  }

  companion object {
    const val TAG = "FlashBench"
    const val WORDS = 12
  }
}
