package io.nekohasekai.sagernet.ui

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test

class GroupSubscriptionRowResourceTest {
    private fun resource(path: String): File = listOf(File("src/main/res/$path"), File("app/src/main/res/$path"))
        .first { it.isFile }
    private fun text(path: String) = resource(path).readText().replace("\r\n", "\n")

    @Test fun roundedSubscriptionCardSeparatesProgressFromHeaderActions() {
        val xml = text("layout/layout_group_item.xml")
        assertTrue(xml.contains("@drawable/a_card_bg"))
        assertTrue(text("drawable/a_card_bg.xml").contains("<corners"))
        assertTrue(xml.contains("@drawable/a_section_divider"))
        assertTrue(xml.contains("android:showDividers=\"middle\""))
        val footer = xml.substringAfter("@+id/group_footer")
        for (id in listOf("group_traffic", "group_expiry", "group_usage", "subscription_update_progress")) {
            assertTrue("Missing footer field $id", footer.contains("@+id/$id"))
        }
        assertFalse(footer.contains("@+id/group_name"))
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(resource("layout/layout_group_item.xml"))
    }

    @Test fun groupRowTopActionsUseOutlineVectors() {
        val xml = text("layout/layout_group_item.xml")
        for (icon in listOf("a_section_pin", "a_section_edit", "a_section_dots")) {
            assertTrue(xml.contains("@drawable/$icon"))
            val vector = text("drawable/$icon.xml")
            assertTrue(vector.contains("android:fillColor=\"@android:color/transparent\""))
            assertTrue(vector.contains("android:strokeColor="))
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(resource("drawable/$icon.xml"))
        }
        val menu = text("menu/add_group_menu.xml")
        assertTrue(menu.contains("@drawable/ic_group_update_all_outline"))
        assertTrue(menu.contains("@drawable/ic_group_add_outline"))
    }
}
