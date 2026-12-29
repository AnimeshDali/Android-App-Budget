// Works out where the rooster stands on the screen, and how strongly it may be drawn there.
// Input  is the size of the screen, where the page's text begins, and how far it has been
//        scrolled.
// Output is a RoosterFrame for Rooster, and the numbers RoosterMotion moves by.
//
// The bird has a stage of its own above the page, with no text on it, and there it is drawn
// at full strength. As the page is scrolled up it covers the stage, and every part of the
// bird below the page's top edge is drawn as a faint wash instead, so text is never set on
// strong paint. Once it is wholly behind the page the bird grows to fill the screen.
//
// Usage: called from RoosterBackdrop.kt
//   val stage = RoosterStage(width, height, stageHeight, edge, scrolled)
//   rooster.build(pose, stage.frame())
package com.animeshdali.appbudget.ui.motion

// Variables, all in pixels:
// width and height are the size of the screen below its title.
// stageHeight is how much of the top is the bird's.
// edge is where the first thing with text on it begins. Nothing above it has text.
// scrolled is how far the page has been moved up.
data class RoosterStage(
    val width: Float,
    val height: Float,
    val stageHeight: Float,
    val edge: Float,
    val scrolled: Float,
) {
    // How much of the stage the page has risen over, 0 to 1.
    val cover: Float
        get() = if (stageHeight <= 0f) 1f else (1f - edge / stageHeight).coerceIn(0f, 1f)

    // How far the page has gone, in screenfuls.
    val travel: Float
        get() = if (height <= 0f) 0f else (scrolled / height).coerceAtLeast(0f)

    // How strongly the bird is painted behind the page. Nothing at first, or the pole would
    // run down behind the settings for no reason, then coming up once the bird is back there.
    val wash: Float
        get() = WASH * RoosterMotion.smooth((travel - WASH_FROM) / WASH_OVER)

    // Function that gives the bird's place and size.
    fun frame(): RoosterFrame {
        val grown = RoosterMotion.smooth((travel - GROW_FROM) / GROW_OVER)
        // On the stage: the crown just under the title and the twine just above the page.
        // GUARD: a tall, narrow stage would push the head off the side, so the width counts too.
        val small = minOf(stageHeight / STAGE_UNITS, width * 0.50f)
        // Behind the page: as large as fits, a little above the bottom.
        val large = minOf(width * 0.42f, height * 0.25f)
        val unit = small + (large - small) * grown
        val poleTop = (stageHeight - 0.58f * small) * (1f - grown) + height * 0.74f * grown
        // The tail reaches further one way than the head does the other, so the pole stands
        // to the right of the middle to put the whole bird in it.
        return RoosterFrame(width / 2f + 0.34f * unit, poleTop, unit)
    }

    companion object {
        // The strongest paint allowed under text. Below this, every text colour the app sets
        // on the page keeps at least 4.5:1 whatever is painted behind it, pure white and pure
        // black included. WashContrastTest works it out from the palette and holds it there.
        const val WASH = 0.18f

        private const val STAGE_UNITS = 2.86f   // the bird's height, crown to twine
        private const val WASH_FROM = 0.20f
        private const val WASH_OVER = 0.35f
        private const val GROW_FROM = 0.34f
        private const val GROW_OVER = 0.90f
    }
}
