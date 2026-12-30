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
            "profile_upload_speed", "profile_download_speed", "profile_leaf", "profile_speedometer",
            "a_node_flag", "a_node_meta", "a_node_actions", "a_node_delay", "a_node_pulse", "a_node_progress")
            .forEach { assertNotNull("missing shared id $it", byId[it]) }
        assertEquals("11sp", byId.getValue("profile_type").android("textSize"))
        assertFalse(byId.containsKey("profile_traffic_row"))
    }

    @Test
    fun separateDiagnosticAndLatencyButtonsHaveFullTouchTargets() {
        val nodes = elements("src/main/res/layout/layout_profile.xml")
        val byId = nodes.associateBy { it.android("id").substringAfterLast('/') }
        for (id in listOf("profile_leaf", "profile_speedometer", "a_node_delay")) {
            val button = byId.getValue(id)
            assertEquals("44dp", button.android("layout_width"))
            assertEquals("44dp", button.android("layout_height"))
        }
        assertEquals("@drawable/bg_speed_test_press_feedback", byId.getValue("profile_speedometer").android("background"))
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
        assertEquals("0dp", byId.getValue("profile_rates").android("layout_width"))
        assertTrue(byId.getValue("profile_leaf").parentNode.isSameNode(byId.getValue("profile_diagnostics")))
        assertTrue(byId.getValue("profile_speedometer").parentNode.isSameNode(byId.getValue("profile_diagnostics")))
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
        for (file in listOf("ic_profile_leaf_outline.xml", "ic_profile_speedometer_outline.xml", "a_node_pulse.xml")) {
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
            "profile_leaf_description", "profile_speedometer_description",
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
