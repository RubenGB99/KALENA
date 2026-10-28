package com.rubengb.kalena.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Inmersivo's design language (Rubén's reform of 27-oct: «la estética One UI y la portada circular
 * del mini son un poco del pasado»). Every time, curve, scale and radius of the reform is here, so
 * they can be tuned in one place and the rest of Inmersivo (phase 2) can use them. Only Inmersivo
 * reads these: Galaxy keeps its own values (Jorge's rule of 16-oct).
 *
 * Springs follow iOS (WWDC23 «Animate with springs»): a spring is described by its duration
 * (response) and bounce; Compose's stiffness is (2π / response)² and its damping ratio 1 − bounce.
 * Apple's `.smooth` (0.5 s, no bounce) is the default here: critically damped, nothing overshoots.
 */
object ImmersiveMotion {
    /** iOS `.smooth`: response 0.5 s, bounce 0 → (2π / 0.5)² ≈ 158. */
    const val SMOOTH_STIFFNESS = 158f

    /** A quicker spring for small things (response 0.35 s, bounce 0 → (2π / 0.35)² ≈ 322). */
    const val QUICK_STIFFNESS = 322f

    fun <T> smooth(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 1f, stiffness = SMOOTH_STIFFNESS, visibilityThreshold = visibilityThreshold)

    fun <T> quick(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 1f, stiffness = QUICK_STIFFNESS, visibilityThreshold = visibilityThreshold)

    /** iOS's ease-in-out (UIView.AnimationCurve.easeInOut): fades and dissolves. */
    val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

    /** iOS's ease-out: things settling (a fade ending, a pill opening). */
    val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

    // ── Cover (§3) ──────────────────────────────────────────────────────────────────────────────
    /** Change of song: the cover leaving grows to this and fades… */
    const val COVER_OUT_SCALE = 1.08f

    /** …while the new one comes from this to 1. */
    const val COVER_IN_SCALE = 0.94f

    /** How long the dissolve between two covers takes. */
    const val COVER_CHANGE_MS = 420

    /** The new cover is fully opaque by this share of the dissolve (it never shows a hole). */
    const val COVER_IN_OPAQUE_AT = 0.6f

    /** Paused, the cover sinks to this… */
    const val PAUSED_SCALE = 0.97f

    /** …and keeps this much of its shadow. */
    const val PAUSED_SHADOW = 0.1f

    // ── Title and artist (§4) ───────────────────────────────────────────────────────────────────
    /** The old texts fade out in this… */
    const val TEXT_OUT_MS = 180

    /** …and the new title fades in, starting this much later… */
    const val TEXT_IN_DELAY = 120
    const val TEXT_IN_MS = 300

    /** …and the artist this much after the title. */
    const val ARTIST_DELAY = 60

    // ── Background (§2) ─────────────────────────────────────────────────────────────────────────
    /** The background of the next song comes in with this long fade. */
    const val BACKDROP_CHANGE_MS = 1_200

    /** On pause the background's drift brakes over this, and gets going again over [BACKDROP_START_MS]. */
    const val BACKDROP_BRAKE_MS = 1_800
    const val BACKDROP_START_MS = 1_200

    /** «Reducir movimiento»: a short fade instead of anything that moves or scales. */
    const val CALM_FADE_MS = 160

    // ── Progress bar and controls (§5) ──────────────────────────────────────────────────────────
    // Measured on Apple's own screenshots of Music's Now Playing (support.apple.com, «Use the music
    // player controls» and «Queue up your music», 490 × 1008 px, screen 445 px = 393 pt), see TECNICO.
    /** A pressed button shrinks to this… */
    const val PRESS_SCALE = 0.9f

    /** …while a see-through circle lights up behind it in this and fades in [FLASH_OUT_MS] when let go. */
    const val FLASH_IN_MS = 90
    const val FLASH_OUT_MS = 320

    /** How lit that circle is at most. */
    const val FLASH_ALPHA = 0.16f

    /** Play/pause: how long its symbol takes to morph into the other (not measured). */
    const val PLAY_MORPH_MS = 300

    /** What is on: its light circle fades in growing from this (asked for in the brief; not measured). */
    const val GLASS_BOX_FROM = 0.8f

    /** Previous / next: how long the triangles take to move one step the way of the jump (not measured). */
    const val SKIP_MOVE_MS = 300

    /**
     * The bar grows with UIKit's spring of 0.25 s and shrinks back with one of 0.5 s, both without
     * bounce (as SliderControl, an open recreation of Music's slider): (2π / 0.25)² ≈ 632.
     */
    const val BAR_GROW_STIFFNESS = 632f
    // ── Bottom row (§6) ─────────────────────────────────────────────────────────────────────────
    /** The output's name fades in and out over this (not measured: a short fade). */
    const val OUTPUT_NAME_MS = 220

    // ── Lyrics and queue (§7) ───────────────────────────────────────────────────────────────────
    /**
     * With the lyrics open, the controls fade and slide away (and back) over this, with [EaseInOut];
     * the lyrics' room never changes, so no line moves. Not measured: iOS's usual 0.35 s.
     */
    const val LYRICS_CHROME_MS = 350

    // ── Mini-player (§9) ────────────────────────────────────────────────────────────────────────
    /**
     * Móvil's folded tab bar keeps play in the mini-player and «next» goes: it is gone by this share
     * of the fold (fading, ease-out, and shrinking to [MINI_NEXT_GONE_SCALE] from its centre), before
     * its room has narrowed much, so it is never seen cut by an edge. Not measured (no recording of
     * Apple's folding): a quick fade, as the rest of the reform's.
     */
    const val MINI_NEXT_GONE_AT = 0.35f
    const val MINI_NEXT_GONE_SCALE = 0.85f
}

/** Inmersivo's shapes and sizes (the reform's radii; [KalenaShapes] keeps the rest of Kalena's). */
object ImmersiveShapes {
    // ── Mini-player (§9) ────────────────────────────────────────────────────────────────────────
    // Measured on Apple's own screenshots of Music's MiniPlayer (support.apple.com): «Use the music
    // player controls on iPhone» (814 × 1008 px, screen 445.5 px = 393 pt, 1 pt = 1.134 px) for Móvil
    // and «Play music on iPad» (665 × 931 px, screen 598 px = 820 pt, 1 pt = 0.729 px) for Tablet.
    // The glass is a capsule (radius half its height), as Apple's (Rubén chose it on 27-oct over the
    // brief's 14 dp); its height and corners come from the mini-player's own size.
    /** Móvil: 48.5 pt tall (Rubén, 27-oct: «48 dp, como Apple»); Tablet: Apple's iPad one is 65.8 pt. */
    val MINI_HEIGHT_PHONE = 48.dp
    val MINI_HEIGHT_TABLET = 64.dp

    /** The cover: a rounded square, 30 pt with ≈ 5 pt corners (iPhone), 46.6 pt with ≈ 5.5 pt (iPad). */
    val MINI_ART_PHONE = 30.dp
    val MINI_ART_TABLET = 46.dp
    val MINI_ART_RADIUS_PHONE = 5.dp
    val MINI_ART_RADIUS_TABLET = 5.5.dp

    /**
     * From the capsule's start to the cover: 17 pt (iPhone). The iPad has its buttons there, so the
     * Tablet one keeps the iPhone's share of the height (17 / 48.5 × 64 ≈ 22).
     */
    val MINI_ART_START_PHONE = 17.dp
    val MINI_ART_START_TABLET = 22.dp

    /**
     * From the cover to the texts: the first letter's ink starts 7.9 pt after the cover in Apple's;
     * with Kalena's font (Figtree) that is this gap (measured on MiniRenderTest's drawing).
     */
    val MINI_TEXT_GAP = 7.1.dp

    /**
     * Title (semibold) and artist (regular), both in the text colour. Sized so their capitals are as
     * tall as Apple's in Figtree, Kalena's font: the title's «C» 9.7 pt, the artist's «H» 8.8 pt
     * (iPhone; measured on MiniRenderTest's drawing). The iPad's are 11.0 and 9.6 pt (1.13 and 1.09 ×
     * the iPhone's; its screenshot is coarser, 1 px = 1.37 pt).
     */
    val MINI_TITLE_PHONE = 13.5.sp
    val MINI_ARTIST_PHONE = 12.75.sp
    val MINI_TITLE_TABLET = 15.25.sp
    val MINI_ARTIST_TABLET = 13.9.sp

    /** Title and artist as one block: Apple's runs 24.7 pt from the title's capitals to the artist's descenders. */
    const val MINI_LINE_HEIGHT = 1.2f

    /** Pause: 15 × 19.4 pt (iPhone), 24.7 × 32.9 pt (iPad); no circle behind it. */
    val MINI_PLAY_PHONE = 19.5.dp
    val MINI_PLAY_TABLET = 33.dp

    /**
     * The mini's pause is a little wider than Now Playing's (SF Symbols at a small size): each bar
     * 0.30 of the height and 0.14 between them (iPhone 5.87 and 2.71 of 19.4 pt; iPad 9.9 and 4.6 of
     * 32.9 pt), against 0.29 and 0.156 in Now Playing.
     */
    const val MINI_PAUSE_BAR = 0.30f
    const val MINI_PAUSE_GAP = 0.14f

    /** Next: 24.7 × 14.1 pt (iPhone), 28.8 × 16.4 pt (iPad). */
    val MINI_NEXT_W_PHONE = 25.dp
    val MINI_NEXT_H_PHONE = 14.dp
    val MINI_NEXT_W_TABLET = 29.dp
    val MINI_NEXT_H_TABLET = 16.5.dp

    /**
     * Where «next» is: its centre 28.7 pt from the capsule's end (iPhone; Tablet the same share of the
     * height, ≈ 38), and pause 44.5 pt before it (the same in the iPhone and the iPad screenshots).
     */
    val MINI_NEXT_FROM_END_PHONE = 28.7.dp
    val MINI_NEXT_FROM_END_TABLET = 38.dp
    val MINI_BUTTON_STEP = 44.5.dp

    /** Each button's touch area (the HIG's minimum hit target, 44 pt). */
    val MINI_TOUCH = 44.dp

    /**
     * Cover, texts and buttons sit a little below the capsule's middle in Apple's: their middle is at
     * this share of the height from the top (iPhone 25.1 of 48.5 pt = 0.518 for the three of them;
     * iPad 35.0 of 65.8 pt = 0.53, coarser).
     */
    const val MINI_CONTENT_CENTRE = 0.52f

    /**
     * What is on (shuffle, repeat, lyrics, queue): a light circle behind it and the icon dark, as
     * Music's Playing Next button when open (measured: 38.5 pt across, white at ≈ 54 % over the
     * background, the icon black at ≈ 78 %).
     */
    val ON_CIRCLE = 38.5.dp
    const val ON_FILL = 0.54f
    const val ON_ICON_ALPHA = 0.78f

    /** The progress bar: 7 pt at rest (measured) and 12 pt while touched (SliderControl)… */
    val BAR_THIN = 7.dp
    val BAR_THICK = 12.dp

    /**
     * …stretching this much to each side while the times move aside by [TIMES_SHIFT] (asked for in
     * the brief; not measured: no recording of it was found).
     */
    val BAR_STRETCH = 4.dp
    val TIMES_SHIFT = 4.dp

    /** The part still to play: white at 27 % (measured). */
    const val BAR_REST_ALPHA = 0.27f

    /** The bar's times: 12 sp (cap height 8.8 pt measured), white at ≈ 50 % at rest, white while touched. */
    const val TIMES_ALPHA = 0.5f
    val TIMES_SIZE = 12.sp

    /** Bar, title and controls: 32 pt from the screen's edges (measured; Kalena's player uses 24 dp). */
    val SIDE_MARGIN = 32.dp

    /** Previous / next: two rounded triangles, 39 × 22 pt; play / pause 40 pt tall (pause 29 pt wide). */
    val SKIP_GLYPH_W = 39.dp
    val SKIP_GLYPH_H = 22.dp
    val PLAY_GLYPH_H = 40.dp
    val SKIP_TOUCH = 64.dp
    val PLAY_TOUCH = 76.dp

    /** Previous and next sit this share of the row's width from its middle (107 of 329 pt). */
    const val SKIP_OFFSET = 0.325f

    /** The bottom row's icons sit this share of the row's width from its middle (114.5 of 329 pt). */
    const val ROW_OFFSET = 0.348f

    /** Every icon of the bottom row (§6), the same size. */
    val ROW_ICON = 24.dp

    /** The output's name under its icon: 11 sp, white at ≈ 80 %, 9 pt under the button's circle (measured). */
    val OUTPUT_NAME_SIZE = 11.sp
    const val OUTPUT_NAME_ALPHA = 0.8f
    val OUTPUT_NAME_GAP = 9.dp

    /** …at most this wide (Music's «Danny's AirPods Pro» is 117 pt; a third of a 393 pt screen). */
    val OUTPUT_NAME_MAX = 131.dp

    /** Room kept under the bottom row for that name: it ends 4 dp + its line (≈ 14 dp) below the row. */
    val OUTPUT_NAME_ROOM = 18.dp

    /** With the lyrics open, how far the controls slide down as they fade away (not measured). */
    val LYRICS_CHROME_SLIDE = 16.dp

    // ── Queue (§7) ──────────────────────────────────────────────────────────────────────────────
    // Measured on Apple's screenshot of Music's queue (support.apple.com, «Queue up your music»,
    // 490 × 1008 px, screen 445 px = 393 pt), see TECNICO.
    /** Shuffle, repeat and autoplay: pills 38 pt tall, 13 pt apart, filling the row between the margins. */
    val QUEUE_PILL_HEIGHT = 38.dp
    val QUEUE_PILL_GAP = 13.dp

    /** A pill's glass: white at 11 % off; on, white at 62 % with its icon black at 65 %. */
    const val QUEUE_PILL_OFF = 0.11f
    const val QUEUE_PILL_ON = 0.62f
    const val QUEUE_PILL_ON_ICON = 0.65f

    /** The pill's icon: its drawing ≈ 19 pt wide (a 26 dp Material icon draws it so). */
    val QUEUE_PILL_ICON = 26.dp

    /** Each song: cover 48 pt, 13 pt to its text, 58 pt from one row to the next. */
    val QUEUE_ART = 48.dp
    val QUEUE_TEXT_GAP = 13.dp
    val QUEUE_ROW_PAD = 5.dp

    /** Title 17 pt in white, artist 13 pt in white at 68 % (measured from their letters' height). */
    val QUEUE_TITLE_SIZE = 17.sp
    val QUEUE_ARTIST_SIZE = 13.sp
    const val QUEUE_ARTIST_ALPHA = 0.68f

    /** «Queue» and «AutoPlay» headings 17 pt; «Clear» and AutoPlay's line under it at ≈ 55–70 %. */
    val QUEUE_HEADING_SIZE = 17.sp
    const val QUEUE_ACTION_ALPHA = 0.55f
    const val QUEUE_NOTE_ALPHA = 0.7f

    /** The songs autoplay brings show at 43 % (they are not in the queue yet). */
    const val QUEUE_AUTOPLAY_ALPHA = 0.43f

    /** The handle: three lines 21 pt wide and 1.3 pt thick, 4.9 pt apart, white at 28 %. */
    val HANDLE_WIDTH = 21.dp
    val HANDLE_LINE = 1.3.dp
    val HANDLE_GAP = 4.9.dp
    const val HANDLE_ALPHA = 0.28f
}

/**
 * Inicio in Inmersivo (Rubén chose design A on 27-oct, «como Apple Music»). Measured on Apple's own
 * screenshot of Music's Home (support.apple.com, «Get personalized recommendations in Music on
 * iPhone», 490 × 1008 px, screen 445.5 px = 393 pt), see TECNICO.
 */
object ImmersiveHome {
    /** Everything 20 pt from the screen's sides (titles 20.7–21.6 pt, cards 19.8 pt). */
    val MARGIN = 20.dp

    /** Section titles: 20 pt bold (cap height 14.1 pt measured). */
    val SECTION_TITLE = 20.sp

    /** From a section title's capitals to its cards: 17.6 pt (both sections measured alike). */
    val TITLE_TO_CARDS = 17.6.dp

    /** From the end of a section's cards to the next title's capitals: 37.1 pt. */
    val SECTION_GAP = 37.1.dp

    /** «Tus mezclas»: big cards 241.7 × 322.9 pt with ≈ 14 pt corners, 10.6 pt apart. */
    val FEATURED_WIDTH = 242.dp
    val FEATURED_HEIGHT = 323.dp
    val FEATURED_RADIUS = 14.dp
    val FEATURED_GAP = 10.6.dp

    /** The other shelves: covers of 157 pt with ≈ 6 pt corners, 11.5 pt apart (the third one peeks in). */
    val SHELF_WIDTH = 157.dp
    val SHELF_RADIUS = 6.dp
    val SHELF_GAP = 11.5.dp

    /** Under each cover, title and subtitle at 13 pt (cap height 8.8 pt measured on Apple's library). */
    val SHELF_TEXT = 13.sp

    /** From the cover to its title: not measured (on Apple's screenshot the mini-player covers it). */
    val SHELF_TEXT_GAP = 7.dp
}

/**
 * Inmersivo's Biblioteca (design A + B, Rubén 27-oct), measured on Apple's iPhone Library
 * (support.apple.com, 393 pt wide; tools/medir_animacion.py style, pixel by pixel).
 */
object ImmersiveLibrary {
    /** Large title: 34 pt bold («Library»'s L: 23.8 pt of capital). */
    val TITLE = 34.sp

    /** The title row is the toolbar's height: the title's capitals centre on its 44 pt pill (79.8 / 79.4 pt). */
    val HEADER_HEIGHT = 44.dp

    /** The header starts this far under the status bar (the pill at 57.3 pt, the safe area at 59). */
    val HEADER_TOP = 2.dp

    /** From the title's capitals to the pins: 29.6 pt (91.7 → 121.3). */
    val TITLE_TO_PINS = 29.6.dp

    /**
     * Pins: as many columns as fit tiles of at least 110 pt, 11.5 pt apart, between the 20 pt margins
     * (Apple: three of 110 pt on 393 pt), with ≈ 7 pt corners; an artist's is round.
     */
    val PIN_MIN = 110.dp
    val PIN_GAP = 11.5.dp
    val PIN_RADIUS = 7.dp

    /** A pin's name, centred, its capitals 6.7 pt under the tile (13 pt, as the shelves). */
    val PIN_TEXT_GAP = 4.dp

    /** From a row of pins' names to the next tiles: 22.9 pt (capitals 247.0 → 269.9). */
    val PIN_ROW_GAP = 22.9.dp

    /** From the last pins' names (capitals) to the first section's capitals: 47.6 pt. */
    val PINS_TO_LIST = 47.6.dp

    /** The list of sections: rows of 52.06 pt, icon centred at 31.7 pt, label and separator from 61.3 pt. */
    val ROW_HEIGHT = 52.06.dp
    /** Apple's glyphs are ≈ 22 pt; Material's leave ≈ 2 dp around theirs in the box. */
    val ROW_ICON = 26.dp
    val ROW_ICON_CENTRE = 31.7.dp
    val ROW_TEXT_START = 61.3.dp

    /** Label 17 pt («Playlists»' P: 11.5 pt of capital, Figtree's 0.7 gives 11.9 at 17, 11.55 at 16.5). */
    val ROW_TEXT = 16.5.sp

    /** The separator and the chevron end 16.8 and 22.9 pt from the right edge. */
    val ROW_SEPARATOR_END = 16.8.dp
    val ROW_CHEVRON_END = 22.9.dp
    /** The chevron's arrow: 10.6 pt high, 6.2 wide. */
    val ROW_CHEVRON = 10.6.dp

    /** From the last separator to «Añadido recientemente»'s capitals: 31 pt (681.9 → 712.9). */
    val LIST_TO_RECENT = 31.dp

    /** «Añadido recientemente»: as many columns as fit 160 pt, 11.5 pt apart (Apple: two on 393 pt). */
    val RECENT_MIN = 160.dp
    const val RECENT_ROWS = 4

    /** The section pages' pills (design B): 36 pt high, 8 pt apart, 14 pt under the title's line. */
    val PILL_HEIGHT = 36.dp
    val PILL_GAP = 8.dp
    val PILL_PADDING = 16.dp
    val PILLS_TOP = 10.dp
    val PILL_TEXT = 15.sp

    /** How many columns of at least [min] fit in [width] between the margins, [gap] apart (at least [least]). */
    fun columns(width: androidx.compose.ui.unit.Dp, min: androidx.compose.ui.unit.Dp, gap: androidx.compose.ui.unit.Dp, least: Int): Int {
        val room = width - ImmersiveHome.MARGIN * 2
        return maxOf(least, ((room + gap) / (min + gap)).toInt())
    }
}

/**
 * Inmersivo's «⋯» menus (design A, Rubén 27-oct): a glass panel that grows out of its button, as
 * Apple Music's on iOS 26. Measured on Apple's support picture of an album's More menu
 * (support.apple.com/111118, iPhone 17 Pro, 402 pt = 586 px) and, for the motion, frame by frame
 * on WWDC25 «Build a UIKit app with the new design» (13:45–13:48, Notes' attach menu, 29.97 fps).
 */
/**
 * Inmersivo's sheets as iOS 26's (Apple Music, Rubén 28-oct): floating 8 pt inside the screen's
 * edges and rounded all round; the 36 × 5 grabber 5 pt from its top; a 52 pt bar with a 44 pt glass
 * X and the title (17 pt semibold) in its middle.
 */
object ImmersiveSheet {
    val INSET = 8.dp
    val RADIUS = 34.dp
    val GRABBER_TOP = 5.dp
    val GRABBER_WIDTH = 36.dp
    val GRABBER_HEIGHT = 5.dp
    val BAR_HEIGHT = 52.dp
    val BAR_SIDE = 12.dp
    val BAR_BELOW = 6.dp
    val CLOSE = 44.dp
    val TITLE = 17.sp
}

object ImmersiveMenu {
    /** A menu with no button of its own grows from a circle this big under the finger (a «⋯» button's). */
    val TOUCH_ANCHOR = 36.dp
    /** 252 pt wide; its top and outer side on the button's (61.7 / 16.1 pt from the edges). */
    val WIDTH = 252.dp

    /** Corners ≈ 28 pt (fitted on the panel's lower corner). */
    val RADIUS = 28.dp

    /** Never closer to the screen's sides than this. */
    val SCREEN_MARGIN = 16.dp

    /** Rows: 44 pt, icon centred 40.4 pt in, label from 65.5 pt at 17 pt (A: 11.7 pt of capital). */
    val ROW_HEIGHT = 44.dp
    val ROW_ICON = 22.dp
    val ROW_ICON_CENTRE = 40.4.dp
    val ROW_TEXT_START = 65.5.dp
    val ROW_TEXT = 17.sp
    val ROW_END = 18.dp

    /** A group of rows: 8.5 pt above and under it (a one-row group is 62 pt from divider to divider, the line included). */
    val GROUP_PADDING = 8.5.dp

    /** Dividers between groups: 26 pt in from both sides. */
    val DIVIDER_INSET = 26.dp

    /** The quick actions on top: 78.9 pt to the first divider, icons centred 28.5 pt down, labels' capitals at 47.4 pt. */
    val QUICK_HEIGHT = 78.9.dp
    val QUICK_ICON_CENTRE = 28.5.dp
    val QUICK_TEXT = 12.7.sp

    /**
     * Opening: Apple's panel height, frame by frame from 71 to 339 px (frames 34–44), went 0.21,
     * 0.43, 0.63, 0.79, 0.90, 0.97, 1.00, 1.01, 1.01 of the way. The best spring for those nine
     * frames (least squares, the start free within a frame): stiffness 250 (response 0.40 s) and
     * damping 0.78, residual 0.0002. Kalena's own render (MenuRenderTest) follows it.
     */
    const val OPEN_STIFFNESS = 250f
    const val OPEN_DAMPING = 0.78f

    /** Closing (no reference): the same speed, without bounce. */
    const val CLOSE_DAMPING = 1f

    /**
     * The options appear inside once the panel is almost open: from 85 % of its growth to the end
     * (Apple's text, from its contrast: 0.23 at 89 %, 0.62 at 96 %, 0.85 at 99 %).
     */
    const val CONTENT_FROM = 0.85f
}

/**
 * Inmersivo's Buscar (design A, Rubén 27-oct), measured on Apple's iOS 26 guide picture of the
 * Search tab (support.apple.com/guide/iphone/iph4b506b24d/26, 393 pt = 445 px, screen from x 21.5
 * and y 20 px).
 */
object ImmersiveSearch {
    /** From the title's capitals («S» 67.1–92.7 pt, so 91.7 as an L) to the cards: 21.3 pt. */
    val TITLE_TO_CARDS = 21.3.dp

    /** Cards: two columns 10.6 pt apart, rows every 109.5 pt (98.6 pt high, so 10.9 between). */
    val CARD_GAP = 10.6.dp
    val CARD_ROW_GAP = 10.9.dp
    /** Height for width: 98.6 / 174.0. */
    const val CARD_RATIO = 0.567f
    /** Corners ≈ 14 pt (fitted on a card's top-left corner). */
    val CARD_RADIUS = 14.dp
    /** Tablets: as many columns as fit cards of this width. */
    val CARD_MIN = 170.dp

    /** The card's name: 17 pt bold, its capitals 14 pt in from the left and 16.8 pt over the bottom. */
    val CARD_TEXT = 17.sp
    val CARD_TEXT_START = 14.dp
    val CARD_TEXT_BOTTOM = 16.8.dp

    /** The bar while in Buscar: a 48 pt Inicio circle and the field, 48 pt high, 12.5 pt apart. */
    val BAR_HEIGHT = 48.dp
    val BAR_GAP = 12.5.dp
    val FIELD_TEXT = 17.sp

    /** Results: rows with a 52 pt picture, 12 pt to the text. */
    val ROW_ART = 52.dp
}

/**
 * Inmersivo's album and playlist pages (design A, Rubén 27-oct, as Apple Music since iOS 26.4): the
 * whole page in the cover's colour, the cover centred. Measured on 9to5Mac's straight-on picture of
 * a playlist page (ios-26-4-music-playlist.jpg, 402 pt = 413 px, screen from x 792.5 and y 51.5) and,
 * for the cover, on its album picture (apple-music-ios-26-4-design.jpg, 156 / 234 px of the width).
 */
object ImmersiveDetail {
    /** The cover: two thirds of the width (156 / 234 = 0.667), its top 17.5 pt under the back button. */
    const val COVER_SHARE = 0.667f
    val COVER_MAX = 300.dp
    val COVER_TOP = 17.5.dp
    val COVER_RADIUS = 10.dp

    /** From the cover to the title's capitals ≈ 26 pt; title and artist at 20.5 pt (capitals 14.6). */
    val COVER_TO_TITLE_CAPS = 26.dp
    val TITLE = 20.5.sp

    /** Capitals to capitals: title → artist 28.3 pt, artist → details 25.3 pt; details at 12 pt (8.7). */
    val TITLE_TO_SUBTITLE = 28.3.dp
    val SUBTITLE_TO_META = 25.3.dp
    val META = 12.sp

    /** From the details' capitals to the buttons: 24.3 pt. Play 153 × 46 pt, the round ones 48, 10 apart. */
    val META_TO_BUTTONS = 24.3.dp
    val PLAY_WIDTH = 153.dp
    val PLAY_HEIGHT = 46.dp
    val ROUND = 48.dp
    val BUTTON_GAP = 10.dp

    /** From the buttons to the notes' capitals 18.5 pt; under the buttons, the list starts 20 pt down. */
    val BUTTONS_TO_NOTES = 18.5.dp
    val BUTTONS_TO_LIST = 20.dp
}

/**
 * Inmersivo's artist page (design A, as Apple Music on iOS 27), measured on 9to5Mac's straight-on
 * picture (apple-music-ios-27-artist-pages-new.jpg, 402 pt = 413 px).
 */
object ImmersiveArtist {
    /** The name at 32 pt bold (capitals 22.3 pt), centred. */
    val NAME = 32.sp

    /** Play: a white circle of 68 pt, 22.4 pt under the name's capitals; the others 44 pt, 80 pt from its centre. */
    val PLAY = 68.dp
    val NAME_TO_BUTTONS = 22.4.dp
    val SIDE = 44.dp
    val SIDE_FROM_CENTRE = 80.dp

    /** The latest release's card: 364 pt wide (19 pt margins), 116 high, its cover 92 pt 11.7 in; 22.4 pt under the buttons. */
    val CARD_MARGIN = 19.dp
    val CARD_HEIGHT = 116.dp
    val CARD_COVER = 92.dp
    val CARD_INSET = 11.7.dp
    val CARD_RADIUS = 20.dp
    val BUTTONS_TO_CARD = 22.4.dp
}

/** Inmersivo's player layout on a phone (§1): every gap is a share of the player's height. */
object ImmersiveLayout {
    /**
     * Each extra gap between the player's parts, added to their own margins (≈ 10 dp on an 844 dp
     * phone, ≈ 8 dp on a 640 dp one). On a short phone the cover gives way, never the controls.
     */
    const val GAP = 0.012f

    /** The background's vignette: how dark the corners get, and where the darkening starts (share of the radius). */
    const val VIGNETTE_ALPHA = 0.55f
    const val VIGNETTE_START = 0.45f

    /**
     * Opening the player on a phone (§8): the app behind darkens under black at this much, with the
     * card's progress (it follows the finger). It does not shrink (Rubén, 27-oct, as iOS 26). Measured
     * in Apple's WWDC25 video «Build a SwiftUI app with the new design» (6:20, a sheet over a form):
     * iOS's grouped background (242, 242, 247) shows at (183, 182, 187), so 1 − 183 / 242 = 0.24 in
     * the three channels.
     */
    const val SHEET_DIM = 0.24f
}
