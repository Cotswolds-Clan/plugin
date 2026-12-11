package com.cotswoldsclan.companion.report;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * The clan's thresholds, the body of {@code GET /v1/thresholds} in docs/api.md.
 *
 * <p>The field initializers are the plugin's built-in defaults, equal to the documented values.
 * Read with Gson, a field missing from the Site's answer keeps its default.
 */
@Getter
@EqualsAndHashCode
@ToString
@Builder(toBuilder = true)
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Thresholds
{
	@Builder.Default
	private int version = 1;
	@Builder.Default
	private long lootMinValue = 300_000;
	@Builder.Default
	private List<Integer> levelMilestones = Arrays.asList(50, 60, 70);
	@Builder.Default
	private int levelEveryFrom = 80;
	/** Hiscores board → its Restricted skills. */
	@Builder.Default
	private Map<String, List<String>> restrictedSkills = Collections.singletonMap("skiller", Collections.singletonList("slayer"));
	@Builder.Default
	private List<Integer> restrictedLevelMilestones = Arrays.asList(10, 20, 30, 40, 50, 55, 60, 65);
	@Builder.Default
	private int restrictedLevelEveryFrom = 70;
	@Builder.Default
	private List<Integer> combatLevelMilestones = Arrays.asList(100, 110, 120, 126);
	@Builder.Default
	private long xpMilestoneStep = 1_000_000;
	@Builder.Default
	private int killCountStep = 100;
	@Builder.Default
	private int slayerTaskStep = 100;
	@Builder.Default
	private List<String> clueAlwaysTiers = Arrays.asList("elite", "master");
	@Builder.Default
	private List<String> combatTaskTiers = Arrays.asList("hard", "elite", "master", "grandmaster");
	@Builder.Default
	private List<String> diaryTiers = Arrays.asList("hard", "elite");
	@Builder.Default
	private List<String> leaguesTaskTiers = Arrays.asList("elite", "master");

	/** The built-in defaults: the documented values, used until the first fetch. */
	public static Thresholds defaults()
	{
		return new Thresholds();
	}

	/** A copy with any field the Site sent as {@code null} back at its default. */
	public Thresholds withDefaultsForNulls()
	{
		Thresholds d = defaults();
		return toBuilder()
			.levelMilestones(levelMilestones == null ? d.levelMilestones : levelMilestones)
			.restrictedSkills(restrictedSkills == null ? d.restrictedSkills : restrictedSkills)
			.restrictedLevelMilestones(restrictedLevelMilestones == null ? d.restrictedLevelMilestones : restrictedLevelMilestones)
			.combatLevelMilestones(combatLevelMilestones == null ? d.combatLevelMilestones : combatLevelMilestones)
			.clueAlwaysTiers(clueAlwaysTiers == null ? d.clueAlwaysTiers : clueAlwaysTiers)
			.combatTaskTiers(combatTaskTiers == null ? d.combatTaskTiers : combatTaskTiers)
			.diaryTiers(diaryTiers == null ? d.diaryTiers : diaryTiers)
			.leaguesTaskTiers(leaguesTaskTiers == null ? d.leaguesTaskTiers : leaguesTaskTiers)
			.build();
	}
}
