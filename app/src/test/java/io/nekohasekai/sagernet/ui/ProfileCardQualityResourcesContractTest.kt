package io.nekohasekai.sagernet.ui

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class ProfileCardQualityResourcesContractTest {
    private fun projectFile(path: String): File = listOf(File(path), File("app/$path"))
        .firstOrNull { it.isFile } ?: error("Cannot find project file: $path")

    private fun text(path: String) = projectFile(path).readText().replace("\r\n", "\n")

    private fun elements(path: String): List<Element> {
        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(projectFile(path))
        val all = document.getElementsByTagName("*")
        return (0 until all.length).map { all.item(it) as Element }
    }

    private fun Element.android(name: String) =
        getAttributeNS("http://schemas.android.com/apk/res/android", name)

    @Test
    fun sharedProfileCardPreservesBindingIdsAndAddsCompactMetadata() {
        val nodes = elements("src/main/res/layout/layout_profile.xml")
        val byId = nodes.filter { it.android("id").isNotEmpty() }
            .associateBy { it.android("id").substringAfterLast('/') }

        listOf("content", "container", "profile_name", "profile_source_group", "edit",
            "double_column_menu", "share", "remove", "profile_address", "profile_type", "profile_status",
            "profile_upload_speed", "profile_download_speed", "profile_diagnostics", "profile_speedometer",
            "a_node_meta", "a_node_actions", "a_node_delay", "a_node_pulse", "a_node_progress")
            .forEach { assertNotNull("missing shared id $it", byId[it]) }
        assertEquals("13sp", byId.getValue("profile_type").android("textSize"))
        assertFalse(byId.containsKey("profile_traffic_row"))
        assertFalse(byId.containsKey("profile_leaf"))
        assertTrue(byId.containsKey("a_node_flag"))
        assertFalse(byId.containsKey("a_node_mark"))
        assertEquals("@id/a_node_actions", byId.getValue("profile_name").getAttributeNS(
            "http://schemas.android.com/apk/res-auto", "layout_constraintEnd_toStartOf"))
        assertTrue(byId.getValue("a_node_reading").parentNode.isSameNode(byId.getValue("a_node_delay")))
        assertEquals("parent", byId.getValue("profile_name").getAttributeNS(
            "http://schemas.android.com/apk/res-auto", "layout_constraintStart_toStartOf"))
        val menu = elements("src/main/res/menu/double_column_item_menu.xml").map { it.android("id") }
        assertFalse("@+id/action_ip_quality" in menu)
        assertTrue("@+id/action_speed_test" in menu)
        assertTrue(elements("src/main/res/layout/layout_group_list.xml").any { it.android("id") == "@+id/dashboard_purity" })
    }

    @Test
    fun adjacentSpeedAndLatencyButtonsHaveFullTouchTargets() {
        val nodes = elements("src/main/res/layout/layout_profile.xml")
        val byId = nodes.associateBy { it.android("id").substringAfterLast('/') }
        val actions = byId.getValue("a_node_actions")
        val controls = nodes.filter { it.parentNode.isSameNode(actions) }
        for (id in listOf("profile_speedometer", "a_node_delay")) {
            val button = byId.getValue(id)
            assertTrue(button.parentNode.isSameNode(actions))
            assertEquals(if (id == "a_node_delay") "74dp" else "44dp", button.android("layout_width"))
            assertEquals("48dp", button.android("layout_height"))
        }
        val speed = byId.getValue("profile_speedometer")
        assertEquals(controls.indexOf(speed) + 1, controls.indexOf(byId.getValue("a_node_delay")))
        assertEquals("gone", speed.android("visibility"))
        assertEquals("@drawable/bg_speed_test_press_feedback", speed.android("background"))
        assertEquals("@string/profile_speedometer_description", speed.android("contentDescription"))
        val gauge = elements("src/main/res/drawable/ic_profile_speedometer_outline.xml").first()
        assertEquals("20dp", gauge.android("width"))
        assertEquals("20dp", gauge.android("height"))
        val pulse = byId.getValue("a_node_pulse")
        assertEquals("20dp", pulse.android("layout_width"))
        assertEquals("20dp", pulse.android("layout_height"))
        assertTrue(pulse.parentNode.isSameNode(byId.getValue("a_node_delay")))
        assertTrue(text("src/main/res/layout/layout_profile.xml").contains("@drawable/a_node_pulse"))
    }

    @Test
    fun variableLengthNamesLeaveRoomForDiagnosticActions() {
        val nodes = elements("src/main/res/layout/layout_profile.xml")
        val byId = nodes.associateBy { it.android("id").substringAfterLast('/') }
        assertEquals("end", byId.getValue("profile_name").android("ellipsize"))
        assertEquals("0dp", byId.getValue("profile_name").android("layout_width"))
        val footer = byId.getValue("profile_diagnostics")
        assertEquals("match_parent", footer.android("layout_width"))
        assertEquals(listOf("profile_upload_speed", "profile_download_speed"),
            nodes.filter { it.parentNode.isSameNode(footer) }.map { it.android("id").substringAfterLast('/') })
        assertFalse(nodes.any { it.android("minWidth") == "360dp" })
    }

    @Test
    fun qualityAssetsStylesStringsAndNightColorsExist() {
        val sheet = text("src/main/res/layout/layout_exit_ip.xml")
        listOf("address", "location", "score", "score_help", "details", "loading", "status", "retry").forEach { id ->
            assertTrue("missing IP sheet id $id", sheet.contains("@+id/$id"))
        }
        val frame = text("src/main/res/layout/layout_home_sheet.xml")
        assertTrue(frame.contains("@+id/sheet_close"))
        assertTrue(frame.contains("@string/a_close"))
        for (file in listOf("a_shield.xml", "ic_profile_speedometer_outline.xml", "a_node_pulse.xml")) {
            val vector = text("src/main/res/drawable/$file")
            assertTrue(vector.contains("<vector"))
            assertTrue(vector.contains("android:strokeColor="))
        }
        val dialog = text("src/main/res/drawable/bg_ip_quality_dialog.xml")
        assertTrue(dialog.contains("android:radius=\"24dp\""))
        assertTrue(dialog.contains("@color/ip_quality_dialog_surface"))
        val speedFeedback = text("src/main/res/drawable/bg_speed_test_press_feedback.xml")
        assertTrue(speedFeedback.contains("android:state_pressed=\"true\""))
        assertTrue(speedFeedback.contains("#994CAF50"))

        val styles = text("src/main/res/values/lab_styles.xml")
        assertTrue(styles.contains("name=\"LabProfileMetadata\""))
        assertTrue(styles.contains("name=\"ThemeOverlay.SagerNet.IpQualityDialog\""))
        assertTrue(styles.contains("@drawable/bg_ip_quality_dialog"))

        val strings = text("src/main/res/values/strings.xml")
        listOf("profile_preferred_group_description", "profile_latency_description",
            "profile_upload_speed_description", "profile_download_speed_description",
            "profile_speedometer_description",
            "profile_lightning_description", "ip_quality_dialog_title")
            .forEach { assertTrue("missing string $it", strings.contains("name=\"$it\"")) }

        val day = text("src/main/res/values/colors.xml")
        val night = text("src/main/res/values-night/colors.xml")
        listOf("profile_card_icon", "profile_card_accent", "ip_quality_dialog_surface",
            "ip_quality_dialog_separator").forEach { color ->
            assertTrue("missing day color $color", day.contains("name=\"$color\""))
            assertTrue("missing night color $color", night.contains("name=\"$color\""))
        }
    }
}
