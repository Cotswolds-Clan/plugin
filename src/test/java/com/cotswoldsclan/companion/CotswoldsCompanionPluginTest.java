package com.cotswoldsclan.companion;

import net.runelite.client.RuneLite;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.externalplugins.ExternalPluginManager;
import net.runelite.client.plugins.PluginDescriptor;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import org.junit.Test;

public class CotswoldsCompanionPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(CotswoldsCompanionPlugin.class);
		RuneLite.main(args);
	}

	@Test
	public void pluginClassLoadsAsCotswoldsCompanion()
	{
		PluginDescriptor descriptor = CotswoldsCompanionPlugin.class.getAnnotation(PluginDescriptor.class);
		assertNotNull(descriptor);
		assertEquals("Cotswolds Companion", descriptor.name());
		assertEquals("cotswolds-companion", descriptor.internalName());

		ConfigGroup group = CotswoldsCompanionConfig.class.getAnnotation(ConfigGroup.class);
		assertNotNull(group);
		assertEquals("cotswolds-companion", group.value());
	}
}
