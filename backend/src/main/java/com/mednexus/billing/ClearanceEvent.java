package com.mednexus.billing;

import com.mednexus.common.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "clearance_event")
@Getter
@Setter
public class ClearanceEvent extends TenantEntity {

    @Column(name = "invoice_id", nullable = false)
    private Long invoiceId;

    @Column(name = "invoice_item_id")
    private Long invoiceItemId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ClearanceAction action;

    /** PAID, or the type of approval the action relied on. */
    @Column(length = 20)
    private String basis;

    @Column(precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 300)
    private String reason;

    @Column(name = "staff_id", nullable = false)
    private Long staffId;
}
