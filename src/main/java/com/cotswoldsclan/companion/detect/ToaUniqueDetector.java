/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/MetaNotifier.java and
 * src/main/java/dinkplugin/util/RaidTracker.java at 9157d6d.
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
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WallObjectSpawned;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.eventbus.Subscribe;

/**
 * Sends a {@code toa_unique} report when the local player is given a purple (unique) in the Tombs
 * of Amascut. It says only that a purple was seen: the item comes in a {@code loot} report.
 * There are no thresholds for it.
 *
 * <p>As Dink does, it notes the raid level, the party's points and its size as the game sends
 * them, and checks the vault once its sarcophagus wall loads: the sarcophagus says a purple was
 * rolled, and a chest marked as someone else's means it went to another player. Runs on the
 * client thread.
 */
@Slf4j
public class ToaUniqueDetector
{
	static final String KIND = "toa_unique";

	private static final int[] PARTY_VARBITS = {
		VarbitID.TOA_CLIENT_P0, VarbitID.TOA_CLIENT_P1, VarbitID.TOA_CLIENT_P2, VarbitID.TOA_CLIENT_P3,
		VarbitID.TOA_CLIENT_P4, VarbitID.TOA_CLIENT_P5, VarbitID.TOA_CLIENT_P6, VarbitID.TOA_CLIENT_P7,
	};
	private static final int[] CHEST_VARBITS = {
		VarbitID.TOA_VAULT_CHEST_0, VarbitID.TOA_VAULT_CHEST_1, VarbitID.TOA_VAULT_CHEST_2, VarbitID.TOA_VAULT_CHEST_3,
		VarbitID.TOA_VAULT_CHEST_4, VarbitID.TOA_VAULT_CHEST_5, VarbitID.TOA_VAULT_CHEST_6, VarbitID.TOA_VAULT_CHEST_7,
	};
	/** A vault chest's value when its loot is another party member's. */
	private static final int SOMEONE_ELSES_CHEST = 2;

	private final PlayerVars vars;
	private final ReportSender reports;

	private int raidLevel;
	private int partyScore;
	private int teamSize;
	private boolean countParty;
	/** The sarcophagus shows a purple. */
	private boolean purple;
	/** The vault has loaded: check for a purple on the next tick, once its varbits are all in. */
	private boolean vaultLoaded;

	public ToaUniqueDetector(PlayerVars vars, ReportSender reports)
	{
		this.vars = vars;
		this.reports = reports;
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		int varbit = event.getVarbitId();
		int value = event.getValue();
		if (varbit == VarbitID.TOA_VAULT_SARCOPHAGUS)
		{
			purple = value % 2 == 1;
		}

		if (varbit >= PARTY_VARBITS[0] && varbit <= PARTY_VARBITS[PARTY_VARBITS.length - 1])
		{
			// A member leaving sets theirs to 0, which needs a recount too.
			countParty = true;
			return;
		}
		if (value <= 0)
		{
			return;
		}
		if (varbit == VarbitID.TOA_CLIENT_RAID_LEVEL)
		{
			raidLevel = value;
		}
		else if (varbit == VarbitID.RAIDS_CLIENT_PARTYSCORE)
		{
			partyScore = value;
		}
		else if (varbit == VarbitID.RAIDS_CLIENT_PARTYSIZE)
		{
			teamSize = value;
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
		{
			// Out of ToA.
			raidLevel = 0;
			partyScore = 0;
			teamSize = 0;
			countParty = false;
			purple = false;
			vaultLoaded = false;
		}
	}

	@Subscribe
	public void onWallObjectSpawned(WallObjectSpawned event)
	{
		if (event.getWallObject().getId() == ObjectID.TOA_VAULT_BARRIER_PARENT)
		{
			// Dink checks at the end of this tick; the next tick is as good, and needs no ClientThread.
			vaultLoaded = true;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (countParty)
		{
			countParty = false;
			int size = 0;
			for (int varbit : PARTY_VARBITS)
			{
				size += Math.min(vars.varbit(varbit), 1);
			}
			teamSize = size;
			if (size == 0)
			{
				// The party is gone, so the player has left ToA: the next raid starts afresh.
				log.debug("Left the ToA party");
				raidLevel = 0;
				partyScore = 0;
			}
		}

		if (vaultLoaded)
		{
			vaultLoaded = false;
			checkVault();
		}
	}

	private void checkVault()
	{
		if (!purple)
		{
			return;
		}
		// One report per purple.
		purple = false;

		for (int varbit : CHEST_VARBITS)
		{
			if (vars.varbit(varbit) == SOMEONE_ELSES_CHEST)
			{
				log.debug("A ToA purple went to another party member");
				return;
			}
		}

		log.debug("ToA purple at raid level {}", raidLevel);
		reports.send(KIND, new Data(raidLevel, partyScore, teamSize));
	}

	/** The {@code data} of a {@code toa_unique} report, as docs/api.md gives it. */
	@Value
	public static class Data
	{
		int raidLevel;
		/** The party's total. */
		int rewardPoints;
		int teamSize;
	}
}
