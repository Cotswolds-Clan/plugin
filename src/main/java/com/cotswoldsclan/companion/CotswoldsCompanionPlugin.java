package com.cotswoldsclan.companion;

import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;

@PluginDescriptor(
	name = "Cotswolds Companion",
	internalName = "cotswolds-companion",
	description = "Posts your drops and achievements to the Cotswolds clan Discord, replacing Dink.",
	tags = {"clan", "cotswolds", "discord", "drops", "loot"}
)
public class CotswoldsCompanionPlugin extends Plugin
{
	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ClientThread clientThread;

	@Inject
	private EventBus eventBus;

	@Inject
	private ClanGate clanGate;

	private NavigationButton navigationButton;
	private Consumer<Boolean> gateListener;

	@Override
	protected void startUp()
	{
		CotswoldsCompanionPanel panel = new CotswoldsCompanionPanel();
		BufferedImage icon = ImageUtil.loadImageResource(getClass(), "icon.png");
		navigationButton = NavigationButton.builder()
			.tooltip("Cotswolds Companion")
			.icon(icon)
			.priority(10)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navigationButton);

		gateListener = open -> SwingUtilities.invokeLater(() -> panel.setGateOpen(open));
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

		clientToolbar.removeNavigation(navigationButton);
		navigationButton = null;
	}

	@Provides
	CotswoldsCompanionConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(CotswoldsCompanionConfig.class);
	}
}
