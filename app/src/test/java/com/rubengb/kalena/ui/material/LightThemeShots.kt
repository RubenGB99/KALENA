package com.rubengb.kalena.ui.material

/**
 * 3.3.0 (Jorge, 18-nov: Material «con tema claro y oscuro como Galaxy»): the same screens' shots
 * in the light theme, phone and tablet, named «…_claro».
 */
class HomeLightShots : HomeShots() { override val lightTheme = true }

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class HomeLightTabletShots : HomeShots() { override val lightTheme = true; override val tablet = true }

class HomeParityLightShots : HomeParityShots() { override val lightTheme = true }

class QueueParityLightShots : QueueParityShots() { override val lightTheme = true }

class AlbumParityLightShots : AlbumParityShots() { override val lightTheme = true }

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class AlbumParityLightTabletShots : AlbumParityShots() { override val lightTheme = true; override val tablet = true }

class LibraryParityLightShots : LibraryParityShots() { override val lightTheme = true }

class RadioPlayerParityLightShots : RadioPlayerParityShots() { override val lightTheme = true }

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class RadioPlayerParityLightTabletShots : RadioPlayerParityShots() { override val lightTheme = true; override val tablet = true }

class ProfileLightShots : ProfileShots() { override val lightTheme = true }

class SearchLightShots : SearchShots() { override val lightTheme = true }

class SettingsLightShots : SettingsShots() { override val lightTheme = true }

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class SettingsLightTabletShots : SettingsShots() { override val lightTheme = true; override val tablet = true }

class PlayerLightShots : PlayerShots() { override val lightTheme = true }

class LyricsLightShots : LyricsShots() { override val lightTheme = true }

class PlayerLayoutLightShots : PlayerLayoutShots() { override val lightTheme = true }

/** «Negro (AMOLED)» (3.6.75, Rubén: «el fondo que sea negro AMOLED»), named «…_negro». */
class HomeBlackShots : HomeShots() { override val blackTheme = true }

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class HomeBlackTabletShots : HomeShots() { override val blackTheme = true; override val tablet = true }

class AlbumParityBlackShots : AlbumParityShots() { override val blackTheme = true }

class PlayerBlackShots : PlayerShots() { override val blackTheme = true }

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class AlbumParityBlackTabletShots : AlbumParityShots() { override val blackTheme = true; override val tablet = true }
