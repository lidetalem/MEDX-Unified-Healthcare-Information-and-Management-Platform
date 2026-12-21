package com.mednexus.notification;

import com.mednexus.common.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "notification")
@Getter
@Setter
public class Notification extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 30)
    private String type;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 500)
    private String message;

    /** Front-end route to open when the notification is clicked. */
    @Column(length = 120)
    private String link;

    @Column(name = "is_read", nullable = false)
    private boolean read = false;
}
