package io.nekohasekai.sagernet.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class PreferredGroupLayoutContractTest {
    private fun projectFile(path: String): String = listOf(
        File(path),
        File("app/$path")
    ).first { it.isFile }.readText().replace("\r\n", "\n")

    @Test fun preferredListReusesOrdinaryLayoutPreferenceAndSpanLogic() {
        val fragment = projectFile("src/main/java/io/nekohasekai/sagernet/ui/PreferredGroupFragment.kt")
        assertTrue(fragment.contains("DataStore.groupLayoutMode == 1"))
        assertTrue(fragment.contains("FixedGridLayoutManager(recyclerView, 2)"))
        assertTrue(fragment.contains("FixedLinearLayoutManager(recyclerView)"))
        assertTrue(fragment.contains("fun switchLayoutMode()"))
    }

    @Test fun ordinaryLayoutSwitchAlsoUpdatesPreferredFragments() {
        val configuration = projectFile("src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt")
        assertTrue(configuration.contains("preferredGroupFragments.values.forEach"))
        assertTrue(configuration.contains("fragment.switchLayoutMode()"))
        assertTrue(configuration.contains("preferredGroupFragments[groupList[position].id] = fragment"))
    }

    @Test fun preferredRowsKeepSharedProfileLayoutAndCompactDoubleColumnActions() {
        val fragment = projectFile("src/main/java/io/nekohasekai/sagernet/ui/PreferredGroupFragment.kt")
        assertTrue(fragment.contains("LayoutProfileBinding.inflate("))
        assertTrue(fragment.contains("holder.visuals.bindActions("))
        assertTrue(fragment.contains("getItemViewType(position: Int) = if (isDoubleColumn()) 1 else 0"))
        assertTrue(fragment.contains("showUpwardActionMenu("))
        assertTrue(fragment.contains("UpwardAction(R.id.action_edit"))
        assertTrue(fragment.contains("R.id.action_edit -> sourceAction(node, R.id.edit)"))
        assertTrue(fragment.contains("R.id.action_share -> sourceAction(node, R.id.share)"))
        assertTrue(fragment.contains("R.id.action_delete -> sourceAction(node, R.id.remove)"))
    }

    @Test fun preferredListKeepsBottomInsetAndNightSafeSharedResources() {
        val fragment = projectFile("src/main/java/io/nekohasekai/sagernet/ui/PreferredGroupFragment.kt")
        assertTrue(fragment.contains("setPadding(horizontalPadding, topPadding, horizontalPadding, bottomPadding)"))
        assertTrue(fragment.contains("resources.getDimensionPixelSize(R.dimen.main_list_padding_bottom)"))
        assertTrue(fragment.contains("clipToPadding = false"))
        assertFalse(fragment.contains("Color.WHITE"))
        assertFalse(fragment.contains("Color.BLACK"))
    }
}
