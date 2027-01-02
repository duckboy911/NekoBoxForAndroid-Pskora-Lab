package io.nekohasekai.sagernet.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.databinding.LayoutGroupListBinding
import io.nekohasekai.sagernet.ktx.getColour
import io.nekohasekai.sagernet.widget.GroupLensDrawable
import io.nekohasekai.sagernet.widget.GroupSegments
import io.nekohasekai.sagernet.widget.segmentWidths
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class GroupSegmentsTest {
    @Test fun distributesOnlyAvailableSpaceAndNeverCompressesAnOverflowingLabel() {
        assertArrayEquals(intArrayOf(), segmentWidths(320, intArrayOf()))
        assertArrayEquals(intArrayOf(93, 93, 92, 92), segmentWidths(370, intArrayOf(68, 48, 62, 80)))
        assertArrayEquals(intArrayOf(60, 170, 80, 60), segmentWidths(370, intArrayOf(50, 160, 70, 50)))
        assertArrayEquals(intArrayOf(158, 144, 144), segmentWidths(370, intArrayOf(158, 144, 144)))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28], qualifiers = "w412dp-h900dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GroupSegmentsDrawingTest {
    private fun groups(rtl: Boolean = false): GroupSegments {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_SagerNet_Blue)
        return LayoutGroupListBinding.inflate(LayoutInflater.from(context)).groupTab.apply {
            layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            // Empty titles leave the pixels under the original TabViews available for inspection.
            repeat(3) { addTab(newTab()) }
            measure(MeasureSpec.makeMeasureSpec(306, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(44, MeasureSpec.EXACTLY))
            layout(0, 0, measuredWidth, measuredHeight)
        }
    }

    @Test fun indicatorProjectsOnlyTheLiveTrackWithinItsCurrentBounds() {
        val groups = groups()
        val track = ColorDrawable(Color.BLUE)
        groups.background = track
        track.setBounds(0, 0, groups.width, groups.height)
        val lens = GroupLensDrawable(groups)
        val image = Bitmap.createBitmap(groups.width, groups.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        lens.setBounds(0, 0, 100, 44)
        lens.draw(canvas)
        val blue = image.getPixel(50, 22)
        assertTrue(Color.blue(blue) > Color.red(blue))
        assertEquals(Color.TRANSPARENT, image.getPixel(50, 5))
        assertEquals(Color.TRANSPARENT, image.getPixel(101, 22))
        assertEquals(Color.TRANSPARENT, image.getPixel(0, 6))

        image.eraseColor(Color.TRANSPARENT)
        track.color = Color.RED
        lens.setBounds(100, 0, 260, 44)
        lens.draw(canvas)
        val red = image.getPixel(180, 22)
        assertTrue(Color.red(red) > Color.blue(red))
        assertEquals(Color.TRANSPARENT, image.getPixel(50, 22))
        assertEquals(Color.TRANSPARENT, image.getPixel(180, 38))
    }

    @Test fun pagerStretchesTheIndicatorWithoutCommittingAnotherTab() = verifyTravel()

    @Config(qualifiers = "w412dp-h900dp-night-mdpi")
    @Test fun darkRtlTrackRetainsBothLabelColorsDuringTravel() = verifyTravel(rtl = true)

    private fun verifyTravel(rtl: Boolean = false) {
        val groups = groups(rtl)
        val image = Bitmap.createBitmap(groups.width, groups.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val track = groups.context.getColour(R.color.a_segment)
        val strip = groups.getChildAt(0) as ViewGroup
        assertEquals(3, strip.childCount)
        fun center(index: Int) = strip.left + strip.getChildAt(index).let { (it.left + it.right) / 2 }
        val first = center(0)
        val next = center(1)
        groups.setScrollPosition(0, 0f, true)
        groups.draw(canvas)
        assertNotEquals(track, image.getPixel(first, 22))
        assertEquals(track, image.getPixel(next, 22))

        groups.setScrollPosition(0, .5f, true)
        groups.draw(canvas)
        // At half travel both centers are well inside the elastic capsule, not its edges.
        for (x in listOf(first, next, (first + next) / 2)) {
            val surface = image.getPixel(x, 22)
            assertNotEquals(track, surface)
            for (ink in listOf(R.color.a_ink, R.color.a_muted)) {
                assertTrue(ColorUtils.calculateContrast(groups.context.getColour(ink), surface) >= 4.5)
            }
        }
        assertEquals(track, image.getPixel(center(2), 22))
        assertEquals(0, groups.selectedTabPosition)
    }
}
