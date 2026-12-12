package com.cotswoldsclan.companion;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import com.cotswoldsclan.companion.api.SiteApi;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * The Hub's packager reads only these keys from {@code runelite-plugin.properties}; any other is
 * dropped with an "unused props" warning that can fail the Hub build. The install {@code warning=}
 * belongs in the manifest in {@code runelite/plugin-hub} ({@code plugins/cotswolds-companion}), not here.
 */
public class PluginPropertiesTest
{
	private static final Set<String> READ_BY_PACKAGER = new HashSet<>(Arrays.asList(
		"displayName", "author", "support", "description", "tags", "plugins", "version", "build"));

	@Test
	public void holdsOnlyKeysTheHubPackagerReads() throws IOException
	{
		Set<String> unread = new TreeSet<>(load().stringPropertyNames());
		unread.removeAll(READ_BY_PACKAGER);
		assertTrue("Keys the Hub packager doesn't read in runelite-plugin.properties: " + unread
			+ " (warning= goes in the plugin-hub manifest)", unread.isEmpty());
	}

	/** The Hub lists this version; the Site sees {@link SiteApi#VERSION} in the User-Agent. */
	@Test
	public void versionMatchesTheUserAgent() throws IOException
	{
		assertEquals(SiteApi.VERSION, load().getProperty("version"));
	}

	private static Properties load() throws IOException
	{
		Properties properties = new Properties();
		try (Reader reader = Files.newBufferedReader(Paths.get("runelite-plugin.properties"), StandardCharsets.UTF_8))
		{
			properties.load(reader);
		}
		return properties;
	}
}
