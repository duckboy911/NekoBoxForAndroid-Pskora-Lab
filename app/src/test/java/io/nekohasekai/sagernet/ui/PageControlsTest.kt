package io.nekohasekai.sagernet.ui

import android.app.Application
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.View.MeasureSpec
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.Switch
import androidx.appcompat.view.ContextThemeWrapper
import androidx.appcompat.widget.ActionMenuView
import androidx.appcompat.widget.SwitchCompat
import androidx.appcompat.widget.Toolbar
import androidx.core.view.children
import io.nekohasekai.sagernet.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28], qualifiers = "w412dp-h896dp-mdpi")
class PageControlsTest {
    private val context get() = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_SagerNet_Blue)

    private fun View.layoutAt(width: Int) {
        measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    @Test fun bothHomeCapsulesHaveTheSameBoundsInsideTheTallerToolbar() {
        val appBar = LayoutInflater.from(context).inflate(R.layout.layout_appbar, null)
        val toolbar = appBar.findViewById<Toolbar>(R.id.toolbar)
        toolbar.inflateMenu(R.menu.add_profile_menu)
        toolbar.menu.findItem(R.id.action_search).isVisible = false
        for (id in listOf(R.id.action_add, R.id.action_misc)) {
            val item = toolbar.menu.findItem(id)
            item.actionView = homeMenuButton(toolbar, item) {}
        }
        toolbar.installToolCapsules({}, {})
        appBar.layoutAt(412)
        val left = toolbar.children.filterIsInstance<LinearLayout>().single()
        val right = toolbar.children.filterIsInstance<ActionMenuView>().single()
        assertEquals(56, toolbar.height)
        assertEquals(92, left.width)
        assertEquals(46, left.height)
        assertEquals(left.width, right.width)
        assertEquals(left.top, right.top)
        assertEquals(left.bottom, right.bottom)
        assertEquals(2, right.childCount)
    }

    @Test fun unconfiguredStrategyKeepsTheWholeTrackInsideItsOwnHitArea() {
        val panel = StrategyPanel(context)
        panel.render(emptyList(), { _, _, _ -> }, { _, _ -> fail("Disabled preset toggled") }, {})
        panel.layoutAt(256)
        val row = panel.getChildAt(0) as LinearLayout
        val toggle = row.children.filterIsInstance<SwitchCompat>().single()
        assertFalse(toggle.isEnabled || toggle.isChecked)
        assertTrue(toggle.height >= 48)
        assertTrue(toggle.width >= 54)
        val index = row.indexOfChild(toggle)
        assertTrue(row.getChildAt(index - 1).right <= toggle.left)
        assertTrue(toggle.right <= row.getChildAt(index + 1).left)
        checkTrack(toggle, requireNotNull(toggle.trackDrawable), requireNotNull(toggle.thumbDrawable))
    }

    @Test fun preferenceAndCompatSwitchesUseTheSameCapsuleAtBothEnds() {
        val parent = LinearLayout(context)
        val inflater = LayoutInflater.from(parent.context)
        val preference = inflater.inflate(R.layout.a_pref_switch, parent, false) as Switch
        val compact = inflater.inflate(R.layout.a_section_switch, parent, false) as SwitchCompat
        for (control in listOf<CompoundButton>(preference, compact)) {
            control.layoutAt(54)
            for (checked in listOf(false, true)) {
                control.isChecked = checked
                control.jumpDrawablesToCurrentState()
                if (control === preference) {
                    checkTrack(preference, preference.trackDrawable, preference.thumbDrawable)
                } else {
                    checkTrack(compact, requireNotNull(compact.trackDrawable), requireNotNull(compact.thumbDrawable))
                }
            }
        }
    }

    private fun checkTrack(control: CompoundButton, track: Drawable, thumb: Drawable) {
        // Both Switch implementations set drawable bounds in draw(), not layout().
        control.draw(Canvas())
        val rail = track.bounds
        val knob = (thumb as LayerDrawable).getDrawable(0).bounds
        assertTrue(Rect(0, 0, control.width, control.height).contains(rail))
        assertEquals(54, rail.width())
        assertEquals(27, rail.height())
        assertEquals(29, knob.width())
        assertEquals(23, knob.height())
        assertEquals(2, knob.top - rail.top)
        assertEquals(2, rail.bottom - knob.bottom)
        assertEquals(2, if (control.isChecked) rail.right - knob.right else knob.left - rail.left)
    }
}
