package app.flashcards.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import app.flashcards.R
import app.flashcards.domain.srs.Grade
import app.flashcards.domain.stats.DayStats
import app.flashcards.ui.components.FlashTopBar
import app.flashcards.ui.components.MonoLabel
import app.flashcards.ui.components.SegmentedRow
import app.flashcards.ui.components.TopBarTitle
import app.flashcards.ui.components.dashedBorder
import app.flashcards.ui.components.rules
import app.flashcards.ui.review.Swipe
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class StatsActions(val onBack: () -> Unit = {}, val onSelect: (LocalDate) -> Unit = {})

@Composable
fun StatsScreen(state: StatsUiState, actions: StatsActions, modifier: Modifier = Modifier) {
  val c = Flash.colors
  val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
  Column(modifier.fillMaxSize().background(c.bg)) {
    FlashTopBar(onBack = actions.onBack, backDescription = stringResource(R.string.back)) {
      TopBarTitle(stringResource(R.string.stats_title))
      if (state is StatsUiState.Ready) {
        Text(state.deck.name.uppercase(locale), style = FlashType.mono(11f), color = c.muted, maxLines = 1)
      }
    }
    if (state !is StatsUiState.Ready) return@Column

    DayPicker(state, locale, actions.onSelect)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
      Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
        Text(
          dayTitle(state.selected, state.today, locale),
          style = FlashType.display(34f, 500, -1.4f, lineHeight = 1.05f),
          color = c.ink,
          modifier = Modifier.semantics { heading() },
        )
        MonoLabel(daySubtitle(state, locale), Modifier.padding(top = 6.dp), style = FlashType.mono(11f, 0.6f))
      }
      when (val content = state.content) {
        is DayContent.Studied -> Studied(content.stats)
        is DayContent.Upcoming -> Upcoming(content.scheduled)
      }
    }
  }
}

@Composable
private fun DayPicker(s: StatsUiState.Ready, locale: Locale, onSelect: (LocalDate) -> Unit) {
  val c = Flash.colors
  val label = stringResource(R.string.stats_day)
  SegmentedRow(
    count = s.week.size,
    selectedIndex = s.week.indexOf(s.selected),
    onSelect = { onSelect(s.week[it]) },
    modifier = Modifier.semantics { contentDescription = label }.rules(c.line, bottom = true),
    outline = Color.Transparent,
    divider = c.line,
    height = 60.dp,
  ) { i, selected, color ->
    val day = s.week[i]
    val fg = if (!selected && day.isAfter(s.today)) c.muted else color
    val spoken = longDate(day, locale)
    Column(
      // Merges into the selectable cell, which then reads as the full date.
      Modifier.semantics { contentDescription = spoken },
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).uppercase(locale).trimEnd('.'), style = FlashType.mono(11f), color = fg)
      Text(day.dayOfMonth.toString(), style = FlashType.mono(15f, weight = 500), color = fg)
    }
  }
}

/** "Monday 23 Nov" in the user's language. */
fun longDate(day: LocalDate, locale: Locale): String =
  day.format(DateTimeFormatter.ofPattern("EEEE d MMM", locale)).replace(".", "")

/** "Today", "Tomorrow" or the date. */
@Composable
private fun dayTitle(day: LocalDate, today: LocalDate, locale: Locale): String =
  when (day) {
    today -> stringResource(R.string.stats_today)
    today.plusDays(1) -> stringResource(R.string.stats_tomorrow)
    else -> longDate(day, locale)
  }

@Composable
private fun daySubtitle(s: StatsUiState.Ready, locale: Locale): String {
  val date = longDate(s.selected, locale).uppercase(locale)
  return when (val content = s.content) {
    is DayContent.Studied -> {
      val counts = stringResource(R.string.stats_cards_minutes, content.stats.reviews, content.stats.minutes)
      if (s.selected == s.today) "$date · $counts" else counts
    }
    is DayContent.Upcoming -> if (s.selected == s.today.plusDays(1)) date else stringResource(R.string.stats_upcoming)
  }
}

@Composable
private fun Studied(stats: DayStats) {
  val c = Flash.colors
  Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp).fillMaxWidth().border(1.dp, c.line)) {
    StatCell(stats.reviews.toString(), stringResource(R.string.stats_cards), Modifier.weight(1f))
    StatCell(stats.minutes.toString(), stringResource(R.string.stats_minutes), Modifier.weight(1f).rules(c.line, start = true))
    StatCell(
      stats.recalledPercent?.let { stringResource(R.string.stats_percent, it) } ?: "—",
      stringResource(R.string.stats_recalled),
      Modifier.weight(1f).rules(c.line, start = true),
    )
  }

  Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp)) {
    MonoLabel(stringResource(R.string.stats_how_graded))
    val order = listOf(Grade.Know, Grade.Again, Grade.Hard, Grade.Easy)
    // Proportional bar; empty days show just the hairline track.
    Row(Modifier.padding(top = 10.dp).fillMaxWidth().height(10.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
      if (stats.reviews == 0) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line).align(Alignment.CenterVertically))
      } else {
        for (g in order) {
          val n = stats.byGrade[g] ?: 0
          if (n > 0) Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(Swipe.forGrade(g).color(c)))
        }
      }
    }
    Column(Modifier.padding(top = 10.dp).rules(c.line, top = true)) {
      for (g in order) {
        val swipe = Swipe.forGrade(g)
        Row(
          Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).rules(c.line, bottom = true).semantics(mergeDescendants = true) {},
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Text(swipe.glyph, style = FlashType.body(20f), color = swipe.color(c), modifier = Modifier.width(24.dp))
          Text(gradeName(g), style = FlashType.body(15f, 600), color = c.ink, modifier = Modifier.weight(1f))
          Text((stats.byGrade[g] ?: 0).toString(), style = FlashType.display(24f, 500, -0.8f), color = c.ink)
        }
      }
    }
  }

  Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp).fillMaxWidth().border(1.dp, c.line)) {
    MixCell(stringResource(R.string.home_new), stats.newCount, Modifier.weight(1f))
    MixCell(stringResource(R.string.home_learn), stats.learnCount, Modifier.weight(1f).rules(c.line, start = true))
    MixCell(stringResource(R.string.home_review), stats.reviewCount, Modifier.weight(1f).rules(c.line, start = true))
  }
}

@Composable
private fun gradeName(g: Grade) =
  stringResource(
    when (g) {
      Grade.Know -> R.string.review_grade_know
      Grade.Again -> R.string.review_grade_again
      Grade.Hard -> R.string.review_grade_hard
      Grade.Easy -> R.string.review_grade_easy
    }
  )

@Composable
private fun StatCell(value: String, label: String, modifier: Modifier) {
  Column(modifier.padding(14.dp).semantics(mergeDescendants = true) {}) {
    Text(value, style = FlashType.display(32f, 500, -1f), color = Flash.colors.ink)
    MonoLabel(label, Modifier.padding(top = 4.dp), style = FlashType.mono(10f, 0.6f))
  }
}

@Composable
private fun MixCell(label: String, count: Int, modifier: Modifier) {
  Row(modifier.padding(horizontal = 12.dp, vertical = 10.dp).semantics(mergeDescendants = true) {}) {
    Text(label, style = FlashType.mono(11f), color = Flash.colors.muted)
    Text(" $count", style = FlashType.mono(11f), color = Flash.colors.ink)
  }
}

@Composable
private fun Upcoming(scheduled: Int) {
  val c = Flash.colors
  Column(
    Modifier
      .padding(start = 20.dp, end = 20.dp, top = 20.dp)
      .fillMaxWidth()
      .dashedBorder(c.muted)
      .padding(horizontal = 16.dp, vertical = 24.dp)
      .semantics(mergeDescendants = true) {}
  ) {
    Text(scheduled.toString(), style = FlashType.display(48f, 500, -2f, lineHeight = 1f), color = c.ink)
    MonoLabel(stringResource(R.string.stats_come_back), Modifier.padding(top = 8.dp))
    Text(
      stringResource(R.string.stats_future_note),
      style = FlashType.body(14f, lineHeight = 1.5f),
      color = c.muted,
      modifier = Modifier.padding(top = 12.dp),
    )
  }
}
