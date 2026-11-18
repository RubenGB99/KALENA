package com.rubengb.kalena.ui.material

/**
 * 3.3.0 (Jorge, 18-nov: Material «con tema claro y oscuro como Galaxy»): the same screens' shots
 * in the light theme, phone and tablet, named «…_claro».
 */
class HomeLightShots : HomeShots() { override val light = true }

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class HomeLightTabletShots : HomeShots() { override val light = true; override val tablet = true }

class HomeParityLightShots : HomeParityShots() { override val light = true }

class QueueParityLightShots : QueueParityShots() { override val light = true }

class AlbumParityLightShots : AlbumParityShots() { override val light = true }

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class AlbumParityLightTabletShots : AlbumParityShots() { override val light = true; override val tablet = true }

class LibraryParityLightShots : LibraryParityShots() { override val light = true }

class RadioPlayerParityLightShots : RadioPlayerParityShots() { override val light = true }

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class RadioPlayerParityLightTabletShots : RadioPlayerParityShots() { override val light = true; override val tablet = true }

class ProfileLightShots : ProfileShots() { override val light = true }

class SearchLightShots : SearchShots() { override val light = true }

class SettingsLightShots : SettingsShots() { override val light = true }

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class SettingsLightTabletShots : SettingsShots() { override val light = true; override val tablet = true }

class PlayerLightShots : PlayerShots() { override val light = true }

class LyricsLightShots : LyricsShots() { override val light = true }

class PlayerLayoutLightShots : PlayerLayoutShots() { override val light = true }
