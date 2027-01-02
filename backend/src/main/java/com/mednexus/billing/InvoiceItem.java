package com.mednexus.billing;

import com.mednexus.common.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "invoice_item")
@Getter
@Setter
public class InvoiceItem extends TenantEntity {

    @Column(name = "invoice_id", nullable = false)
    private Long invoiceId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private ItemCategory category;

    @Column(nullable = false, length = 200)
    private String description;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    /** Which service created the charge; null only on lines made before payment authorization existed. */
    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", length = 20)
    private SourceType sourceType;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(nullable = false)
    private boolean cancelled;

    @Enumerated(EnumType.STRING)
    @Column(name = "auth_type", length = 20)
    private AuthorizationType authType;

    @Column(name = "auth_reason", length = 300)
    private String authReason;

    @Column(name = "auth_reference", length = 80)
    private String authReference;

    @Column(name = "auth_by")
    private Long authBy;

    @Column(name = "auth_at")
    private java.time.LocalDateTime authAt;
}
