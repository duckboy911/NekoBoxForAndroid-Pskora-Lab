package io.nekohasekai.sagernet.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NightModeUiContractTest {
    private fun resource(path: String): String = listOf(
        File("src/main/res/$path"),
        File("app/src/main/res/$path")
    ).first { it.isFile }.readText().replace("\r\n", "\n")

    @Test fun addedSurfacesUseDayNightSemanticColors() {
        val files = listOf("layout/layout_appbar.xml", "layout/layout_group_list.xml",
            "layout/layout_main.xml", "layout/layout_share.xml")
        files.forEach { path ->
            val xml = resource(path)
            assertFalse("$path retains a hard-coded lab surface", xml.contains("android:background=\"@android:color/white\"") ||
                    xml.contains("app:cardBackgroundColor=\"@android:color/white\""))
            listOf("#F1F4FA", "#FAFFFFFF", "#F7F8FB", "#CCFFFFFF", "#DDF5F7FC", "#EEF1F5FA")
                .forEach { assertFalse("$path retains $it", xml.contains(it)) }
        }
        val night = resource("values-night/colors.xml")
        listOf("lab_window_background", "lab_surface", "lab_surface_elevated", "lab_text_primary",
            "lab_text_secondary", "lab_bottom_surface", "lab_control_idle_background")
            .forEach { assertTrue("night color missing: $it", night.contains("name=\"$it\"")) }
    }

    @Test fun catIslandAndNodeCardsHaveBothDayAndNightResources() {
        val profile = resource("layout/layout_profile.xml")
        assertTrue(profile.contains("app:cardBackgroundColor=\"@color/a_card\""))
        assertTrue(profile.contains("app:strokeColor=\"@color/a_line\""))
        val home = resource("layout/layout_group_list.xml")
        assertTrue(home.contains("@drawable/a_cat_orbit"))
        assertTrue(home.contains("@color/a_island_paper"))
        assertFalse(home.contains("@drawable/a_mountain"))
        val cat = resource("drawable/a_cat_orbit.xml")
        for (part in listOf("a_cat_coat", "a_cat_trim", "a_orbit_primary", "a_orbit_secondary", "a_orbit_satellite")) {
            assertTrue(cat.contains("@color/$part"))
            assertTrue(resource("color/$part.xml").contains("android:state_activated=\"true\""))
        }
        for (mode in listOf("", "-night")) {
            val palette = resource("values$mode/a_palette.xml")
            for (key in listOf("a_surface", "a_card", "a_ink", "a_line", "a_glass", "a_good", "a_bad",
                "a_island_mint", "a_island_ice", "a_island_paper", "a_island_action", "a_cat_on", "a_cat_off",
                "a_cat_power_on", "a_cat_power_off", "a_orbit_ring", "a_orbit_wash")) {
                assertTrue("$mode missing $key", palette.contains("name=\"$key\""))
            }
        }
    }

    @Test fun scrollingListsClearPersistentBottomControls() {
        val profile = resource("layout/layout_profile_list.xml")
        assertTrue(profile.contains("android:paddingBottom=\"@dimen/main_list_padding_bottom\""))
        assertTrue(profile.contains("android:clipToPadding=\"false\""))
        val activity = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
            .resolve("io/nekohasekai/sagernet/ui/MainActivity.kt").readText()
        // Off Home, the holder reserves the measured navigation and VPN strip rather than padding each list twice.
        assertTrue(activity.contains("stripInset = dp2px(16) + panelHeight + if (sideBySide) 0 else barHeight + gap"))
        assertTrue(activity.contains("bottomMargin = if (showStrip) stripInset else 0"))
        for (path in listOf("layout/layout_route.xml", "layout/layout_group.xml")) {
            assertTrue(resource(path).contains("android:clipToPadding=\"false\""))
        }
    }
}
