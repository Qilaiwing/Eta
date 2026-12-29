package io.github.qilaiwing.eta.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ReasoningEffortTest {
    @Test
    fun normalizeSparseEffortsToNearestExplicitInsteadOfDefault() {
        val sparse = ModelReasoningCapabilities(
            supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
            canDisable = true,
        )
        // Default 不参与强度排序：Minimal 落到最近的 Low，而不是 Default。
        assertEquals(ReasoningEffort.LOW, sparse.normalize(ReasoningEffort.MINIMAL))
        assertEquals(ReasoningEffort.LOW, sparse.normalize(ReasoningEffort.MEDIUM))
        assertEquals(ReasoningEffort.HIGH, sparse.normalize(ReasoningEffort.XHIGH))
        assertEquals(ReasoningEffort.HIGH, sparse.normalize(ReasoningEffort.MAX))
        assertEquals(ReasoningEffort.OFF, sparse.normalize(ReasoningEffort.OFF))
        assertEquals(ReasoningEffort.DEFAULT, sparse.normalize(ReasoningEffort.DEFAULT))
    }

    @Test
    fun normalizeWithoutExplicitEffortsFallsBackToDefault() {
        val toggleOnly = ModelReasoningCapabilities(canDisable = true)
        assertEquals(ReasoningEffort.DEFAULT, toggleOnly.normalize(ReasoningEffort.HIGH))
        assertEquals(ReasoningEffort.OFF, toggleOnly.normalize(ReasoningEffort.OFF))
        val mandatory = ModelReasoningCapabilities(mandatory = true)
        assertEquals(ReasoningEffort.DEFAULT, mandatory.normalize(ReasoningEffort.OFF))
        assertEquals(ReasoningEffort.DEFAULT, mandatory.normalize(ReasoningEffort.MINIMAL))
    }

    @Test
    fun intersectProtocolEffortsFiltersUnencodableEffortsAndDisable() {
        val declared = ModelReasoningCapabilities(
            supportedEfforts = listOf(
                ReasoningEffort.MINIMAL,
                ReasoningEffort.LOW,
                ReasoningEffort.MEDIUM,
                ReasoningEffort.MAX,
            ),
            defaultEffort = ReasoningEffort.MAX,
            canDisable = true,
            supportsBudget = true,
            maxBudgetTokens = 32_768,
        )
        val intersected = declared.intersectProtocolEfforts(
            ReasoningDialectLimits(
                explicitEfforts = setOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                canDisable = false,
            ),
        )
        assertEquals(
            listOf(ReasoningEffort.LOW, ReasoningEffort.MAX),
            intersected.supportedEfforts,
        )
        assertEquals(ReasoningEffort.MAX, intersected.defaultEffort)
        assertEquals(false, intersected.canDisable)
        assertEquals(
            listOf(ReasoningEffort.DEFAULT, ReasoningEffort.LOW, ReasoningEffort.MAX),
            intersected.selectableEfforts,
        )
        // 预算字段在交集中保留。
        assertEquals(true, intersected.supportsBudget)
        assertEquals(32_768, intersected.maxBudgetTokens)
    }
}
