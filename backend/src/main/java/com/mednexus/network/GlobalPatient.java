package com.mednexus.network;

import com.mednexus.common.BaseEntity;
import com.mednexus.patient.Gender;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** One real person, recognised by every institution on the network. */
@Entity
@Table(name = "global_patient")
@Getter
@Setter
public class GlobalPatient extends BaseEntity {

    /** Public identifier shown to patients and staff, e.g. MNX-0000000042. */
    @Column(name = "global_id", nullable = false, unique = true, length = 20)
    private String globalId;

    @Column(name = "first_name", nullable = false, length = 60)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 60)
    private String lastName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Gender gender;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Column(nullable = false, length = 20)
    private String phone;

    /** Government ID, used to recognise the same person at another institution. */
    @Column(name = "national_id", length = 40)
    private String nationalId;

    @Column(name = "activation_code_hash", length = 128)
    private String activationCodeHash;

    @Column(name = "activation_expires_at")
    private LocalDateTime activationExpiresAt;
}
