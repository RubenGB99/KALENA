package com.rubengb.kalena.ui.material

/** The player on a tablet held sideways (3.9.0: pictures of Kalena's own look). */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PlayerShotsTablet : PlayerShots() {
    override val tablet = true
}

/** Kalena's look in the light theme (3.9.0). */
class LibraryShotsLight : LibraryShots() { override val lightTheme = true }
class PageShotsLight : PageShots() { override val lightTheme = true }
