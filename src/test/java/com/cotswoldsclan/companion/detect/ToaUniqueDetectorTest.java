package com.cotswoldsclan.companion.detect;

import com.cotswoldsclan.companion.report.FakeSite;
import java.util.Collections;
import java.util.List;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WallObjectSpawned;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import static org.junit.Assert.assertEquals;
import org.junit.Before;
import org.junit.Test;

/**
 * Dink has no test for its ToA purple notification, so these feed the events its MetaNotifier and
 * RaidTracker read, in the order the game sends them: the raid's varbits, the sarcophagus, the
 * vault's chests, then the vault's wall loading.
 */
public class ToaUniqueDetectorTest
{
	private final FakeSite site = new FakeSite();
	private final FakeVars vars = new FakeVars();
	private final ToaUniqueDetector detector = new ToaUniqueDetector(vars, site.sender);

	/** A party of three at raid level 350 with 30,000 points between them. */
	@Before
	public void raid()
	{
		varbit(VarbitID.TOA_CLIENT_RAID_LEVEL, 350);
		partyMember(VarbitID.TOA_CLIENT_P0);
		partyMember(VarbitID.TOA_CLIENT_P1);
		partyMember(VarbitID.TOA_CLIENT_P2);
		tick();
		varbit(VarbitID.RAIDS_CLIENT_PARTYSCORE, 30_000);
	}

	@Test
	public void aPurpleForTheLocalPlayerIsSent()
	{
		varbit(VarbitID.TOA_VAULT_SARCOPHAGUS, 1);
		vaultLoads();

		assertEquals(Collections.singletonList(new ToaUniqueDetector.Data(350, 30_000, 3)), sent());
	}

	@Test
	public void theDataIsTheGoldenSample()
	{
		varbit(VarbitID.TOA_VAULT_SARCOPHAGUS, 3);
		vaultLoads();

		assertEquals(GameFakes.sampleData("toa_unique.json"), GameFakes.wire(sent().get(0)));
	}

	@Test
	public void aPurpleForAnotherPartyMemberIsNotSent()
	{
		varbit(VarbitID.TOA_VAULT_SARCOPHAGUS, 1);
		chest(VarbitID.TOA_VAULT_CHEST_1, 2);
		chest(VarbitID.TOA_VAULT_CHEST_0, 1);
		vaultLoads();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void noPurpleIsNotSent()
	{
		varbit(VarbitID.TOA_VAULT_SARCOPHAGUS, 2);
		vaultLoads();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void aPurpleIsSentOnceThoughTheVaultLoadsAgain()
	{
		varbit(VarbitID.TOA_VAULT_SARCOPHAGUS, 1);
		vaultLoads();
		vaultLoads();

		assertEquals(1, sent().size());
	}

	@Test
	public void otherWallsAreNotTheVault()
	{
		varbit(VarbitID.TOA_VAULT_SARCOPHAGUS, 1);
		wallSpawns(ObjectID.TOA_VAULT_BARRIER);
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	private void vaultLoads()
	{
		wallSpawns(ObjectID.TOA_VAULT_BARRIER_PARENT);
		tick();
	}

	private void wallSpawns(int id)
	{
		WallObjectSpawned event = new WallObjectSpawned();
		event.setWallObject(GameFakes.wallObject(id));
		detector.onWallObjectSpawned(event);
	}

	private void partyMember(int varbit)
	{
		vars.set(varbit, 1);
		varbit(varbit, 1);
	}

	private void chest(int varbit, int value)
	{
		vars.set(varbit, value);
		varbit(varbit, value);
	}

	private void varbit(int varbit, int value)
	{
		VarbitChanged event = new VarbitChanged();
		event.setVarbitId(varbit);
		event.setValue(value);
		detector.onVarbitChanged(event);
	}

	private void tick()
	{
		detector.onGameTick(new GameTick());
	}

	private List<Object> sent()
	{
		return site.data(ToaUniqueDetector.KIND);
	}
}
