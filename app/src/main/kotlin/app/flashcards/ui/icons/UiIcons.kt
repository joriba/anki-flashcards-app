package app.flashcards.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector

private fun ui(name: String, width: String, body: String): Lazy<ImageVector> = lazy {
  svgToImageVector(
    name,
    """<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="$width" stroke-linecap="square">$body</svg>""",
  )
}

/** Interface icons, copied from the design's inline SVGs (24px grid, square caps). */
object UiIcons {
  val Back by ui("back", "2", """<path d="M15 5l-7 7 7 7"/>""")
  val ChevronDown by ui("chevron-down", "2", """<path d="M6 9l6 6 6-6"/>""")
  val ChevronRight by ui("chevron-right", "2", """<path d="M9 5l7 7-7 7"/>""")
  val Close by ui("close", "2", """<path d="M6 6l12 12M18 6L6 18"/>""")
  val Plus by ui("plus", "1.8", """<path d="M12 5v14M5 12h14"/>""")
  val PlusBold by ui("plus-bold", "2", """<path d="M12 5v14M5 12h14"/>""")
  val Search by ui("search", "2", """<circle cx="10.5" cy="10.5" r="6.5"/><path d="M15.5 15.5L21 21"/>""")
  val Settings by ui(
    "settings", "1.8",
    """<path d="M4 7h9M19 7h1M4 17h1M11 17h9"/><rect x="13.5" y="4.5" width="5" height="5"/><rect x="5.5" y="14.5" width="5" height="5"/>""",
  )
  val Edit by ui("edit", "1.8", """<path d="M4 20h4L19 9l-4-4L4 16v4z"/><path d="M13 7l4 4"/>""")
  val Details by ui("details", "1.8", """<rect x="4" y="3" width="16" height="18"/><path d="M8 8h8M8 12h8M8 16h5"/>""")
  val Chat by ui("chat", "1.8", """<path d="M4 5h16v11H10l-5 4v-4H4z"/>""")
  val Translate by ui("translate", "2", """<path d="M12 4v13M6 12l6 6 6-6"/><path d="M19 3v4M17 5h4"/>""")
  /** [Translate] pointing up: fills the front from the back. */
  val TranslateUp by ui("translate-up", "2", """<path d="M12 20V7M6 12l6-6 6 6"/><path d="M19 17v4M17 19h4"/>""")
  val Send by ui("send", "2", """<path d="M5 12h14M13 6l6 6-6 6"/>""")
  val Folder by ui("folder", "1.8", """<path d="M4 6h6l2 2h8v11H4z"/>""")
  val Camera by ui("camera", "1.8", """<path d="M3 8h4l2-3h6l2 3h4v12H3z"/><circle cx="12" cy="14" r="3.500"/>""")
  val Eye by ui("eye", "1.8", """<path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>""")

  /** Placeholder for a card photo (also used while no image is chosen). */
  val Image by lazy {
    svgToImageVector(
      "image",
      """<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="square" stroke-linejoin="miter"><rect x="4" y="4" width="16" height="16"/><circle cx="9" cy="9" r="1.500"/><path d="M4 16l5-5 4 4 3-3 4 4"/></svg>""",
    )
  }
}
