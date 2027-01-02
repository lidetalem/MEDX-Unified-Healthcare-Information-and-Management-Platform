package com.mednexus.billing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Shares the money paid on an invoice among its charges: oldest charge first, and charges that already have an
 * approval last, so that cash goes to the services that still need it. Pure logic with no framework code.
 */
public final class PaymentAllocator {

    private PaymentAllocator() {}

    public record Line(Long id, BigDecimal amount, boolean approved) {}

    public record Share(BigDecimal covered, ChargeStatus status) {
        public boolean cleared() {
            return status == ChargeStatus.PAID || status == ChargeStatus.APPROVED;
        }
    }

    public static Map<Long, Share> allocate(BigDecimal paid, List<Line> lines) {
        List<Line> ordered = new ArrayList<>(lines);
        ordered.sort(Comparator.comparing(Line::approved).thenComparing(Line::id));
        BigDecimal left = paid.max(BigDecimal.ZERO);
        Map<Long, Share> shares = new HashMap<>();
        for (Line line : ordered) {
            BigDecimal covered = left.min(line.amount());
            left = left.subtract(covered);
            ChargeStatus status;
            if (covered.compareTo(line.amount()) >= 0) status = ChargeStatus.PAID;
            else if (line.approved()) status = ChargeStatus.APPROVED;
            else if (covered.signum() > 0) status = ChargeStatus.PARTIALLY_PAID;
            else status = ChargeStatus.PENDING;
            shares.put(line.id(), new Share(covered, status));
        }
        return shares;
    }

    /** How many whole units of a charge have been paid for (medicines can be dispensed in part). */
    public static int coveredUnits(Share share, BigDecimal unitPrice, int quantity) {
        if (share.cleared()) return quantity;
        return Math.min(quantity, share.covered().divide(unitPrice, 0, RoundingMode.DOWN).intValue());
    }
}
