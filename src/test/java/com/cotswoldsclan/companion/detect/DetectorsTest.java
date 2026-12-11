package com.cotswoldsclan.companion.detect;

import com.cotswoldsclan.companion.report.FakeSite;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.eventbus.EventBus;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/** The detectors hear the game's events only while the plugin has them registered. */
public class DetectorsTest
{
	private final FakeSite site = new FakeSite();
	private final FakeSkills skills = new FakeSkills();
	private final FakeItems items = new FakeItems()
		.add(ItemID.PHARAOHS_SCEPTRE, "Pharaoh's sceptre", 5_000_000)
		.add(ItemID.CHAOSELEPET, "Pet chaos elemental", 0);
	private final FakeGame game = new FakeGame();
	private final EventBus bus = new EventBus();
	private final Detectors detectors = new Detectors(skills, site.filter, site.sender, items, game);

	@Test
	public void registeredDetectorsReportWhatTheyHear()
	{
		detectors.register(bus);

		logInAndLevelAttack();
		getDrops();

		assertEquals(Collections.singletonList(new LevelDetector.Data("Attack", 100)), site.data("level"));
		assertEquals(1, site.data(LootDetector.KIND).size());
		assertEquals(1, site.data(PetDetector.KIND).size());
		assertEquals(1, site.data(CollectionLogDetector.KIND).size());
		assertEquals(1, site.data(ClueDetector.KIND).size());
	}

	@Test
	public void unregisteredDetectorsHearNothing()
	{
		detectors.register(bus);
		detectors.unregister(bus);

		logInAndLevelAttack();
		getDrops();

		assertEquals(Collections.emptyList(), site.reports);
	}

	private void logInAndLevelAttack()
	{
		skills.set(Skill.ATTACK, 99);
		bus.post(new StatChanged(Skill.ATTACK, Experience.getXpForLevel(99), 99, 99));
		ticks(LevelDetector.SETTLE_TICKS + 2);
		bus.post(new StatChanged(Skill.ATTACK, 15_000_000, 99, 99));
	}

	/** A sceptre, a pet with its collection log slot, and a master clue. */
	private void getDrops()
	{
		game.varbits.put(VarbitID.OPTION_COLLECTION_NEW_ITEM, 1);
		for (String message : chat())
		{
			bus.post(FakeGame.gameMessage(message));
		}
		game.widget(InterfaceID.TrailRewardscreen.ITEMS, ItemID.PHARAOHS_SCEPTRE, 1);
		WidgetLoaded reward = new WidgetLoaded();
		reward.setGroupId(InterfaceID.TRAIL_REWARDSCREEN);
		bus.post(reward);
		ticks(PetDetector.MAX_TICKS_WAIT + 1);
	}

	private static List<String> chat()
	{
		return Arrays.asList(
			"You have found a Pharaoh's sceptre! It fell on the floor.",
			"You have a funny feeling like you're being followed.",
			"New item added to your collection log: Pet chaos elemental",
			"You have completed 5 master Treasure Trails.");
	}

	private void ticks(int n)
	{
		for (int i = 0; i < n; i++)
		{
			bus.post(new GameTick());
		}
	}
}
