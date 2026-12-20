package com.mednexus.billing;

import com.mednexus.common.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "service_item")
@Getter
@Setter
public class ServiceItem extends TenantEntity {

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price = BigDecimal.ZERO;

    /** Added automatically to every new invoice (for example the consultation fee). */
    @Column(name = "auto_add", nullable = false)
    private boolean autoAdd;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;
}