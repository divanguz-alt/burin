package hr.divanguz.burin.model

/**
 * One paper per weather. Every colour on screen comes from here (packed ARGB). Built in OKLCH with the
 * weather's hue carried into the paper and the inks; ink-2 stays ≥ 4.5:1 on the paper in every scene.
 */
data class Palette(
    val paper: Int,
    val ink: Int,
    val ink2: Int,
    val rule: Int,
    val accent: Int,
    val rain: Int,
    val area: Int,
    val iconA: Int,
    val iconB: Int,
    val iconSun: Int,
    val dark: Boolean,
)

object Palettes {
    private fun p(l: Double, c: Double, h: Double, a: Double = 1.0) = Oklch.argb(l, c, h, a)

    val RAIN = Palette(
        paper = p(88.0, 0.035, 245.0), ink = p(22.0, 0.03, 255.0), ink2 = p(37.0, 0.04, 250.0), rule = p(72.0, 0.045, 245.0),
        accent = p(46.0, 0.17, 30.0), rain = p(42.0, 0.13, 252.0), area = p(22.0, 0.03, 255.0, 0.07),
        iconA = p(97.0, 0.01, 245.0), iconB = p(74.0, 0.045, 245.0), iconSun = p(78.0, 0.15, 75.0), dark = false,
    )
    val SUN = Palette(
        paper = p(91.0, 0.075, 88.0), ink = p(24.0, 0.035, 60.0), ink2 = p(39.0, 0.05, 65.0), rule = p(76.0, 0.08, 80.0),
        accent = p(47.0, 0.17, 30.0), rain = p(44.0, 0.12, 250.0), area = p(24.0, 0.035, 60.0, 0.08),
        iconA = p(98.0, 0.02, 90.0), iconB = p(80.0, 0.07, 85.0), iconSun = p(76.0, 0.17, 62.0), dark = false,
    )
    val NIGHT = Palette(
        paper = p(24.0, 0.045, 262.0), ink = p(94.0, 0.02, 90.0), ink2 = p(80.0, 0.03, 255.0), rule = p(42.0, 0.045, 260.0),
        accent = p(76.0, 0.14, 55.0), rain = p(76.0, 0.09, 245.0), area = p(94.0, 0.02, 90.0, 0.07),
        iconA = p(93.0, 0.04, 92.0), iconB = p(60.0, 0.06, 260.0), iconSun = p(78.0, 0.15, 75.0), dark = true,
    )
    val SNOW = Palette(
        paper = p(95.0, 0.012, 240.0), ink = p(24.0, 0.02, 250.0), ink2 = p(40.0, 0.03, 245.0), rule = p(80.0, 0.02, 240.0),
        accent = p(48.0, 0.17, 30.0), rain = p(45.0, 0.12, 252.0), area = p(24.0, 0.02, 250.0, 0.07),
        iconA = p(99.5, 0.004, 240.0), iconB = p(84.0, 0.02, 240.0), iconSun = p(78.0, 0.15, 75.0), dark = false,
    )
    val GREY = Palette(
        paper = p(86.0, 0.012, 80.0), ink = p(23.0, 0.01, 70.0), ink2 = p(38.0, 0.012, 70.0), rule = p(72.0, 0.015, 75.0),
        accent = p(47.0, 0.17, 30.0), rain = p(43.0, 0.12, 252.0), area = p(23.0, 0.01, 70.0, 0.07),
        iconA = p(97.0, 0.005, 80.0), iconB = p(74.0, 0.012, 80.0), iconSun = p(78.0, 0.15, 75.0), dark = false,
    )

    fun of(scene: Scene): Palette = when (scene) {
        Scene.RAIN -> RAIN
        Scene.SUN -> SUN
        Scene.NIGHT -> NIGHT
        Scene.SNOW -> SNOW
        Scene.GREY -> GREY
    }
}
