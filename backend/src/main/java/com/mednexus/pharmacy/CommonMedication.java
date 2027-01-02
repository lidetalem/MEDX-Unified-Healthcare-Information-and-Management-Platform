package com.mednexus.pharmacy;

import com.mednexus.common.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "common_medication")
@Getter
@Setter
public class CommonMedication extends BaseEntity {

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 40)
    private String strength;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MedicationForm form;

    @Column(name = "dispensing_unit", nullable = false, length = 20)
    private String dispensingUnit;

    @Column(nullable = false)
    private boolean active = true;
}
