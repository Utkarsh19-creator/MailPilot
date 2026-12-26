package com.aimail.repo;

import com.aimail.model.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubscriptionRepo extends JpaRepository<Subscription, Long> {
    Optional<Subscription> findByAccountIdAndMerchantKey(Long accountId, String merchantKey);

    Optional<Subscription> findByIdAndAccountId(Long id, Long accountId);

    List<Subscription> findByAccountId(Long accountId);
}
