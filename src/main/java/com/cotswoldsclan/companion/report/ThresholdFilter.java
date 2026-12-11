package com.cotswoldsclan.companion.report;

import java.util.List;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Answers "would this clear the thresholds?" for each report kind, as docs/api.md describes.
 *
 * <p>It is never stricter than the Site: it holds back only what the Site would certainly Skip,
 * and the Site always makes the final call. Kinds without thresholds ({@code pet},
 * {@code collection_log}, {@code quest}, {@code speedrun}, {@code player_kill},
 * {@code toa_unique}, and Leagues areas, relics and masteries) always clear, so they have no
 * method here. Safe to call from any thread.
 */
@Singleton
public class ThresholdFilter
{
	public static final String COMBAT = "Combat";

	private volatile Thresholds thresholds = Thresholds.defaults();

	@Inject
	public ThresholdFilter()
	{
	}

	public Thresholds thresholds()
	{
		return thresholds;
	}

	void update(Thresholds thresholds)
	{
		this.thresholds = thresholds;
	}

	/** A {@code loot} report, by its total value. */
	public boolean loot(long value)
	{
		return value >= thresholds.getLootMinValue();
	}

	/** A {@code level} report: a skill's name, or {@code "Combat"}, and the new level. */
	public boolean level(String skill, int level)
	{
		Thresholds t = thresholds;
		if (COMBAT.equalsIgnoreCase(skill))
		{
			return t.getCombatLevelMilestones().contains(level);
		}
		for (List<String> restricted : t.getRestrictedSkills().values())
		{
			if (containsIgnoreCase(restricted, skill))
			{
				// Only the Site knows whether the player is on that skill's board.
				return true;
			}
		}
		return level >= t.getLevelEveryFrom() || t.getLevelMilestones().contains(level);
	}

	/**
	 * The {@code amount} of an {@code xp_milestone} report for a skill whose XP went from
	 * {@code before} to {@code after}: the highest multiple of the step reached, or -1 if none was.
	 */
	public long xpMilestone(long before, long after)
	{
		long step = thresholds.getXpMilestoneStep();
		if (step <= 0 || after <= before)
		{
			return -1;
		}
		long reached = after / step * step;
		return reached > before && reached > 0 ? reached : -1;
	}

	/** A {@code kill_count} report. */
	public boolean killCount(int count, boolean personalBest)
	{
		return personalBest || count == 1 || isMultiple(count, thresholds.getKillCountStep());
	}

	/** A {@code slayer} report, by the tasks completed including this one. */
	public boolean slayer(int tasksCompleted)
	{
		return isMultiple(tasksCompleted, thresholds.getSlayerTaskStep());
	}

	/** A {@code clue} report, by its tier and the reward's total value. */
	public boolean clue(String tier, long value)
	{
		Thresholds t = thresholds;
		return containsIgnoreCase(t.getClueAlwaysTiers(), tier) || value >= t.getLootMinValue();
	}

	/** A {@code combat_achievement} report, by its tier and the tier it unlocked, if any. */
	public boolean combatAchievement(String tier, @Nullable String completedTier)
	{
		return completedTier != null || containsIgnoreCase(thresholds.getCombatTaskTiers(), tier);
	}

	/** A {@code diary} report, by its tier. */
	public boolean diary(String tier)
	{
		return containsIgnoreCase(thresholds.getDiaryTiers(), tier);
	}

	/** A Leagues {@code task} report, by its tier. */
	public boolean leaguesTask(String tier)
	{
		return containsIgnoreCase(thresholds.getLeaguesTaskTiers(), tier);
	}

	/** A step the plugin can't use holds nothing back: the Site decides. */
	private static boolean isMultiple(int value, int step)
	{
		return step <= 0 || (value > 0 && value % step == 0);
	}

	private static boolean containsIgnoreCase(List<String> values, String value)
	{
		for (String v : values)
		{
			if (v != null && v.equalsIgnoreCase(value))
			{
				return true;
			}
		}
		return false;
	}
}
