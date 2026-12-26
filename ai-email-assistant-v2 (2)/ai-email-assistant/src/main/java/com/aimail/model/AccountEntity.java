package com.aimail.model;

import jakarta.persistence.*;
import java.time.Instant;

/** A connected Gmail account. Only the ENCRYPTED OAuth refresh token is stored - never a password. */
@Entity
@Table(name = "accounts")
public class AccountEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(unique = true, nullable = false)
    public String email;

    @Column(length = 2000, nullable = false)
    public String encryptedRefreshToken;

    public Instant createdAt = Instant.now();
    public Instant lastSyncAt;

    /** Demo accounts live only in this app: every Gmail call is skipped for them. */
    public boolean demo() {
        return email != null && email.endsWith("@demo.local");
    }
}
