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

	public Detectors(PlayerSkills skills, CombatTaskPoints combatTaskPoints, ThresholdFilter filter,
		ReportSender reports, GameReads game, PlayerVars vars, PvpWorld pvp, LeagueWorld league, Items items,
		ClientReads clientReads)
	{
		all = Arrays.asList(
			// The items' name index is built on game ticks.
			items,
			new LevelDetector(skills, filter, reports),
			new CombatAchievementDetector(combatTaskPoints, filter, reports),
			new SlayerDetector(filter, reports),
			new KillCountDetector(filter, reports),
			new XpMilestoneDetector(filter, reports),
			new QuestDetector(game, reports),
			new SpeedrunDetector(game, reports),
			new DiaryDetector(game, filter, reports),
			new PlayerKillDetector(pvp, reports),
			new ToaUniqueDetector(vars, reports),
			new LeaguesDetector(league, filter, reports),
			new LootDetector(items, clientReads, filter, reports),
			new PetDetector(items, clientReads, reports),
			new CollectionLogDetector(items, clientReads, reports),
			new ClueDetector(items, clientReads, filter, reports)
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
