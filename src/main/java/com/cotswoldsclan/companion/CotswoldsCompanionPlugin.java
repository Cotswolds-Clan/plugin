package com.cotswoldsclan.companion;

import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import net.runelite.client.config.ConfigManager;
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

	private NavigationButton navigationButton;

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
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navigationButton);
		navigationButton = null;
	}

	@Provides
	CotswoldsCompanionConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(CotswoldsCompanionConfig.class);
	}
}
