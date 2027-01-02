package com.mednexus.billing;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PaymentAllocatorTest {

    private static PaymentAllocator.Line line(long id, String amount, boolean approved) {
        return new PaymentAllocator.Line(id, new BigDecimal(amount), approved);
    }

    @Test
    void unpaidChargesArePendingAndBlocked() {
        var s = PaymentAllocator.allocate(BigDecimal.ZERO, List.of(line(1, "150", false)));
        assertEquals(ChargeStatus.PENDING, s.get(1L).status());
        assertFalse(s.get(1L).cleared());
    }

    @Test
    void partialPaymentCoversOldestChargeFirst() {
        var s = PaymentAllocator.allocate(new BigDecimal("200"), List.of(line(2, "120", false), line(1, "150", false)));
        assertEquals(ChargeStatus.PAID, s.get(1L).status());
        assertEquals(ChargeStatus.PARTIALLY_PAID, s.get(2L).status());
        assertFalse(s.get(2L).cleared());
    }

    @Test
    void approvedChargeIsClearedAndLeavesCashForTheOthers() {
        var s = PaymentAllocator.allocate(new BigDecimal("120"), List.of(line(1, "150", true), line(2, "120", false)));
        assertEquals(ChargeStatus.APPROVED, s.get(1L).status());
        assertEquals(ChargeStatus.PAID, s.get(2L).status());
    }

    @Test
    void medicinesAreReleasedUnitByUnit() {
        var s = PaymentAllocator.allocate(new BigDecimal("10"), List.of(line(1, "84", false)));
        assertEquals(2, PaymentAllocator.coveredUnits(s.get(1L), new BigDecimal("4"), 21));
    }
}
