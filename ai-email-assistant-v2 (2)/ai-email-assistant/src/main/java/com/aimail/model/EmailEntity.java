package com.aimail.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "emails",
        uniqueConstraints = @UniqueConstraint(columnNames = {"accountId", "gmailId"}),
        indexes = {@Index(columnList = "accountId,category"), @Index(columnList = "accountId,receivedAt")})
public class EmailEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public Long accountId;
    public String gmailId;
    public String threadId;
    public String messageIdHeader;

    @Column(length = 500)
    public String sender;
    public String senderEmail;
    @Column(length = 1000)
    public String subject;
    @Column(length = 1000)
    public String snippet;
    @Column(length = 20000)
    public String body;
    @Column(length = 2000)
    public String summary;

    @Enumerated(EnumType.STRING)
    public Category category;
    @Column(length = 500)
    public String categoryReason;
    public int priority;          // 1 (low) .. 5 (urgent)
    public double confidence;

    // autopay / subscription protection
    public boolean autopay;
    public boolean autopayUpcoming;
    public String autopayAmount;
    public String autopayDate;

    @Column(length = 1000)
    public String unsubscribeUrl;
    @Column(length = 1000)
    public String flags;          // phishing heuristics, '|' separated

    public boolean trashed;       // currently sitting in Gmail Trash
    public boolean autoTrashed;   // moved there by the assistant (not by the user)
    public boolean userOverride;  // user chose the category

    public Instant receivedAt;
    public Instant createdAt = Instant.now();
}
