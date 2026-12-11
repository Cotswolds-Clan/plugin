package com.cotswoldsclan.companion.report;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** The rules of "How the plugin applies them" in docs/api.md, with the documented values. */
public class ThresholdFilterTest
{
	private final ThresholdFilter filter = new ThresholdFilter();

	@Test
	public void lootClearsAtTheMinimumValue()
	{
		assertFalse(filter.loot(299_999));
		assertTrue(filter.loot(300_000));
		assertTrue(filter.loot(1_520_050));
	}

	@Test
	public void aLevelClearsAtTheMilestonesAndEveryLevelFromEighty()
	{
		assertFalse(filter.level("Fishing", 49));
		assertTrue(filter.level("Fishing", 50));
		assertFalse(filter.level("Fishing", 55));
		assertTrue(filter.level("Fishing", 70));
		assertFalse(filter.level("Fishing", 79));
		assertTrue(filter.level("Fishing", 80));
		assertTrue(filter.level("Fishing", 85));
		assertTrue("virtual levels", filter.level("Fishing", 110));
		assertTrue("200M XP", filter.level("Fishing", 127));
	}

	@Test
	public void everyLevelInARestrictedSkillClears()
	{
		// Only the Site knows which Hiscores board the player is on, so the plugin sends them all.
		assertTrue(filter.level("Slayer", 2));
		assertTrue(filter.level("Slayer", 37));
		assertTrue("names compare case-insensitively", filter.level("SLAYER", 13));
		assertFalse(filter.level("Fishing", 13));
	}

	@Test
	public void theCombatLevelClearsOnlyAtItsMilestones()
	{
		assertFalse(filter.level("Combat", 50));
		assertFalse(filter.level("Combat", 99));
		assertTrue(filter.level("Combat", 100));
		assertFalse(filter.level("Combat", 101));
		assertTrue(filter.level("Combat", 126));
		assertTrue(filter.level("combat", 110));
	}

	@Test
	public void anXpMilestoneIsTheHighestMultipleOfTheStepReached()
	{
		assertEquals(-1, filter.xpMilestone(10_000, 999_999));
		assertEquals(1_000_000, filter.xpMilestone(999_999, 1_000_000));
		assertEquals(-1, filter.xpMilestone(1_000_000, 1_500_000));
		assertEquals(13_000_000, filter.xpMilestone(12_999_000, 13_000_050));
		assertEquals("a big jump gives only the highest", 3_000_000, filter.xpMilestone(900_000, 3_200_000));
		assertEquals(200_000_000, filter.xpMilestone(199_999_000, 200_000_000));
	}

	@Test
	public void aKillCountClearsAtOneEveryHundredAndEveryPersonalBest()
	{
		assertTrue(filter.killCount(1, false));
		assertFalse(filter.killCount(2, false));
		assertFalse(filter.killCount(99, false));
		assertTrue(filter.killCount(100, false));
		assertTrue(filter.killCount(500, false));
		assertFalse(filter.killCount(501, false));
		assertTrue(filter.killCount(501, true));
	}

	@Test
	public void aSlayerTaskClearsEveryHundredTasks()
	{
		assertFalse(filter.slayer(99));
		assertTrue(filter.slayer(100));
		assertFalse(filter.slayer(150));
		assertTrue(filter.slayer(300));
	}

	@Test
	public void eliteAndMasterCluesAlwaysClearAndOthersNeedTheLootValue()
	{
		assertTrue(filter.clue("elite", 0));
		assertTrue(filter.clue("Master", 10));
		assertFalse(filter.clue("hard", 299_999));
		assertTrue(filter.clue("hard", 300_000));
		assertTrue(filter.clue("beginner", 5_000_000));
	}

	@Test
	public void combatAchievementsClearFromHardOrWhenTheyUnlockATier()
	{
		assertFalse(filter.combatAchievement("easy", null));
		assertFalse(filter.combatAchievement("medium", null));
		assertTrue(filter.combatAchievement("hard", null));
		assertTrue(filter.combatAchievement("Grandmaster", null));
		assertTrue("unlocking a tier's rewards always clears", filter.combatAchievement("easy", "easy"));
	}

	@Test
	public void diariesClearAtHardAndElite()
	{
		assertFalse(filter.diary("easy"));
		assertFalse(filter.diary("medium"));
		assertTrue(filter.diary("hard"));
		assertTrue(filter.diary("ELITE"));
	}

	@Test
	public void leaguesTasksClearAtEliteAndMaster()
	{
		assertFalse(filter.leaguesTask("hard"));
		assertTrue(filter.leaguesTask("elite"));
		assertTrue(filter.leaguesTask("master"));
	}

	@Test
	public void newThresholdsReplaceTheDefaults()
	{
		Thresholds lower = Thresholds.defaults().toBuilder().lootMinValue(1_000).build();

		filter.update(lower);

		assertTrue(filter.loot(1_000));
		assertEquals(lower, filter.thresholds());
	}
}
