package dev.brian.hearthold.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FoodPlanTest {
	@Test
	void fieldsFeedOneVillagerPerPlotSize() {
		assertEquals(0, FoodPlan.fieldSupport(FoodPlan.FARMLAND_PER_VILLAGER - 1));
		assertEquals(2, FoodPlan.fieldSupport(FoodPlan.FARMLAND_PER_VILLAGER * 2 + 3));
	}

	@Test
	void shortfallComesFromGranary() {
		FoodPlan.Plan p = FoodPlan.plan(5, 2, FoodPlan.MEAL_NUTRITION * 2);
		assertEquals(2, p.fromGranary());
		assertEquals(1, p.hungry());
		assertEquals(FoodPlan.MEAL_NUTRITION * 2, p.nutritionToTake());
	}

	@Test
	void enoughFieldsMeansNoGranaryUse() {
		FoodPlan.Plan p = FoodPlan.plan(3, 10, 1000);
		assertEquals(0, p.fromGranary());
		assertEquals(0, p.hungry());
		assertEquals(0, p.nutritionToTake());
	}

	@Test
	void farmlandNeededForAll() {
		assertEquals(3 * FoodPlan.FARMLAND_PER_VILLAGER, FoodPlan.farmlandNeeded(3));
	}
}
