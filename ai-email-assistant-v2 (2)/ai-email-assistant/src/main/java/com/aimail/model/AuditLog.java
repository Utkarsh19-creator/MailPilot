package com.aimail.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "audit_log", indexes = @Index(columnList = "accountId,createdAt"))
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public Long accountId;
    public String action;
    @Column(length = 1000)
    public String detail;
    public Instant createdAt = Instant.now();
}
