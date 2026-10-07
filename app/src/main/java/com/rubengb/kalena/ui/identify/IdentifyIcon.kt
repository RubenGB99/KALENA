package com.rubengb.kalena.ui.identify

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Icon of «Identificar canción»: Jorge's own music note, with its exact shape (traced point by
 * point from his picture, never redrawn), and two waves on the left of the stem, beside the flag.
 * Outlined normally, filled on the active screen. Drawn in black; the Icon tints it.
 *
 * The note uses its own coordinates (0–520 wide, 0–1023 tall). It sits in a square viewport
 * sized so that, with its stroke, it is as tall as the tab bar's other icons (about 18.5 of 24).
 */
val IdentifyIcon: ImageVector by lazy { identifyIcon("KalenaIdentify", filled = false) }

/** [IdentifyIcon] with the note filled (active screen, button while listening). */
val IdentifyIconFilled: ImageVector by lazy { identifyIcon("KalenaIdentifyFilled", filled = true) }

private fun identifyIcon(name: String, filled: Boolean): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = VIEW, viewportHeight = VIEW)
        // Centres the note and its waves (x −52…551, y −32…1054 with the strokes).
        .addGroup(translationX = VIEW / 2 - 250f, translationY = VIEW / 2 - 511f)
        .addPath(
            pathData = addPathNodes(NOTE),
            fill = if (filled) SolidColor(Color.Black) else null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 64f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .addPath(addPathNodes("M112.3 171A118 118 0 0 0 112.3 329"), stroke = SolidColor(Color.Black), strokeLineWidth = 56f, strokeLineCap = StrokeCap.Round)
        .addPath(addPathNodes("M33.5 100.1A224 224 0 0 0 33.5 399.9"), stroke = SolidColor(Color.Black), strokeLineWidth = 56f, strokeLineCap = StrokeCap.Round)
        .clearGroup()
        .build()

/** 1086 units of note (with its stroke) over 18.5 of the 24-unit grid. */
private const val VIEW = 1409f

private const val NOTE =
    "M319 0L296 0 293 2 285 4 269 13 258 24 253 31 248 41 245 50 244 60 243 61 244 638 245 639 245 642 244 643 244 682 245 683 245 709 243 712 241 712 225 704 203 697 199 697 193 695 179 694 178 693 157 693 156 694 140 695 139 696 122 699 110 703 92 711 90 713 83 716 63 730 41 751 30 765 20 781 12 797 12 799 7 810 7 813 2 828 2 832 0 835 0 879 3 885 3 889 7 900 7 903 19 930 37 957 43 964 62 982 89 1000 108 1009 126 1015 129 1015 138 1018 142 1018 143 1019 147 1019 148 1020 153 1020 157 1022 195 1022 198 1020 204 1020 205 1019 214 1018 242 1010 259 1002 261 1002 276 994 293 983 306 973 327 953 340 937 352 919 362 900 362 898 366 891 371 877 371 874 375 862 376 852 377 851 377 723 376 722 376 615 375 614 375 498 376 497 377 488 381 476 388 462 402 443 422 423 455 396 474 377 483 366 498 342 507 322 514 301 514 298 516 293 516 288 517 287 517 282 519 279 519 245 517 241 517 237 516 236 516 232 515 231 515 227 513 223 513 220 508 205 502 193 502 191 494 176 481 156 458 129 440 111 375 41 348 14 333 5 331 5 325 2 322 2z"
