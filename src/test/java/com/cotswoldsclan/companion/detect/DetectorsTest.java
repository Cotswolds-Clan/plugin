package com.cotswoldsclan.companion.detect;

import com.cotswoldsclan.companion.report.FakeSite;
import java.util.Collections;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Experience;
import net.runelite.api.HitsplatID;
import net.runelite.api.Skill;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WallObjectSpawned;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.eventbus.EventBus;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/** The detectors hear the game's events only while the plugin has them registered. */
public class DetectorsTest
{
	private final FakeSite site = new FakeSite();
	private final FakeSkills skills = new FakeSkills();
	private final FakeGameReads game = new FakeGameReads();
	private final EventBus bus = new EventBus();
	private final Detectors detectors = new Detectors(skills, new FakeCombatTaskPoints(), site.filter, site.sender,
		game, new FakeVars(), new FakePvp(), new FakeLeague());

	@Test
	public void registeredDetectorsReportWhatTheyHear()
	{
		detectors.register(bus);

		logInAndLevelAttack();
		completeQuest();
		killAPlayer();
		rollAToaPurple();
		unlockALeaguesArea();

		assertEquals(Collections.singletonList(new LevelDetector.Data("Attack", 100)), site.data("level"));
		assertEquals(Collections.singletonList(new XpMilestoneDetector.Data("Attack", 15_000_000)),
			site.data("xp_milestone"));
		assertEquals(1, site.data("quest").size());
		assertEquals(Collections.singletonList(new PlayerKillDetector.Data("Romy", 99)), site.data("player_kill"));
		assertEquals(1, site.data("toa_unique").size());
		assertEquals(Collections.singletonList(LeaguesDetector.Data.area("Kandarin")), site.data("leagues"));
	}

	@Test
	public void unregisteredDetectorsHearNothing()
	{
		detectors.register(bus);
		detectors.unregister(bus);

		logInAndLevelAttack();
		completeQuest();
		killAPlayer();
		rollAToaPurple();
		unlockALeaguesArea();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void registeredChatDetectorsReportWhatTheyHear()
	{
		detectors.register(bus);

		killKingBlackDragonOnce();

		assertEquals(Collections.singletonList(new KillCountDetector.Data("King Black Dragon", 1, null, null)),
			site.data("kill_count"));
	}

	@Test
	public void unregisteredChatDetectorsHearNothing()
	{
		detectors.register(bus);
		detectors.unregister(bus);

		killKingBlackDragonOnce();

		assertEquals(Collections.emptyList(), site.reports);
	}

	private void killKingBlackDragonOnce()
	{
		bus.post(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", "Your King Black Dragon kill count is: 1.",
			null, 0));
		bus.post(new GameTick());
	}

	private void logInAndLevelAttack()
	{
		skills.set(Skill.ATTACK, 99);
		bus.post(new StatChanged(Skill.ATTACK, Experience.getXpForLevel(99), 99, 99));
		for (int i = 0; i < LevelDetector.SETTLE_TICKS + 2; i++)
		{
			bus.post(new GameTick());
		}
		bus.post(new StatChanged(Skill.ATTACK, 15_000_000, 99, 99));
	}

	private void completeQuest()
	{
		game.widgetText(InterfaceID.Questscroll.QUEST_TITLE, "You have completed Dragon Slayer II!");
		WidgetLoaded loaded = new WidgetLoaded();
		loaded.setGroupId(InterfaceID.QUESTSCROLL);
		bus.post(loaded);
		bus.post(new GameTick());
	}

	private void killAPlayer()
	{
		HitsplatApplied hit = new HitsplatApplied();
		hit.setActor(GameFakes.player("Romy", 99, true));
		hit.setHitsplat(GameFakes.hitsplat(HitsplatID.DAMAGE_ME, 12));
		bus.post(hit);
		bus.post(new GameTick());
	}

	private void rollAToaPurple()
	{
		VarbitChanged sarcophagus = new VarbitChanged();
		sarcophagus.setVarbitId(VarbitID.TOA_VAULT_SARCOPHAGUS);
		sarcophagus.setValue(1);
		bus.post(sarcophagus);
		WallObjectSpawned wall = new WallObjectSpawned();
		wall.setWallObject(GameFakes.wallObject(ObjectID.TOA_VAULT_BARRIER_PARENT));
		bus.post(wall);
		bus.post(new GameTick());
	}

	private void unlockALeaguesArea()
	{
		bus.post(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "",
			"Congratulations, you've unlocked a new area: Kandarin.", null, 0));
	}
}
