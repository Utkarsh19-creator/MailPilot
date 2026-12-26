package com.aimail.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;

/** AES-256-GCM encryption for OAuth refresh tokens at rest. */
@Component
public class TokenCrypto {
    private static final SecureRandom RNG = new SecureRandom();
    private final SecretKey key;

    public TokenCrypto(@Value("${app.crypto-key:}") String base64Key) throws IOException {
        byte[] raw;
        if (base64Key != null && !base64Key.isBlank()) {
            raw = Base64.getDecoder().decode(base64Key.trim());
        } else {
            Path p = Path.of("data", "enc.key");
            if (Files.exists(p)) {
                raw = Base64.getDecoder().decode(Files.readString(p).trim());
            } else {
                raw = new byte[32];
                RNG.nextBytes(raw);
                Files.createDirectories(p.getParent());
                Files.writeString(p, Base64.getEncoder().encodeToString(raw));
                p.toFile().setReadable(false, false);
                p.toFile().setReadable(true, true);
                p.toFile().setWritable(false, false);
                p.toFile().setWritable(true, true);
            }
        }
        if (raw.length != 32) {
            throw new IllegalStateException("EMAIL_APP_ENC_KEY must be 32 bytes, base64 encoded");
        }
        this.key = new SecretKeySpec(raw, "AES");
    }

    public String encrypt(String plain) {
        try {
            byte[] iv = new byte[12];
            RNG.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
            byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            return Base64.getEncoder().encodeToString(out);
        } catch (Exception e) {
            throw new IllegalStateException("encrypt failed", e);
        }
    }

    public String decrypt(String encoded) {
        try {
            byte[] all = Base64.getDecoder().decode(encoded);
            byte[] iv = new byte[12];
            System.arraycopy(all, 0, iv, 0, 12);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            return new String(c.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("decrypt failed", e);
        }
    }
}
