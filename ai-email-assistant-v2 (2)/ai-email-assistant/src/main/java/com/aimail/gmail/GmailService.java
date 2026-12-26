package com.aimail.gmail;

import com.aimail.model.AccountEntity;
import com.aimail.security.TokenCrypto;
import com.aimail.trash.UserDeleteApproval;
import com.google.api.client.auth.oauth2.BearerToken;
import com.google.api.client.auth.oauth2.ClientParametersAuthentication;
import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeFlow;
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.gmail.Gmail;
import com.google.api.services.gmail.model.ListMessagesResponse;
import com.google.api.services.gmail.model.Message;
import com.google.api.services.gmail.model.MessagePart;
import com.google.api.services.gmail.model.MessagePartHeader;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.*;

/**
 * Everything that talks to Gmail. Scope https://mail.google.com/ is required for permanent delete.
 *
 * Permanent delete needs a {@link UserDeleteApproval}, which only TrashService can create.
 */
@Service
public class GmailService {
    private static final List<String> SCOPES = List.of("https://mail.google.com/");
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final int MAX_BODY = 18000;

    private final NetHttpTransport transport;
    private final JsonFactory json = GsonFactory.getDefaultInstance();
    private final TokenCrypto crypto;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String pushTopic;

    public GmailService(TokenCrypto crypto,
                        @Value("${app.google.client-id}") String clientId,
                        @Value("${app.google.client-secret}") String clientSecret,
                        @Value("${app.google.redirect-uri}") String redirectUri,
                        @Value("${app.gmail.push-topic:}") String pushTopic)
            throws GeneralSecurityException, IOException {
        this.crypto = crypto;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.pushTopic = pushTopic;
        this.transport = GoogleNetHttpTransport.newTrustedTransport();
    }

    // ------------------------------------------------------------------ OAuth

    private GoogleAuthorizationCodeFlow flow() {
        return new GoogleAuthorizationCodeFlow.Builder(transport, json, clientId, clientSecret, SCOPES)
                .setAccessType("offline")
                .setApprovalPrompt("force")
                .build();
    }

    public boolean configured() {
        return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
    }

    public String authUrl(String state) {
        return flow().newAuthorizationUrl().setRedirectUri(redirectUri).setState(state).build();
    }

    public record Connected(String email, String refreshToken) {
    }

    public Connected exchangeCode(String code) throws IOException {
        GoogleAuthorizationCodeFlow f = flow();
        GoogleTokenResponse t = f.newTokenRequest(code).setRedirectUri(redirectUri).execute();
        Credential cred = f.createAndStoreCredential(t, "me");
        Gmail g = new Gmail.Builder(transport, json, cred).setApplicationName("AI Email Assistant").build();
        String email = g.users().getProfile("me").execute().getEmailAddress();
        return new Connected(email, t.getRefreshToken());
    }

    private Gmail client(AccountEntity acc) throws IOException {
        Credential cred = new Credential.Builder(BearerToken.authorizationHeaderAccessMethod())
                .setTransport(transport)
                .setJsonFactory(json)
                .setTokenServerEncodedUrl(TOKEN_URL)
                .setClientAuthentication(new ClientParametersAuthentication(clientId, clientSecret))
                .build();
        cred.setRefreshToken(crypto.decrypt(acc.encryptedRefreshToken));
        cred.refreshToken();
        return new Gmail.Builder(transport, json, cred).setApplicationName("AI Email Assistant").build();
    }

    // ------------------------------------------------------------------ Read

    /** Message ids matching a Gmail search query (spam and trash included). */
    public List<String> listIds(AccountEntity acc, String query, int max) throws IOException {
        if (acc.demo()) return List.of();
        Gmail g = client(acc);
        List<String> ids = new ArrayList<>();
        String page = null;
        do {
            Gmail.Users.Messages.List req = g.users().messages().list("me")
                    .setQ(query)
                    .setIncludeSpamTrash(true)
                    .setMaxResults((long) Math.min(100, max - ids.size()));
            if (page != null) req.setPageToken(page);
            ListMessagesResponse r = req.execute();
            if (r.getMessages() != null) {
                for (Message m : r.getMessages()) ids.add(m.getId());
            }
            page = r.getNextPageToken();
        } while (page != null && ids.size() < max);
        return ids;
    }

    /** Current label ids of a message, or empty if Gmail no longer has it (permanently deleted). */
    public Optional<List<String>> labelsOrGone(AccountEntity acc, String gmailId) throws IOException {
        if (acc.demo()) return Optional.of(List.of("TRASH"));
        try {
            Message m = client(acc).users().messages().get("me", gmailId).setFormat("minimal").execute();
            return Optional.of(m.getLabelIds() == null ? List.of() : m.getLabelIds());
        } catch (GoogleJsonResponseException e) {
            if (e.getStatusCode() == 404) return Optional.empty();
            throw e;
        }
    }

    public RawMail fetch(AccountEntity acc, String gmailId) throws IOException {
        if (acc.demo()) throw new IllegalStateException("Demo accounts have no Gmail mailbox");
        Message m = client(acc).users().messages().get("me", gmailId).setFormat("full").execute();
        return parse(m);
    }

    static RawMail parse(Message m) {
        Map<String, String> h = new HashMap<>();
        if (m.getPayload() != null && m.getPayload().getHeaders() != null) {
            for (MessagePartHeader x : m.getPayload().getHeaders()) {
                h.putIfAbsent(x.getName().toLowerCase(Locale.ROOT), x.getValue());
            }
        }
        StringBuilder plain = new StringBuilder();
        StringBuilder html = new StringBuilder();
        if (m.getPayload() != null) collect(m.getPayload(), plain, html);

        List<String> links = new ArrayList<>();
        String text = plain.toString();
        if (!html.isEmpty()) {
            Document doc = Jsoup.parse(html.toString());
            for (Element a : doc.select("a[href]")) {
                String href = a.attr("href");
                if (href.startsWith("http") && links.size() < 60) links.add(href);
            }
            if (text.isBlank()) text = doc.text();
        }
        if (text.length() > MAX_BODY) text = text.substring(0, MAX_BODY);

        return new RawMail(
                m.getId(),
                m.getThreadId(),
                h.getOrDefault("from", ""),
                h.getOrDefault("subject", "(no subject)"),
                m.getSnippet() == null ? "" : m.getSnippet(),
                text.strip(),
                Instant.ofEpochMilli(m.getInternalDate() == null ? System.currentTimeMillis() : m.getInternalDate()),
                h.get("list-unsubscribe"),
                h.get("message-id"),
                m.getLabelIds() == null ? List.of() : m.getLabelIds(),
                links);
    }

    private static void collect(MessagePart p, StringBuilder plain, StringBuilder html) {
        if (p.getBody() != null && p.getBody().getData() != null) {
            String t = new String(p.getBody().decodeData(), java.nio.charset.StandardCharsets.UTF_8);
            if ("text/plain".equals(p.getMimeType())) plain.append(t).append('\n');
            else if ("text/html".equals(p.getMimeType())) html.append(t).append('\n');
        }
        if (p.getParts() != null) {
            for (MessagePart c : p.getParts()) collect(c, plain, html);
        }
    }

    // ------------------------------------------------------------------ Write (reversible)

    public void trash(AccountEntity acc, String gmailId) throws IOException {
        if (acc.demo()) return;
        client(acc).users().messages().trash("me", gmailId).execute();
    }

    public void untrash(AccountEntity acc, String gmailId) throws IOException {
        if (acc.demo()) return;
        client(acc).users().messages().untrash("me", gmailId).execute();
    }

    /** Sends a reply. Only DraftService calls this, and only after the user confirmed in the UI. */
    public void sendReply(AccountEntity acc, String to, String subject, String body,
                          String threadId, String inReplyTo) throws Exception {
        if (acc.demo()) return; // demo mode never sends real mail
        MimeMessage mime = new MimeMessage(Session.getInstance(new Properties()));
        mime.setFrom(new InternetAddress(acc.email));
        mime.setRecipients(jakarta.mail.Message.RecipientType.TO, InternetAddress.parse(to));
        mime.setSubject(subject, "UTF-8");
        mime.setText(body, "UTF-8");
        if (inReplyTo != null && !inReplyTo.isBlank()) {
            mime.setHeader("In-Reply-To", inReplyTo);
            mime.setHeader("References", inReplyTo);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        mime.writeTo(out);

        Message msg = new Message();
        msg.setRaw(Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray()));
        if (threadId != null) msg.setThreadId(threadId);
        client(acc).users().messages().send("me", msg).execute();
    }

    // ------------------------------------------------------------------ Write (irreversible)

    /** Permanently deletes a message from Gmail. Requires proof of a user action. */
    public void permanentDelete(AccountEntity acc, UserDeleteApproval approval) throws IOException {
        if (approval == null || approval.accountId() != acc.id) {
            throw new SecurityException("Permanent delete requires an approval from the account owner");
        }
        if (acc.demo()) return;
        try {
            client(acc).users().messages().delete("me", approval.gmailId()).execute();
        } catch (GoogleJsonResponseException e) {
            if (e.getStatusCode() != 404) throw e; // already gone is fine
        }
    }

    // ------------------------------------------------------------------ Push (optional)

    public boolean pushConfigured() {
        return pushTopic != null && !pushTopic.isBlank();
    }

    /**
     * Asks Gmail to publish a Pub/Sub message whenever the mailbox changes, so we sync in real time instead of
     * polling. Watches last about 7 days; SyncScheduler renews them daily. Never throws.
     */
    public void tryWatch(AccountEntity acc) {
        if (!pushConfigured() || acc.demo()) return;
        try {
            com.google.api.services.gmail.model.WatchRequest req = new com.google.api.services.gmail.model.WatchRequest()
                    .setTopicName(pushTopic)
                    .setLabelIds(List.of("INBOX", "SPAM"));
            client(acc).users().watch("me", req).execute();
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(GmailService.class).warn("Gmail watch failed for {}: {}", acc.email, e.toString());
        }
    }
}
