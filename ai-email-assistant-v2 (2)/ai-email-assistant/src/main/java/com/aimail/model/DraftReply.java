package com.aimail.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "drafts", indexes = @Index(columnList = "accountId,status"))
public class DraftReply {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public Long accountId;
    public Long emailId;

    @Column(length = 10000)
    public String body;
    public String tone;

    @Enumerated(EnumType.STRING)
    public DraftStatus status = DraftStatus.PENDING;

    public Instant createdAt = Instant.now();
    public Instant sentAt;
}
