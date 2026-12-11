package com.cotswoldsclan.companion;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.events.AccountHashChanged;
import net.runelite.api.events.ClanChannelChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.eventbus.Subscribe;

/**
 * Opens only while the logged-in account is in the Cotswolds clan in game (not as a guest).
 * Nothing may be sent to the Site while it is closed: check {@link #isActive()} before any network call.
 */
@Slf4j
@Singleton
public class ClanGate
{
	static final String CLAN_NAME = "Cotswolds";

	private final Client client;
	private final List<Consumer<Boolean>> listeners = new CopyOnWriteArrayList<>();

	private volatile boolean active;
	private boolean running;

	@Inject
	ClanGate(Client client)
	{
		this.client = client;
	}

	/** Whether the plugin may talk to the Site. Safe to call from any thread. */
	public boolean isActive()
	{
		return active;
	}

	/** Called with the new state each time the gate opens or closes. */
	public void addListener(Consumer<Boolean> listener)
	{
		listeners.add(listener);
	}

	public void removeListener(Consumer<Boolean> listener)
	{
		listeners.remove(listener);
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		refresh();
	}

	@Subscribe
	public void onClanChannelChanged(ClanChannelChanged event)
	{
		refresh();
	}

	@Subscribe
	public void onAccountHashChanged(AccountHashChanged event)
	{
		refresh();
	}

	/** Lets the gate open. Call {@link #refresh()} on the client thread afterwards to read the clan. */
	synchronized void start()
	{
		running = true;
	}

	/** Closes the gate and keeps it closed, even if a refresh was already queued. */
	synchronized void stop()
	{
		running = false;
		update(ClanSnapshot.loggedOut());
	}

	/** Re-reads the account's clans from the client. Call on the client thread. */
	synchronized void refresh()
	{
		if (running)
		{
			update(read());
		}
	}

	synchronized void update(ClanSnapshot snapshot)
	{
		boolean open = snapshot.isLoggedIn() && CLAN_NAME.equals(snapshot.getOwnClan());
		if (open == active)
		{
			return;
		}

		active = open;
		log.debug("Clan gate {}", open ? "opened" : "closed");
		for (Consumer<Boolean> listener : listeners)
		{
			listener.accept(open);
		}
	}

	private ClanSnapshot read()
	{
		GameState state = client.getGameState();
		if (state != GameState.LOGGED_IN && state != GameState.LOADING)
		{
			return ClanSnapshot.loggedOut();
		}

		// Only the own clan's channel counts: it is set while the account is in a clan and
		// cleared (with a ClanChannelChanged) the moment it leaves. ClanSettings is not used,
		// since a stale copy could keep the gate open after leaving.
		return ClanSnapshot.loggedIn(name(client.getClanChannel()), name(client.getGuestClanChannel()));
	}

	@Nullable
	private static String name(@Nullable ClanChannel channel)
	{
		return channel == null ? null : channel.getName();
	}
}
