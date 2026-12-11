package com.cotswoldsclan.companion;

import com.cotswoldsclan.companion.api.SiteLinkApi;
import com.cotswoldsclan.companion.api.SiteReportApi;
import com.cotswoldsclan.companion.detect.ClientReads;
import com.cotswoldsclan.companion.detect.CombatTaskPoints;
import com.cotswoldsclan.companion.detect.Detectors;
import com.cotswoldsclan.companion.detect.GameReads;
import com.cotswoldsclan.companion.detect.Items;
import com.cotswoldsclan.companion.detect.LeagueWorld;
import com.cotswoldsclan.companion.detect.PlayerSkills;
import com.cotswoldsclan.companion.detect.PlayerVars;
import com.cotswoldsclan.companion.detect.PvpWorld;
import com.cotswoldsclan.companion.link.LinkAccount;
import com.cotswoldsclan.companion.link.LinkView;
import com.cotswoldsclan.companion.link.PluginLink;
import com.cotswoldsclan.companion.link.Scheduler;
import com.cotswoldsclan.companion.report.ReportSender;
import com.cotswoldsclan.companion.report.ThresholdFetcher;
import com.cotswoldsclan.companion.report.ThresholdFilter;
import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;

@Slf4j
@PluginDescriptor(
	name = "Cotswolds Companion",
	internalName = "cotswolds-companion",
	description = "Posts your drops and achievements to the Cotswolds clan Discord, replacing Dink.",
	tags = {"clan", "cotswolds", "discord", "drops", "loot"}
)
public class CotswoldsCompanionPlugin extends Plugin
{
	/** Account types by the value of {@link VarbitID#IRONMAN}, as docs/api.md names them. */
	private static final String[] ACCOUNT_TYPES = {
		"NORMAL", "IRONMAN", "ULTIMATE_IRONMAN", "HARDCORE_IRONMAN", "GROUP_IRONMAN",
		"HARDCORE_GROUP_IRONMAN", "UNRANKED_GROUP_IRONMAN",
	};

	@Inject
	private Client client;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ConfigManager configManager;

	@Inject
	private EventBus eventBus;

	@Inject
	private ItemManager itemManager;

	@Inject
	private ClanGate clanGate;

	@Inject
	private SiteLinkApi linkApi;

	@Inject
	private SiteReportApi reportApi;

	@Inject
	private ThresholdFilter thresholdFilter;

	private NavigationButton navigationButton;
	private Consumer<Boolean> gateListener;
	private volatile ScheduledExecutorService executor;
	private PluginLink link;
	/** Every detector sends its reports through this. */
	private ReportSender reports;
	private ThresholdFetcher thresholds;
	private Detectors detectors;
	/** The RuneScape profile the running link session saves to. */
	@Nullable
	private String linkProfile;

	@Override
	protected void startUp()
	{
		executor = Executors.newSingleThreadScheduledExecutor();
		CotswoldsCompanionPanel panel = new CotswoldsCompanionPanel(() -> link.linkClicked());
		SecureRandom random = new SecureRandom();
		link = new PluginLink(linkApi, this::schedule, Clock.systemUTC(), random, view ->
		{
			SwingUtilities.invokeLater(() -> panel.showLink(view));
			if (view.getPhase() == LinkView.Phase.LINKED)
			{
				// Logged in linked, or just linked. Off this thread: the link's lock is held here.
				schedule(Duration.ZERO, () ->
				{
					if (link.token() == null)
					{
						// Logged out or unlinked before this ran: stop() has already been called.
						return;
					}
					reports.resume();
					thresholds.start();
				});
			}
		});
		reports = new ReportSender(reportApi, link, this::schedule, Clock.systemUTC(), random, UUID::randomUUID);
		thresholds = new ThresholdFetcher(reportApi, link, this::schedule, thresholdFilter);
		detectors = new Detectors(PlayerSkills.of(client), CombatTaskPoints.of(client), thresholdFilter, reports,
			GameReads.of(client), PlayerVars.of(client), PvpWorld.of(client), LeagueWorld.of(client),
			Items.of(client, itemManager), ClientReads.of(client));
		detectors.register(eventBus);

		BufferedImage icon = ImageUtil.loadImageResource(getClass(), "icon.png");
		navigationButton = NavigationButton.builder()
			.tooltip("Cotswolds Companion")
			.icon(icon)
			.priority(10)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navigationButton);

		gateListener = open ->
		{
			if (!open)
			{
				// Logged out or left the clan: stop polling and sending. A new session starts on the next tick in the gate.
				link.end();
				reports.stop();
				thresholds.stop();
			}
			SwingUtilities.invokeLater(() -> panel.setGateOpen(open));
		};
		clanGate.addListener(gateListener);
		clanGate.start();
		eventBus.register(clanGate);
		// The plugin may start while already logged in, so read the clan once now.
		clientThread.invoke(clanGate::refresh);
	}

	@Override
	protected void shutDown()
	{
		eventBus.unregister(clanGate);
		clanGate.removeListener(gateListener);
		clanGate.stop();
		gateListener = null;

		detectors.unregister(eventBus);
		detectors = null;
		link.end();
		reports.stop();
		thresholds.stop();
		executor.shutdownNow();
		executor = null;
		linkProfile = null;

		clientToolbar.removeNavigation(navigationButton);
		navigationButton = null;
	}

	/**
	 * Starts linking once the account in the gate can be read: the player's name and the
	 * RuneScape profile are not always ready on the tick the gate opens.
	 */
	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (!clanGate.isActive())
		{
			return;
		}

		String profile = configManager.getRSProfileKey();
		LinkAccount running = link.account();
		if (running != null && running.getHash() == client.getAccountHash() && profile != null && profile.equals(linkProfile))
		{
			return;
		}

		LinkAccount account = readAccount();
		if (account == null || profile == null)
		{
			return;
		}

		linkProfile = profile;
		link.start(account, new ProfileLinkStore(configManager, profile));
	}

	@Nullable
	private LinkAccount readAccount()
	{
		Player player = client.getLocalPlayer();
		long hash = client.getAccountHash();
		if (player == null || player.getName() == null || hash == -1)
		{
			return null;
		}

		int type = client.getVarbitValue(VarbitID.IRONMAN);
		if (type < 0 || type >= ACCOUNT_TYPES.length)
		{
			log.debug("Unknown account type {}", type);
			type = 0;
		}
		return new LinkAccount(player.getName(), hash, ACCOUNT_TYPES[type]);
	}

	private Scheduler.Cancellable schedule(Duration delay, Runnable task)
	{
		ScheduledFuture<?> future = executor.schedule(task, delay.toMillis(), TimeUnit.MILLISECONDS);
		return () -> future.cancel(false);
	}

	@Provides
	CotswoldsCompanionConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(CotswoldsCompanionConfig.class);
	}
}
