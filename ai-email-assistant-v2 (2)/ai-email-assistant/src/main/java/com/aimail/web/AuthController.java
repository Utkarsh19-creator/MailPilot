package com.aimail.web;

import com.aimail.gmail.GmailService;
import com.aimail.model.AccountEntity;
import com.aimail.repo.AccountRepo;
import com.aimail.security.TokenCrypto;
import com.aimail.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;

/**
 * "Login with Google". We never see or store the Google password - only an OAuth refresh token,
 * encrypted with AES-256-GCM.
 */
@RestController
public class AuthController {
    private final GmailService gmail;
    private final AccountRepo accounts;
    private final TokenCrypto crypto;
    private final CurrentAccount current;
    private final AuditService audit;

    public AuthController(GmailService gmail, AccountRepo accounts, TokenCrypto crypto,
                          CurrentAccount current, AuditService audit) {
        this.gmail = gmail;
        this.accounts = accounts;
        this.crypto = crypto;
        this.current = current;
        this.audit = audit;
    }

    @GetMapping("/auth/login")
    public void login(HttpSession session, HttpServletResponse res) throws IOException {
        if (!gmail.configured()) {
            res.sendError(500, "Set GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET first (see README).");
            return;
        }
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        String state = HexFormat.of().formatHex(b);
        session.setAttribute("oauthState", state);
        res.sendRedirect(gmail.authUrl(state));
    }

    @GetMapping("/auth/callback")
    public void callback(@RequestParam(required = false) String code,
                         @RequestParam(required = false) String state,
                         @RequestParam(required = false) String error,
                         HttpSession session, HttpServletRequest req, HttpServletResponse res) throws IOException {
        Object expected = session.getAttribute("oauthState");
        session.removeAttribute("oauthState");
        if (error != null || code == null || expected == null || !expected.equals(state)) {
            res.sendError(400, "Google sign-in was cancelled or the state did not match.");
            return;
        }
        GmailService.Connected c = gmail.exchangeCode(code);
        AccountEntity acc = accounts.findByEmail(c.email()).orElseGet(AccountEntity::new);
        acc.email = c.email();
        if (c.refreshToken() != null) {
            acc.encryptedRefreshToken = crypto.encrypt(c.refreshToken());
        } else if (acc.encryptedRefreshToken == null) {
            res.sendError(400, "Google did not return a refresh token. Remove the app at myaccount.google.com/permissions and retry.");
            return;
        }
        acc = accounts.save(acc);
        req.changeSessionId();   // new session id after login (prevents session fixation)
        session.setAttribute("accountId", acc.id);
        audit.log(acc.id, "LOGIN", "Connected " + acc.email);
        gmail.tryWatch(acc);
        res.sendRedirect("/");
    }

    @GetMapping("/api/me")
    public Map<String, Object> me(HttpSession session) {
        AccountEntity a = current.require(session);
        return Map.of("email", a.email, "lastSyncAt", String.valueOf(a.lastSyncAt));
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(HttpSession session) {
        session.invalidate();
        return ResponseEntity.noContent().build();
    }

    /** Forget this account locally (token + cached mail). Does NOT touch anything in Gmail. */
    @DeleteMapping("/api/account")
    public ResponseEntity<Void> disconnect(HttpSession session, @RequestParam(defaultValue = "false") boolean confirm) {
        if (!confirm) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "confirm=true required");
        AccountEntity a = current.require(session);
        accounts.delete(a);
        session.invalidate();
        return ResponseEntity.noContent().build();
    }
}
