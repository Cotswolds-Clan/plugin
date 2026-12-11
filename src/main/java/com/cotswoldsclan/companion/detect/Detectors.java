package com.cotswoldsclan.companion.detect;

import com.cotswoldsclan.companion.report.ReportSender;
import com.cotswoldsclan.companion.report.ThresholdFilter;
import java.util.Arrays;
import java.util.List;
import net.runelite.client.eventbus.EventBus;

/**
 * Every detector, made fresh each time the plugin starts. A detector subscribes to the game's
 * events, builds the typed {@code data} of docs/api.md, asks the {@link ThresholdFilter}, and
 * sends what clears with {@link ReportSender#send}. A new detector is added to the list here.
 */
public class Detectors
{
	private final List<Object> all;

	public Detectors(GameReads game, PlayerSkills skills, PvpWorld pvp, LeagueWorld league, Items items,
		ThresholdFilter filter, ReportSender reports)
	{
		all = Arrays.asList(
			// The items' name index is built on game ticks.
			items,
			new LevelDetector(skills, filter, reports),
			new CombatAchievementDetector(game, filter, reports),
			new SlayerDetector(filter, reports),
			new KillCountDetector(filter, reports),
			new XpMilestoneDetector(filter, reports),
			new QuestDetector(game, reports),
			new SpeedrunDetector(game, reports),
			new DiaryDetector(game, filter, reports),
			new PlayerKillDetector(pvp, reports),
			new ToaUniqueDetector(game, reports),
			new LeaguesDetector(league, filter, reports),
			new LootDetector(items, game, filter, reports),
			new PetDetector(items, game, reports),
			new CollectionLogDetector(items, game, reports),
			new ClueDetector(items, game, filter, reports)
		);
	}

	public void register(EventBus bus)
	{
		all.forEach(bus::register);
	}

	public void unregister(EventBus bus)
	{
		all.forEach(bus::unregister);
	}
}
