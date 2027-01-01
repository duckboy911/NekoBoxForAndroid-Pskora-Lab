package io.nekohasekai.sagernet.ui

import io.nekohasekai.sagernet.widget.segmentWidths
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class GroupSegmentsTest {
    @Test fun distributesOnlyAvailableSpaceAndNeverCompressesAnOverflowingLabel() {
        assertArrayEquals(intArrayOf(), segmentWidths(320, intArrayOf()))
        assertArrayEquals(intArrayOf(93, 93, 92, 92), segmentWidths(370, intArrayOf(68, 48, 62, 80)))
        assertArrayEquals(intArrayOf(60, 170, 80, 60), segmentWidths(370, intArrayOf(50, 160, 70, 50)))
        assertArrayEquals(intArrayOf(158, 144, 144), segmentWidths(370, intArrayOf(158, 144, 144)))
    }
}
