package app.flashcards.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.flashcards.R
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiStatus
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType

/** "ONLINE · CLAUDE" with a green dot, or why AI is off. */
@Composable
fun AiStatusDot(status: AiStatus, modifier: Modifier = Modifier) {
  val c = Flash.colors
  StatusDot(
    stringResource(
      when (status) {
        AiStatus.Ready -> R.string.ai_status_ready
        AiStatus.NoKey -> R.string.editor_ai_off_status
        AiStatus.OfflineOnly -> R.string.ai_status_offline_only
        AiStatus.NoConnection -> R.string.ai_status_no_connection
        AiStatus.NeedsWifi -> R.string.ai_status_needs_wifi
      }
    ),
    modifier,
    dotColor = if (status == AiStatus.Ready) c.know else c.muted,
    style = FlashType.mono(11f),
  )
}

@Composable
fun aiErrorText(error: AiError): String =
  stringResource(
    when (error) {
      AiError.NoKey -> R.string.ai_error_no_key
      AiError.BadKey -> R.string.ai_error_bad_key
      AiError.RateLimited -> R.string.ai_error_rate_limited
      AiError.NoCredits -> R.string.ai_error_no_credits
      AiError.Unavailable -> R.string.ai_error_unavailable
      AiError.Network -> R.string.ai_error_network
      AiError.Refused -> R.string.ai_error_refused
      AiError.BadReply -> R.string.ai_error_bad_reply
      AiError.Other -> R.string.ai_error_other
    }
  )
