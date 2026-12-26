package com.aimail.classify;

import com.aimail.ai.AiService;
import com.aimail.ai.Analysis;
import com.aimail.gmail.RawMail;
import com.aimail.model.AccountEntity;
import com.aimail.model.Category;
import com.aimail.model.SenderRule;
import com.aimail.repo.SenderRuleRepo;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Decides the category. Order of authority (highest first):
 * 1. a rule the user taught us   2. autopay/subscription mails -> always IMPORTANT
 * 3. Gmail's own SPAM verdict    4. scam heuristics            5. the AI
 * The AI may only auto-trash when it is very sure; otherwise the mail goes to DOUBTFUL.
 */
@Service
public class ClassifierService {
    private static final double TRASH_CONFIDENCE = 0.9;

    public record Result(Category category, String reason, String summary, int priority, double confidence,
                         AutopayDetector.Info autopay, List<String> flags) {
    }

    private final AiService ai;
    private final AutopayDetector autopay;
    private final PhishingHeuristics phishing;
    private final SenderRuleRepo rules;

    public ClassifierService(AiService ai, AutopayDetector autopay, PhishingHeuristics phishing, SenderRuleRepo rules) {
        this.ai = ai;
        this.autopay = autopay;
        this.phishing = phishing;
        this.rules = rules;
    }

    /** Classifies a real mail for an account (applies that user's learned sender rules). */
    public Result classify(AccountEntity acc, RawMail m) {
        return decide(m, rules.findByAccountIdAndSenderEmail(acc.id, Addr.email(m.from())));
    }

    /** Classifies without any user rules. Used by the accuracy evaluation. */
    public Result evaluate(RawMail m) {
        return decide(m, Optional.empty());
    }

    private Result decide(RawMail m, Optional<SenderRule> rule) {
        AutopayDetector.Info ap = autopay.detect(m.subject(), m.body());
        List<String> flags = phishing.check(m);
        Analysis a = ai.analyze(m);
        boolean gmailSpam = m.labels().contains("SPAM");

        Category cat;
        String reason;
        int priority = a.priority();

        if (rule.isPresent()) {
            cat = rule.get().category;
            reason = "Your rule for this sender";
        } else if (ap.detected() && gmailSpam) {
            cat = Category.DOUBTFUL;
            reason = "Looks like an autopay notice but Gmail marked it spam - possible scam";
        } else if (ap.detected()) {
            cat = Category.IMPORTANT;
            reason = "Autopay / subscription - kept important so you can cancel before money is deducted";
            priority = Math.max(priority, 4);
        } else if (gmailSpam) {
            cat = Category.TRASH;
            reason = "Gmail marked this as spam";
        } else if (a.category() == Category.TRASH && a.confidence() < TRASH_CONFIDENCE) {
            cat = Category.DOUBTFUL;
            reason = "AI thinks it is junk but is not sure enough to trash it: " + a.reason();
        } else if (flags.size() >= 2 && a.category() != Category.TRASH) {
            cat = Category.DOUBTFUL;
            reason = "Several scam signals: " + String.join("; ", flags);
        } else {
            cat = a.category();
            reason = a.reason();
        }
        return new Result(cat, reason, a.summary(), priority, a.confidence(), ap, flags);
    }
}
