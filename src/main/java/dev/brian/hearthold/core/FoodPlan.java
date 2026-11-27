package dev.brian.hearthold.core;

/**
 * Daily food: every citizen eats one meal. Planted farmland feeds villagers directly; whoever the
 * fields cannot feed eats from the granary (food in chests/barrels near the village center).
 */
public final class FoodPlan {
	private FoodPlan() {}

	/** Planted farmland blocks that feed one villager. */
	public static final int FARMLAND_PER_VILLAGER = 6;
	/** Nutrition of one granary meal (a loaf of bread). */
	public static final int MEAL_NUTRITION = 5;
	/** Containers within this many blocks of the village center are the granary. */
	public static final int GRANARY_RADIUS = 6;

	public record Plan(int fedByFields, int fromGranary, int hungry, int nutritionToTake) {}

	public static int fieldSupport(int plantedFarmland) {
		return Math.max(0, plantedFarmland) / FARMLAND_PER_VILLAGER;
	}

	public static int farmlandNeeded(int citizens) {
		return Math.max(0, citizens) * FARMLAND_PER_VILLAGER;
	}

	public static Plan plan(int citizens, int fieldSupport, int granaryNutrition) {
		int fields = Math.min(citizens, Math.max(0, fieldSupport));
		int rest = citizens - fields;
		int granary = Math.min(rest, Math.max(0, granaryNutrition) / MEAL_NUTRITION);
		return new Plan(fields, granary, rest - granary, granary * MEAL_NUTRITION);
	}
}
