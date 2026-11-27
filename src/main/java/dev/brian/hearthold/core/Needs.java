package dev.brian.hearthold.core;

/**
 * Everything the dawn check found out about one citizen.
 *
 * @param hungryDays consecutive days without a meal (0 = fed today)
 * @param child      children never strike or leave and are tax-exempt
 */
public record Needs(Housing housing, int hungryDays, Job job, TaxRate taxRate, Tier tier, boolean golemNearby,
		boolean child) {
}
