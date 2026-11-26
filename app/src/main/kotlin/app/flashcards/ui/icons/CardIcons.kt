package app.flashcards.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector

private const val LINE_ICON_ATTRS =
  """viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="square" stroke-linejoin="miter""""

private fun lineIcon(body: String) = "<svg $LINE_ICON_ATTRS>$body</svg>"

/** Coarse group, used to suggest related icons in the picker. */
enum class IconGroup {
  Animal,
  Nature,
  Food,
  Place,
  Object,
}

/**
 * The built-in image library for cards. SVG sources are copied verbatim from the design.
 * [tags] are searched in both English and German.
 */
enum class CardIcon(val key: String, val group: IconGroup, val tags: List<String>, val svg: String) {
  Butterfly(
    "butterfly", IconGroup.Animal, listOf("butterfly", "schmetterling", "insect", "wings", "falter"),
    lineIcon(
      """<path d="M12 12C9 4 3 4 3 9c0 3 4 4 9 3z"/><path d="M12 12C8 13 5 18 8 20c2 1 4-3 4-8z"/><path d="M12 12c3-8 9-8 9-3 0 3-4 4-9 3z"/><path d="M12 12c4 1 7 6 4 8-2 1-4-3-4-8z"/><path d="M12 9v9M12 9L10 5M12 9l2-4"/>"""
    ),
  ),
  Bug(
    "bug", IconGroup.Animal, listOf("bug", "beetle", "käfer", "insect"),
    lineIcon(
      """<ellipse cx="12" cy="14" rx="4.5" ry="6"/><circle cx="12" cy="6.5" r="2"/><path d="M12 8v12M7.5 11L4 9M7.5 15H4M7.5 18l-2.5 3M16.5 11L20 9M16.5 15H20M16.5 18l2.5 3"/>"""
    ),
  ),
  Bird(
    "bird", IconGroup.Animal, listOf("bird", "vogel", "animal", "wings"),
    lineIcon(
      """<path d="M3 14c3 0 5-5 10-5 3 0 4 2 4.5 3l3.5 1-3.5 1c-.5 4-4.500 6-8.500 4-2-1-4-2-6-4z"/><circle cx="15" cy="11.2" r=".6"/>"""
    ),
  ),
  Feather(
    "feather", IconGroup.Animal, listOf("feather", "feder", "wings", "light"),
    lineIcon("""<path d="M20 4c-8 0-14 5-14 12l-2 4 4-2c7 0 12-6 12-14z"/><path d="M8 16l7-7"/>"""),
  ),
  Flower(
    "flower", IconGroup.Nature, listOf("flower", "blume", "plant", "garden"),
    lineIcon(
      """<circle cx="12" cy="5.5" r="3"/><circle cx="18.2" cy="10" r="3"/><circle cx="15.8" cy="17.3" r="3"/><circle cx="8.2" cy="17.3" r="3"/><circle cx="5.8" cy="10" r="3"/><circle cx="12" cy="12" r="2"/>"""
    ),
  ),
  Leaf(
    "leaf", IconGroup.Nature, listOf("leaf", "blatt", "plant", "nature", "sustainability", "nachhaltigkeit"),
    lineIcon("""<path d="M5 19C5 10 11 5 20 4c0 9-5 15-15 15z"/><path d="M5 19L14 10"/>"""),
  ),
  Sun(
    "sun", IconGroup.Nature, listOf("sun", "sonne", "summer", "sommer", "weather"),
    lineIcon(
      """<circle cx="12" cy="12" r="4"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2"/>"""
    ),
  ),
  Apple(
    "apple", IconGroup.Food, listOf("apple", "apfel", "fruit", "food"),
    lineIcon(
      """<path d="M12 8C9 6 4 8 5 14c1 5 4 7 7 5 3 2 6 0 7-5 1-6-4-8-7-6z"/><path d="M12 8c0-3 1.500-4.500 3-5"/>"""
    ),
  ),
  House(
    "house", IconGroup.Place, listOf("house", "haus", "home", "heimat", "building"),
    lineIcon("""<path d="M4 11l8-7 8 7v9H4z"/><path d="M10 20v-5h4v5"/>"""),
  ),
  Window(
    "window", IconGroup.Place, listOf("window", "fenster", "building"),
    lineIcon("""<rect x="4" y="4" width="16" height="16"/><path d="M12 4v16M4 12h16"/>"""),
  ),
  Road(
    "road", IconGroup.Place, listOf("road", "street", "straße", "strasse"),
    lineIcon("""<path d="M8 3L5 21M16 3l3 18M12 5v3M12 11v3M12 17v3"/>"""),
  ),
  Key(
    "key", IconGroup.Object, listOf("key", "schlüssel", "object"),
    lineIcon("""<circle cx="8" cy="12" r="3.5"/><path d="M11.5 12H21M18 12v3M15 12v2"/>"""),
  );

  /** Upper-case label shown under tiles in the picker (e.g. "BUTTERFLY"). */
  val label: String get() = key.uppercase()

  val vector: ImageVector by lazy { svgToImageVector(key, svg) }

  fun matches(query: String): Boolean {
    val q = query.trim().lowercase()
    return q.isEmpty() || key.contains(q) || tags.any { it.contains(q) }
  }

  companion object {
    fun fromKey(key: String?): CardIcon? = entries.firstOrNull { it.key == key }
  }
}
