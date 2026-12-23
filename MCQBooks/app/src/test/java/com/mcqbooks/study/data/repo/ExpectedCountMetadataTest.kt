package com.mcqbooks.study.data.repo

import org.junit.Assert.assertEquals
import org.junit.Test

class ExpectedCountMetadataTest {
    @Test fun manualExpectedCountsSurviveAndCanExplicitlyClearManifestCounts() {
        var metadata = withManualExpectedCountMetadata(1, 15)
        metadata = withManualExpectedCountMetadata(2, null, metadata)
        assertEquals(mapOf(1 to 15, 2 to null), manualExpectedCountsFromMetadata(metadata))
        metadata = withManualExpectedCountMetadata(3, 0, metadata)
        assertEquals(mapOf(1 to 15, 2 to null, 3 to 0), manualExpectedCountsFromMetadata(metadata))
    }
}
