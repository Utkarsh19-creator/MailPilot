package com.aimail.web;

import com.aimail.model.AccountEntity;
import com.aimail.repo.AccountRepo;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Resolves the logged-in Gmail account from the session; every API call is scoped to it. */
@Component
public class CurrentAccount {
    private final AccountRepo accounts;

    public CurrentAccount(AccountRepo accounts) {
        this.accounts = accounts;
    }

    public AccountEntity require(HttpSession session) {
        Object id = session.getAttribute("accountId");
        if (!(id instanceof Long accountId)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return accounts.findById(accountId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }
}
