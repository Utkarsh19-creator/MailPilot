# MailPilot — the AI inbox that guards your money

> Gmail organises your inbox. **MailPilot guards your money and never acts without you.**

It reads your Gmail, summarises and sorts every email, tracks every subscription and autopay charge so you can
cancel in time, writes a draft reply to each email, and then **waits for your click**. Spam goes to Trash;
**only you can ever delete from Trash**, and deleting there deletes it in Gmail too.

## Quick start (60 seconds, no Google account needed)

```bash
cp .env.example .env            # optional: add ANTHROPIC_API_KEY for the AI features
docker compose up --build
```

Open <http://localhost:8080>. The first screen is **Sign in with Google** (set `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` in `.env` first, see Google setup below).
After sign-in press **Sync Gmail** to fetch and triage your mail.

Without Docker (needs JDK 21 and Maven; uses an embedded H2 database, no Kafka/Redis):

```bash
mvn spring-boot:run             # then open http://localhost:8080
```

## What it does

| Feature | How |
|---|---|
| **Subscription Guard** | Autopay / renewal / trial emails → live list with amount, next charge date, monthly total, `.ics` calendar reminder (alerts 3 days and 1 day before) and an AI-drafted cancellation request |
| Summaries + 4 categories | Important / Promotional / Doubtful / Trash, with a one-line reason for every decision |
| AI draft for every email | Drafts stay `PENDING`; sending needs your click **and** `"confirmed": true` on the API |
| Safe trash | Spam → Gmail Trash (reversible). Permanent delete exists only in `TrashService`; `GmailService.permanentDelete` refuses to run without a `UserDeleteApproval` that only `TrashService` can construct. No scheduled job deletes anything |
| Two-way Gmail sync | Delete in the app ⇒ deleted in Gmail. Mail you trash/restore/delete in Gmail is mirrored back |
| Scam signals | Urgent wording, brand impersonation, raw-IP and shortened links, credential requests → Doubtful, with an AI "explain the risk" button |
| Agentic actions | One click extracts calendar events (→ `.ics`), invoices and follow-ups from an email |
| Ask your inbox | "What did the bank email me about?" — answered from your own mail only, with the source emails listed |
| Accuracy dashboard | Runs the classifier on 44 hand-labelled emails; reports accuracy and the **false-trash rate** |
| Privacy | Card numbers (Luhn-checked), OTPs, CVV, Aadhaar, PAN and passwords are redacted **before** any text reaches an LLM. Optional local model via Ollama |
| Audit log | Every trash, restore, send and permanent delete |

## Architecture

```
 Gmail ──(Pub/Sub push or 5-min poll)──▶ EmailSyncService ──ids──▶ ┌──────────────┐
                                           │  Redis: sync lock     │ Kafka topic  │  mail.ingest (3 partitions)
                                           ▼                       │ (or inline)  │
                                     reconcile trash               └──────┬───────┘
                                                                          ▼  3 parallel consumers, 2 retries, then mail.ingest.DLT
                              MailProcessor: fetch → classify → auto-trash → store → subscriptions → AI draft
                                      │                │
                              ClassifierService   Postgres (H2 locally)
                    user rule ▸ autopay ▸ Gmail spam ▸ scam heuristics ▸ AI
                                      │
                      AiService (Claude / Ollama) ◀── Redactor ──  Redis: AI result cache (7 days)
 Browser ◀── REST + dashboard ──  rate limit (Redis)  ·  CSRF header  ·  session cookie  ·  /actuator/prometheus
```

- **Kafka off** (default locally): the same `MailProcessor` runs inline — the app works without a broker.
- **Redis off** (default locally): an in-memory store with the same interface is used.
- `docker compose --profile tools up` adds Kafka UI on <http://localhost:8081>; `--profile local-ai` adds Ollama.
- Metrics: `GET /actuator/prometheus` (e.g. `mailpilot_mail_processed_total{category=…}`).

## Connect your real Gmail

1. **Google Cloud Console** → new project → enable **Gmail API**.
2. **OAuth consent screen**: External, add your Gmail as a *test user*, add scope `https://mail.google.com/`
   (needed for permanent delete).
3. **Credentials → OAuth client ID → Web application**, redirect URI `http://localhost:8080/auth/callback`.
4. Put `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` in `.env` (or export them) and restart.

Only an **AES-256-GCM encrypted OAuth refresh token** is stored. A Google password is never requested.

### Optional: real-time updates with Gmail push
Create a Pub/Sub topic, grant `gmail-api-push@system.gserviceaccount.com` the *Publisher* role, create a **push**
subscription to `https://<your-host>/gmail/push?token=<GMAIL_PUSH_TOKEN>`, and set `GMAIL_PUSH_TOPIC` and
`GMAIL_PUSH_TOKEN`. Polling continues as a safety net.

## Configuration

| Variable | Purpose |
|---|---|
| `ANTHROPIC_API_KEY`, `ANTHROPIC_MODEL` | Claude for triage, drafts, actions, Q&A (offline rules if unset) |
| `AI_PROVIDER=ollama`, `OLLAMA_URL`, `OLLAMA_MODEL` | Keep all email text on your machine |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI` | Gmail login |
| `EMAIL_APP_ENC_KEY` | 32 random bytes, base64 (`openssl rand -base64 32`) for token encryption |
| `APP_DEMO` | Developer-only seeded mailbox. Keep `false`: the UI no longer has a demo button |
| `POSTGRES_*` | Database credentials for Docker |

## Demo script (3 minutes)

1. **Hook (20 s):** "Gmail sorts your mail. Nobody tells you a ₹1,499 charge is coming."
2. Sign in with Google, press **Sync Gmail** → Overview shows what needs attention (renewals, drafts, doubtful mail).
3. **Subscriptions:** a charge in 3 days → *Reminder* (calendar) → *Draft cancellation* → show the draft, **do not send**: "nothing leaves without my click".
4. **Doubtful:** open a scam-flagged email → *Explain the risk*.
5. **Safe trash:** open Trash → "only I can delete, and it deletes in Gmail too". Show the activity log.
6. **Ask your inbox:** "what is due this month?"
7. **Proof:** run the **accuracy evaluation** on the Overview; show the false-trash rate. Mention Kafka + Redis + Postgres under the hood.

## Honest notes
- Gmail purges its own Trash after 30 days; that cannot be turned off. Your local copy stays until you delete it.
- In Google's *Testing* mode refresh tokens expire after 7 days; publish the app (*In production*) for personal use.
- Google restricts the full-mailbox scope for public apps (security review required). Fine for a prototype with test users and for demo mode.
- Schema is managed by Hibernate `ddl-auto: update` — fine for a hackathon; use Flyway for production.
- Run `mvn test` for the unit tests (autopay + scam detection, redaction, subscription parsing, calendar files, metrics, KV store).

## Layout
```
src/main/java/com/aimail
  gmail/    GmailService (OAuth, fetch, trash, send, push watch, guarded permanent delete)
  ai/       AiService (Claude | Ollama | offline) + Analysis
  privacy/  Redactor
  classify/ ClassifierService, AutopayDetector, PhishingHeuristics
  ingest/   IngestQueue (Kafka | inline), MailProcessor, KafkaConfig, IngestConsumer
  sync/     EmailSyncService (two-way, locked), SyncScheduler
  subs/     SubscriptionService, SubscriptionParser, Ics
  draft/    DraftService (confirmation-gated send)
  trash/    TrashService, UserDeleteApproval (the delete guard)
  assistant/ AssistantService (ask, explain, actions)
  eval/     EvalService, EvalMetrics
  demo/     DemoService, DemoMails
  infra/    KeyValueStore (Redis | memory), RateLimiter
  web/      REST controllers, CSRF + rate-limit filters, Gmail push receiver
src/main/resources/static   dashboard (index.html, app.css, app.js)
src/main/resources/eval     labelled-emails.json (44 samples)
Dockerfile · docker-compose.yml · .env.example
```
