package com.cotswoldsclan.companion.detect;

import com.cotswoldsclan.companion.report.FakeSite;
import java.util.Collections;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import net.runelite.client.eventbus.EventBus;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/** The detectors hear the game's events only while the plugin has them registered. */
public class DetectorsTest
{
	private final FakeSite site = new FakeSite();
	private final FakeSkills skills = new FakeSkills();
	private final EventBus bus = new EventBus();
	private final Detectors detectors = new Detectors(skills, new FakeCombatTaskPoints(), site.filter, site.sender);

	@Test
	public void registeredDetectorsReportWhatTheyHear()
	{
		detectors.register(bus);

		logInAndLevelAttack();

		assertEquals(Collections.singletonList(new LevelDetector.Data("Attack", 100)), site.data("level"));
	}

	@Test
	public void unregisteredDetectorsHearNothing()
	{
		detectors.register(bus);
		detectors.unregister(bus);

		logInAndLevelAttack();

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
}
