package com.aimail.trash;

/**
 * Proof that the USER asked for a permanent delete.
 *
 * The constructor is package-private on purpose: only {@link TrashService} (same package) can create one,
 * and {@code GmailService.permanentDelete} refuses to run without it. So the classifier, the AI, the sync
 * job and the scheduler cannot permanently delete mail - the compiler enforces it.
 */
public final class UserDeleteApproval {
    private final long accountId;
    private final String gmailId;

    UserDeleteApproval(long accountId, String gmailId) {
        this.accountId = accountId;
        this.gmailId = gmailId;
    }

    public long accountId() {
        return accountId;
    }

    public String gmailId() {
        return gmailId;
    }
}
