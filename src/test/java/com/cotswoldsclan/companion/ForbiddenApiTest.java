package com.cotswoldsclan.companion;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Fails the build on the APIs and files that AGENTS.md and the Plugin Hub ban outright.
 * The rules live in {@link ForbiddenApis}; add one there when a new ban is mechanical.
 */
public class ForbiddenApiTest
{
	private static final Path MAIN = Paths.get("src", "main");

	@Test
	public void theMainSourcesUseNoForbiddenApi() throws IOException
	{
		List<String> violations = new ArrayList<>();
		try (Stream<Path> files = Files.walk(MAIN))
		{
			for (Path file : files.filter(Files::isRegularFile).collect(Collectors.toList()))
			{
				String relative = MAIN.relativize(file).toString().replace('\\', '/');
				String text = relative.endsWith(".java")
					? new String(Files.readAllBytes(file), StandardCharsets.UTF_8)
					: "";
				violations.addAll(ForbiddenApis.check(relative, text));
			}
		}

		assertTrue("Forbidden in src/main (see AGENTS.md):\n" + String.join("\n", violations), violations.isEmpty());
	}

	@Test
	public void eachRuleCatchesWhatItBans()
	{
		String[][] cases = {
			{"Thread.sleep(100);", "Thread.sleep"},
			{"worker.interrupt();", "Thread.interrupt"},
			{"executor.awaitTermination(1, SECONDS);", "awaitTermination"},
			{"String home = System.getenv(\"HOME\");", "System.getenv"},
			{"Runtime.getRuntime().exec(cmd);", "Runtime"},
			{"import java.lang.management.ManagementFactory;", "Runtime"},
			{"new ProcessBuilder(\"ls\").start();", "external process"},
			{"Field f = Foo.class.getDeclaredField(\"x\");", "reflection"},
			{"import java.lang.reflect.Method;", "reflection"},
			{"Class.forName(name);", "class loading"},
			{"new URLClassLoader(urls);", "class loading"},
			{"new ObjectInputStream(in);", "Java serialization"},
			{"import sun.misc.Unsafe;", "native access"},
			{"import org.lwjgl.system.MemoryUtil;", "native access"},
			{"import com.sun.jna.Native;", "native access"},
			{"System.loadLibrary(\"x\");", "native access"},
			{"new java.awt.Robot();", "input injection"},
			{"KeyboardFocusManager.getCurrentKeyboardFocusManager();", "input injection"},
			{"Desktop.getDesktop().browse(uri);", "Desktop"},
			{"LinkBrowser.open(path);", "LinkBrowser.open"},
			{"HttpURLConnection c = (HttpURLConnection) url.openConnection();", "HTTP client"},
			{"import java.net.http.HttpClient;", "HTTP client"},
			{"import org.apache.http.client.HttpClient;", "HTTP client"},
			{"Response r = http.newCall(request).execute();", "blocking OkHttp call"},
			{"Gson gson = new Gson();", "new Gson"},
			{"new JFileChooser();", "JFileChooser"},
			{"client.hopToWorld(world);", "restricted API"},
			{"Filepath.Unchecked.resolve(p);", "restricted API"},
			{"builder.setCanSendPackets(true);", "restricted API"},
			{"package net.runelite.client.plugins.mine;", "net.runelite package"},
			{"package com.example;", "template name"},
			{"public class ExamplePlugin extends Plugin", "template name"},
		};
		for (String[] c : cases)
		{
			List<String> found = ForbiddenApis.check("java/X.java", c[0]);
			assertEquals(c[0], 1, found.size());
			assertTrue(c[0] + " → " + found.get(0), found.get(0).contains(c[1]));
		}
	}

	@Test
	public void allowedNeighboursAndCommentsPass()
	{
		String[] allowed = {
			"LinkBrowser.browse(url);",
			"gson.newBuilder().create();",
			"executor.shutdownNow();",
			"executor.execute(task);",
			"// Never use Thread.sleep() here.",
			"/** Not System.getenv: a config value. */",
			"String url = \"https://example.com\";",
			"System.getProperty(\"cotswolds.site\");",
			"package com.cotswoldsclan.companion;",
		};
		for (String line : allowed)
		{
			assertEquals(line, 0, ForbiddenApis.check("java/X.java", line).size());
		}
	}

	@Test
	public void bansFilesTheHubRejects()
	{
		assertEquals(1, ForbiddenApis.check("resources/META-INF/services/net.runelite.client.plugins.Plugin", "").size());
		assertEquals(1, ForbiddenApis.check("kotlin/X.kt", "").size());
		assertEquals(1, ForbiddenApis.check("java/X.scala", "").size());
		assertEquals(0, ForbiddenApis.check("resources/com/cotswoldsclan/companion/icon.png", "").size());
	}
}
