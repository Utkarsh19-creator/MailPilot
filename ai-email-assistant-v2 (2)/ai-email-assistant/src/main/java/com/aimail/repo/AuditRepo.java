package com.aimail.repo;

import com.aimail.model.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditRepo extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findTop100ByAccountIdOrderByCreatedAtDesc(Long accountId);
}
