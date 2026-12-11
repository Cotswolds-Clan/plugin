/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/LootNotifierTest.java at 9157d6d.
 * Its events are Dink's; its assertions are this plugin's.
 *
 * Copyright (c) 2022, Jake Barter
 * Copyright (c) 2022, pajlads
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.cotswoldsclan.companion.detect;

import com.cotswoldsclan.companion.report.FakeSite;
import com.cotswoldsclan.companion.report.Thresholds;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.events.NpcLootReceived;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.http.api.loottracker.LootRecordType;
import static org.junit.Assert.assertEquals;
import org.junit.Before;
import org.junit.Test;

/** Dink's loot events, and the loot {@code data} the Site receives. */
public class LootDetectorTest
{
	private static final int SHARD_PRICE = 10_000_000;
	private static final int SCEPTRE_PRICE = 5_000_000;
	private static final int RUBY_PRICE = 900;
	private static final int OPAL_PRICE = 600;
	private static final int TUNA_PRICE = 100;
	private static final String LOOTED_NAME = "Rasmus";

	private final FakeSite site = new FakeSite();
	private final FakeItems items = new FakeItems()
		.add(ItemID.BLOOD_SHARD, "Blood shard", SHARD_PRICE)
		.add(ItemID.PHARAOHS_SCEPTRE, "Pharaoh's sceptre", SCEPTRE_PRICE)
		.add(ItemID.RUBY, "Ruby", RUBY_PRICE)
		.add(ItemID.OPAL, "Opal", OPAL_PRICE)
		.add(ItemID.TUNA, "Tuna", TUNA_PRICE);
	private final FakeGame game = new FakeGame();
	private final LootDetector detector = new LootDetector(items, game, site.filter, site.sender);

	/** Dink's tests set a minimum value of 500. */
	@Before
	public void lowerTheMinimumValue()
	{
		site.thresholds(Thresholds.defaults().toBuilder().lootMinValue(500).build());
	}

	@Test
	public void npcLootWorthEnoughIsSent()
	{
		detector.onNpcLootReceived(new NpcLootReceived(FakeGame.npc(9999, LOOTED_NAME), stacks(ItemID.RUBY, 1)));

		assertEquals(loot(LOOTED_NAME, "NPC", 9999, RUBY_PRICE, ruby(1)), sent());
	}

	@Test
	public void npcLootBelowTheThresholdIsNeverSent()
	{
		detector.onNpcLootReceived(new NpcLootReceived(FakeGame.npc(9999, LOOTED_NAME), stacks(ItemID.TUNA, 1)));

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void theWhispererIsSentFromTheLootTrackerOnly()
	{
		game.npcInScene("The Whisperer", NpcID.WHISPERER);

		detector.onNpcLootReceived(new NpcLootReceived(FakeGame.npc(NpcID.WHISPERER, "The Whisperer"), stacks(ItemID.RUBY, 1)));
		detector.onLootReceived(new LootReceived("The Whisperer", 99, LootRecordType.NPC, stacks(ItemID.RUBY, 1), 1, null));

		assertEquals(loot("The Whisperer", "NPC", NpcID.WHISPERER, RUBY_PRICE, ruby(1)), sent());
	}

	@Test
	public void otherNpcLootFromTheLootTrackerIsLeftToNpcLootReceived()
	{
		detector.onLootReceived(new LootReceived(LOOTED_NAME, 99, LootRecordType.NPC, stacks(ItemID.RUBY, 1), 1, null));

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void aPickpocketIsSent()
	{
		detector.onLootReceived(new LootReceived("Remus Kaninus", -1, LootRecordType.PICKPOCKET,
			stacks(ItemID.BLOOD_SHARD, 1), 1, null));

		assertEquals(loot("Remus Kaninus", "PICKPOCKET", null, SHARD_PRICE,
			new ReportItem(ItemID.BLOOD_SHARD, "Blood shard", 1, SHARD_PRICE)), sent());
	}

	@Test
	public void aPickpocketBelowTheThresholdIsNeverSent()
	{
		detector.onLootReceived(new LootReceived(LOOTED_NAME, 99, LootRecordType.PICKPOCKET, stacks(ItemID.TUNA, 1), 1, null));

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void everyItemIsSentWhenTheTotalClears()
	{
		detector.onLootReceived(new LootReceived(LOOTED_NAME, 99, LootRecordType.EVENT,
			stacks(ItemID.RUBY, 1, ItemID.OPAL, 1, ItemID.TUNA, 1), 3, null));

		assertEquals(loot(LOOTED_NAME, "EVENT", null, RUBY_PRICE + OPAL_PRICE + TUNA_PRICE,
			ruby(1), new ReportItem(ItemID.OPAL, "Opal", 1, OPAL_PRICE), tuna(1)), sent());
	}

	@Test
	public void repeatedItemsAreSummed()
	{
		detector.onLootReceived(new LootReceived(LOOTED_NAME, 99, LootRecordType.EVENT,
			stacks(ItemID.TUNA, 1, ItemID.TUNA, 1, ItemID.TUNA, 1, ItemID.TUNA, 1, ItemID.TUNA, 1), 5, null));

		assertEquals(loot(LOOTED_NAME, "EVENT", null, 5 * TUNA_PRICE, tuna(5)), sent());
	}

	@Test
	public void repeatedItemsBelowTheThresholdAreNeverSent()
	{
		detector.onLootReceived(new LootReceived(LOOTED_NAME, 99, LootRecordType.EVENT,
			stacks(ItemID.TUNA, 1, ItemID.TUNA, 1, ItemID.TUNA, 1, ItemID.TUNA, 1), 4, null));

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void notedItemsAreSentUnnoted()
	{
		int notedRuby = ItemID.RUBY + 1;
		items.noted(notedRuby, ItemID.RUBY);

		detector.onLootReceived(new LootReceived(LOOTED_NAME, 99, LootRecordType.EVENT,
			stacks(ItemID.RUBY, 1, notedRuby, 2), 1, null));

		assertEquals(loot(LOOTED_NAME, "EVENT", null, 3 * RUBY_PRICE, ruby(3)), sent());
	}

	@Test
	public void aPkChestIsSentByItsTotal()
	{
		site.thresholds(Thresholds.defaults().toBuilder().lootMinValue(750).build());

		detector.onLootReceived(new LootReceived("Loot Chest", -1, LootRecordType.EVENT,
			stacks(ItemID.OPAL, 1, ItemID.TUNA, 2), 1, null));

		assertEquals(loot("Loot Chest", "EVENT", null, OPAL_PRICE + 2 * TUNA_PRICE,
			new ReportItem(ItemID.OPAL, "Opal", 1, OPAL_PRICE), tuna(2)), sent());
	}

	@Test
	public void aPkChestBelowTheThresholdIsNeverSent()
	{
		site.thresholds(Thresholds.defaults().toBuilder().lootMinValue(750).build());

		detector.onLootReceived(new LootReceived("Loot Chest", -1, LootRecordType.EVENT,
			stacks(ItemID.OPAL, 1, ItemID.TUNA, 1), 1, null));

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void theGauntletIsAnEvent()
	{
		detector.onLootReceived(new LootReceived("Crystalline Hunllef", 674, LootRecordType.NPC, stacks(ItemID.RUBY, 24), 1, null));
		detector.onLootReceived(new LootReceived("Corrupted Hunllef", 894, LootRecordType.NPC, stacks(ItemID.RUBY, 24), 1, null));

		assertEquals(Arrays.asList(
			new LootDetector.Data("The Gauntlet", "EVENT", null, Collections.singletonList(ruby(24)), 24 * RUBY_PRICE),
			new LootDetector.Data("Corrupted Gauntlet", "EVENT", null, Collections.singletonList(ruby(24)), 24 * RUBY_PRICE)),
			sent());
	}

	@Test
	public void raidLootIsSentUnderTheLootTrackersName()
	{
		detector.onLootReceived(new LootReceived("Tombs of Amascut", -1, LootRecordType.EVENT, stacks(ItemID.RUBY, 24), 1, null));

		assertEquals(loot("Tombs of Amascut", "EVENT", null, 24 * RUBY_PRICE, ruby(24)), sent());
	}

	@Test
	public void aPharaohsSceptreIsSeenInChat()
	{
		detector.onChatMessage(FakeGame.gameMessage("You have found a Pharaoh's sceptre! It fell on the floor."));

		assertEquals(loot("Pyramid Plunder", "EVENT", null, SCEPTRE_PRICE,
			new ReportItem(ItemID.PHARAOHS_SCEPTRE, "Pharaoh's sceptre", 1, SCEPTRE_PRICE)), sent());
	}

	@Test
	public void serverLootIsSentForTheNpcsThatHaveIt()
	{
		detector.onNpcLootReceived(new NpcLootReceived(FakeGame.npc(NpcID.YAMA, "Yama"), stacks(ItemID.RUBY, 1)));
		detector.onServerNpcLoot(new ServerNpcLoot(FakeGame.npcComposition(NpcID.YAMA, "Yama"), stacks(ItemID.RUBY, 1)));
		detector.onServerNpcLoot(new ServerNpcLoot(FakeGame.npcComposition(9999, LOOTED_NAME), stacks(ItemID.RUBY, 1)));

		assertEquals(loot("Yama", "NPC", NpcID.YAMA, RUBY_PRICE, ruby(1)), sent());
	}

	@Test
	public void clueRewardsAndGamblesAreLeftToOtherReports()
	{
		detector.onLootReceived(new LootReceived("Clue Scroll (Medium)", -1, LootRecordType.EVENT, stacks(ItemID.RUBY, 1), 1, null));
		detector.onLootReceived(new LootReceived("Barbarian Assault high gamble", -1, LootRecordType.EVENT,
			stacks(ItemID.RUBY, 1), 1, null));

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void theDataIsTheGoldenSample()
	{
		site.thresholds(Thresholds.defaults());
		items.add(ItemID.ABYSSAL_WHIP, "Abyssal whip", 1_520_000).add(ItemID.ASHES, "Ashes", 50);

		detector.onNpcLootReceived(new NpcLootReceived(FakeGame.npc(NpcID.SLAYER_ABYSSAL, "Abyssal demon"),
			stacks(ItemID.ABYSSAL_WHIP, 1, ItemID.ASHES, 1)));

		assertEquals(GoldenSample.data("loot.json"), GoldenSample.wire(sent().get(0)));
	}

	/** Item stacks, as id then quantity pairs. */
	private static List<ItemStack> stacks(int... idsAndQuantities)
	{
		ItemStack[] stacks = new ItemStack[idsAndQuantities.length / 2];
		for (int i = 0; i < stacks.length; i++)
		{
			stacks[i] = new ItemStack(idsAndQuantities[2 * i], idsAndQuantities[2 * i + 1]);
		}
		return Arrays.asList(stacks);
	}

	private static ReportItem ruby(int quantity)
	{
		return new ReportItem(ItemID.RUBY, "Ruby", quantity, RUBY_PRICE);
	}

	private static ReportItem tuna(int quantity)
	{
		return new ReportItem(ItemID.TUNA, "Tuna", quantity, TUNA_PRICE);
	}

	private List<Object> sent()
	{
		return site.data(LootDetector.KIND);
	}

	private static List<Object> loot(String source, String category, Integer npcId, long value, ReportItem... items)
	{
		return Collections.singletonList(new LootDetector.Data(source, category, npcId, Arrays.asList(items), value));
	}
}
