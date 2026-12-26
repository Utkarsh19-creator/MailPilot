package com.aimail.repo;

import com.aimail.model.SenderRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SenderRuleRepo extends JpaRepository<SenderRule, Long> {
    Optional<SenderRule> findByAccountIdAndSenderEmail(Long accountId, String senderEmail);
}
