package com.aimail.ai;

import com.aimail.model.Category;

/** AI (or fallback) verdict on one email. */
public record Analysis(String summary, Category category, int priority, double confidence, String reason) {
}
