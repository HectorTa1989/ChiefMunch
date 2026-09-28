package com.hectorta.chiefmunch.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Plan naming — the parts of [BillingManager] that don't need a store.
 * Mirrors ios/ChiefMunchTests/StoreManagerTests.swift.
 */
class BillingPlanTest {

    @Test
    fun `a one-off purchase is not priced per period`() {
        assertEquals("$99.99 once", BillingManager.detailFor("$99.99", PlanPeriod.LIFETIME))
        assertEquals("$59.99 / year", BillingManager.detailFor("$59.99", PlanPeriod.YEARLY))
        assertEquals("$9.99 / month", BillingManager.detailFor("$9.99", PlanPeriod.MONTHLY))
        // "$4.99 / period" would be worse than saying nothing about the period.
        assertEquals("$4.99", BillingManager.detailFor("$4.99", PlanPeriod.OTHER))
    }

    @Test
    fun `only yearly and lifetime are badged`() {
        assertEquals("Best Value", BillingManager.badgeFor(PlanPeriod.YEARLY))
        assertEquals("One-time", BillingManager.badgeFor(PlanPeriod.LIFETIME))
        assertNull(BillingManager.badgeFor(PlanPeriod.MONTHLY))
        assertNull(BillingManager.badgeFor(PlanPeriod.WEEKLY))
    }

    @Test
    fun `plans are ordered best value first`() {
        val order = listOf(PlanPeriod.WEEKLY, PlanPeriod.MONTHLY, PlanPeriod.LIFETIME, PlanPeriod.YEARLY)
            .sortedBy { it.ordinal }
        assertEquals(
            listOf(PlanPeriod.YEARLY, PlanPeriod.LIFETIME, PlanPeriod.MONTHLY, PlanPeriod.WEEKLY),
            order
        )
    }

    @Test
    fun `titles fall back to the store name`() {
        assertEquals("Lifetime", BillingManager.titleFor(PlanPeriod.LIFETIME, "ignored"))
        assertEquals("ChiefMunch Plus", BillingManager.titleFor(PlanPeriod.OTHER, "ChiefMunch Plus"))
    }

    @Test
    fun `plan titles are read from whatever the product id is called`() {
        assertEquals("Lifetime", BillingManager.titleForProductId("chiefmunch.plus.lifetime"))
        assertEquals("Lifetime", BillingManager.titleForProductId("lifetime"))
        assertEquals("Yearly", BillingManager.titleForProductId("chiefmunch_plus:annual"))
        assertEquals("Monthly", BillingManager.titleForProductId("monthly"))
        assertNull(BillingManager.titleForProductId("something_else"))
    }

    @Test
    fun `both entitlement names count as Plus`() {
        // The dashboard may call it either; iOS and the AI proxy agree.
        assertEquals(listOf("plus", "chiefmunch_pro"), BillingManager.ENTITLEMENT_IDS)
    }
}
