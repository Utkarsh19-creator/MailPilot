package com.aimail.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** A recurring charge detected from autopay / renewal / trial emails. One row per merchant. */
@Entity
@Table(name = "subscriptions",
        uniqueConstraints = @UniqueConstraint(columnNames = {"accountId", "merchantKey"}))
public class Subscription {
    public enum Status { ACTIVE, CANCELLED, DISMISSED }

    public enum Period { WEEKLY, MONTHLY, YEARLY }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public Long accountId;
    public String merchantKey;
    public String merchant;

    @Column(precision = 14, scale = 2)
    public BigDecimal amount;
    public String currency;

    @Enumerated(EnumType.STRING)
    public Period period = Period.MONTHLY;

    public LocalDate nextCharge;

    @Enumerated(EnumType.STRING)
    public Status status = Status.ACTIVE;

    public Long sourceEmailId;
    public Instant lastSeen = Instant.now();
}
