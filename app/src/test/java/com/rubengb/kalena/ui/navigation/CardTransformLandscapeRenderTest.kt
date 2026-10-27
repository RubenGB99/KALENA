package com.rubengb.kalena.ui.navigation

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** [CardTransformRenderTest] on a tablet held sideways (Rubén's videos of 27-oct): the page wider than tall. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h600dp-land-xxhdpi", application = android.app.Application::class)
class CardTransformLandscapeRenderTest : CardTransformRenderTest() {
    override val outDir = "build/card-frames-land"
}
