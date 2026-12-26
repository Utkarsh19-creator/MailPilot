package com.aimail.service;

import com.aimail.model.AuditLog;
import com.aimail.repo.AuditRepo;
import org.springframework.stereotype.Service;

import java.util.List;

/** Append-only record of everything that changes Gmail: trash, restore, send, permanent delete. */
@Service
public class AuditService {
    private final AuditRepo repo;

    public AuditService(AuditRepo repo) {
        this.repo = repo;
    }

    public void log(Long accountId, String action, String detail) {
        AuditLog a = new AuditLog();
        a.accountId = accountId;
        a.action = action;
        a.detail = detail != null && detail.length() > 1000 ? detail.substring(0, 1000) : detail;
        repo.save(a);
    }

    public List<AuditLog> recent(Long accountId) {
        return repo.findTop100ByAccountIdOrderByCreatedAtDesc(accountId);
    }
}
