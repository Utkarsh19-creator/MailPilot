package com.aimail.model;

import jakarta.persistence.*;

/** Learned from the user: "always put this sender in category X". */
@Entity
@Table(name = "sender_rules",
        uniqueConstraints = @UniqueConstraint(columnNames = {"accountId", "senderEmail"}))
public class SenderRule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public Long accountId;
    public String senderEmail;

    @Enumerated(EnumType.STRING)
    public Category category;
}
