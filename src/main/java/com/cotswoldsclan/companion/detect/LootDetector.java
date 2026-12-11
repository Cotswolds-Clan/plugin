/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/LootNotifier.java, with the routing of its events from
 * src/main/java/dinkplugin/DinkPlugin.java and src/main/java/dinkplugin/util/KillCountService.java,
 * at 9157d6d.
 * Only the detection is ported: Dink's settings, messages, webhooks and screenshots are not.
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

import com.cotswoldsclan.companion.report.ReportSender;
import com.cotswoldsclan.companion.report.ThresholdFilter;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.NpcLootReceived;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.http.api.loottracker.LootRecordType;

/**
 * Sends a {@code loot} report when the local player receives loot from an NPC, an event or a
 * pickpocket, if its total value clears the thresholds.
 *
 * <p>Event and pickpocket loot, and a few NPCs', come from RuneLite's Loot Tracker plugin, so they
 * are seen only while it is on, as with Dink. Loot from players is not sent: its source would name
 * another player. Clue rewards are not sent either: they are {@code clue} reports. Runs on the
 * client thread.
 */
@Slf4j
public class LootDetector
{
	static final String KIND = "loot";

	/** NPCs whose loot comes as {@link ServerNpcLoot} rather than {@link NpcLootReceived}. */
	private static final Set<Integer> SERVER_LOOT_NPC_IDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
		NpcID.YAMA,
		NpcID.HESPORI,
		NpcID.SAILING_BULL_SHARK_DEAD,
		NpcID.SAILING_HAMMERHEAD_SHARK_DEAD,
		NpcID.SAILING_TIGER_SHARK_DEAD,
		NpcID.SAILING_GREAT_WHITE_SHARK_DEAD,
		NpcID.SAILING_NARWHAL_DEAD,
		NpcID.SAILING_ORCA_DEAD,
		NpcID.SAILING_PYGMY_KRAKEN_DEAD,
		NpcID.SAILING_SPINED_KRAKEN_DEAD,
		NpcID.SAILING_ARMOURED_KRAKEN_DEAD,
		NpcID.SAILING_VAMPYRE_KRAKEN_DEAD,
		NpcID.SAILING_EAGLE_RAY_DEAD,
		NpcID.SAILING_BUTTERFLY_RAY_DEAD,
		NpcID.SAILING_STINGRAY_DEAD,
		NpcID.SAILING_MANTA_RAY_DEAD,
		NpcID.SAILING_OSPREY_DEAD,
		NpcID.SAILING_ALBATROSS_DEAD,
		NpcID.SAILING_FRIGATEBIRD_DEAD,
		NpcID.SAILING_TERN_DEAD,
		NpcID.SAILING_SEA_MOGRE_DEAD,
		NpcID.SAILING_DOLPHIN_DEAD,
		NpcID.SAILING_VEILED_KRAKEN_DEAD,
		NpcID.MAGGOT_KING,
		NpcID.MAGGOT_KING_CORPSE,
		NpcID.MAD_ANGEL,
		NpcID.MAD_ANGEL_INITIAL,
		NpcID.MAD_ANGEL_ANIM,
		NpcID.MAD_ANGEL_DEAD,
		NpcID.MAD_ANGEL_QUEST,
		NpcID.MAD_ANGEL_INITIAL_QUEST,
		NpcID.MAD_ANGEL_ANIM_QUEST,
		NpcID.MAD_ANGEL_DEAD_QUEST,
		NpcID.MAD_ANGEL_CATHEDRAL,
		NpcID.MAD_ANGEL_CATHEDRAL_VIS,
		NpcID.MAD_ANGEL_CATHEDRAL_VIS_QUEST
	)));

	/** NPCs whose loot comes as {@link LootReceived} rather than {@link NpcLootReceived}. */
	private static final Set<Integer> SPECIAL_LOOT_NPC_IDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
		NpcID.WHISPERER, NpcID.WHISPERER_MELEE, NpcID.WHISPERER_QUEST, NpcID.WHISPERER_MELEE_QUEST,
		NpcID.ARAXXOR, NpcID.ARAXXOR_DEAD, NpcID.RT_FIRE_QUEEN_INACTIVE, NpcID.RT_ICE_KING_INACTIVE
	)));
	private static final String GAUNTLET_BOSS = "Crystalline Hunllef";
	private static final String CORRUPTED_GAUNTLET_BOSS = "Corrupted Hunllef";
	private static final Set<String> SPECIAL_LOOT_NPC_NAMES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
		"The Whisperer", "Araxxor", "Branda the Fire Queen", "Eldric the Ice King", GAUNTLET_BOSS,
		CORRUPTED_GAUNTLET_BOSS)));

	/** The Gauntlets' loot is an event's, under the Gauntlet's name rather than its boss's. */
	private static final Map<String, String> GAUNTLETS = new HashMap<>();
	/** Loot the game tells of only in chat. */
	private static final Map<String, ChatLoot> CHAT_LOOT = new HashMap<>();

	static
	{
		GAUNTLETS.put(GAUNTLET_BOSS, "The Gauntlet");
		GAUNTLETS.put(CORRUPTED_GAUNTLET_BOSS, "Corrupted Gauntlet");

		CHAT_LOOT.put("You have found a Pharaoh's sceptre! It fell on the floor.",
			new ChatLoot(ItemID.PHARAOHS_SCEPTRE, "Pyramid Plunder"));
		CHAT_LOOT.put("You catch a giant blue krill!", new ChatLoot(ItemID.POH_TROPHYDROP_GIANT_KRILL, "Deep sea trawling"));
		CHAT_LOOT.put("You catch a golden haddock!", new ChatLoot(ItemID.POH_TROPHYDROP_HADDOCK, "Deep sea trawling"));
		CHAT_LOOT.put("You catch a orangefin!", new ChatLoot(ItemID.POH_TROPHYDROP_YELLOWFIN, "Deep sea trawling"));
		CHAT_LOOT.put("You catch a huge halibut!", new ChatLoot(ItemID.POH_TROPHYDROP_HALIBUT, "Deep sea trawling"));
		CHAT_LOOT.put("You catch a purplefin!", new ChatLoot(ItemID.POH_TROPHYDROP_BLUEFIN, "Deep sea trawling"));
		CHAT_LOOT.put("You catch a swift marlin!", new ChatLoot(ItemID.POH_TROPHYDROP_MARLIN, "Deep sea trawling"));
	}

	private final Items items;
	private final ClientReads game;
	private final ThresholdFilter filter;
	private final ReportSender reports;

	public LootDetector(Items items, ClientReads game, ThresholdFilter filter, ReportSender reports)
	{
		this.items = items;
		this.game = game;
		this.filter = filter;
		this.reports = reports;
	}

	@Subscribe
	public void onNpcLootReceived(NpcLootReceived event)
	{
		NPC npc = event.getNpc();
		int id = npc.getId();
		String name = npc.getName();
		if (SERVER_LOOT_NPC_IDS.contains(id) || SPECIAL_LOOT_NPC_IDS.contains(id) || name == null)
		{
			// Their loot comes in another event.
			return;
		}
		loot(event.getItems(), name, LootRecordType.NPC, id);
	}

	@Subscribe
	public void onServerNpcLoot(ServerNpcLoot event)
	{
		NPCComposition npc = event.getComposition();
		String name = npc.getName();
		if (name != null && (SERVER_LOOT_NPC_IDS.contains(npc.getId()) || name.startsWith("Hallowed Sepulchre")))
		{
			loot(event.getItems(), name, LootRecordType.NPC, npc.getId());
		}
	}

	@Subscribe
	public void onLootReceived(LootReceived event)
	{
		String name = event.getName();
		LootRecordType type = event.getType();
		if (name == null)
		{
			return;
		}
		if (type == LootRecordType.EVENT || type == LootRecordType.PICKPOCKET)
		{
			// Barbarian Assault gambles are left out, as Dink does by default, and so are clue
			// rewards, which the clue report carries.
			if (!"Barbarian Assault high gamble".equals(name) && !name.regionMatches(true, 0, "Clue Scroll", 0, 11))
			{
				loot(event.getItems(), name, type, null);
			}
		}
		else if (type == LootRecordType.NPC && SPECIAL_LOOT_NPC_NAMES.contains(name))
		{
			String gauntlet = GAUNTLETS.get(name);
			if (gauntlet != null)
			{
				loot(event.getItems(), gauntlet, LootRecordType.EVENT, null);
			}
			else
			{
				loot(event.getItems(), name, type, null);
			}
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		String message = ChatText.gameMessage(event);
		ChatLoot loot = message != null ? CHAT_LOOT.get(message) : null;
		if (loot != null)
		{
			loot(Collections.singletonList(new ItemStack(loot.itemId, 1)), loot.source, LootRecordType.EVENT, null);
		}
	}

	private void loot(Collection<ItemStack> received, String source, LootRecordType type, @Nullable Integer npcId)
	{
		Map<Integer, Integer> quantities = new LinkedHashMap<>();
		for (ItemStack item : received)
		{
			quantities.merge(item.getId(), item.getQuantity(), Integer::sum);
		}
		List<ReportItem> stacks = ReportItem.of(items, quantities);
		long value = ReportItem.value(stacks);
		if (stacks.isEmpty() || !filter.loot(value))
		{
			return;
		}

		if (npcId == null && type == LootRecordType.NPC)
		{
			// docs/api.md gives npc_id only for NPC loot, where Dink also gives it for pickpockets.
			npcId = game.npcIdNamed(source);
		}
		log.debug("Loot: {} from {} ({}) worth {}", stacks.size(), source, type, value);
		reports.send(KIND, new Data(source, type.name(), npcId, stacks, value));
	}

	@Value
	private static class ChatLoot
	{
		int itemId;
		String source;
	}

	/** The {@code data} of a {@code loot} report, as docs/api.md gives it. Its kill count is left out. */
	@Value
	public static class Data
	{
		/** The NPC or event, as the loot tracker names it. */
		String source;
		/** RuneLite's {@code LootRecordType}. */
		String category;
		@Nullable
		Integer npcId;
		List<ReportItem> items;
		long value;
	}
}
