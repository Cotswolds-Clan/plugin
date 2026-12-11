package com.cotswoldsclan.companion;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The mechanical bans from AGENTS.md and the Plugin Hub's rules, checked by {@link ForbiddenApiTest}.
 * Each rule says what to use instead, so a failing build tells the agent the fix.
 */
final class ForbiddenApis
{
	private static final class Rule
	{
		final String name;
		final Pattern pattern;
		final String instead;

		Rule(String name, String regex, String instead)
		{
			this.name = name;
			this.pattern = Pattern.compile(regex);
			this.instead = instead;
		}
	}

	private static final List<Rule> RULES = Arrays.asList(
		new Rule("Thread.sleep", "\\b(Thread|TimeUnit\\.\\w+)\\.sleep\\s*\\(",
			"schedule the work on a ScheduledExecutorService instead"),
		new Rule("Thread.interrupt", "\\.interrupt\\s*\\(\\s*\\)",
			"cancel the task's Future instead"),
		new Rule("awaitTermination", "\\.awaitTermination\\s*\\(",
			"call shutdownNow() and never block in startUp() or shutDown()"),
		new Rule("System.getenv", "\\bSystem\\.getenv\\b",
			"use a config item"),
		new Rule("Runtime", "\\bRuntime\\.getRuntime\\b|\\bjava\\.lang\\.management\\b|\\bManagementFactory\\b",
			"the Hub bans java.lang.Runtime and java.lang.management"),
		new Rule("external process", "\\bProcessBuilder\\b",
			"the Hub bans running external processes"),
		new Rule("reflection",
			"\\bjava\\.lang\\.reflect\\b|\\.getDeclared(Field|Method|Constructor)s?\\s*\\(|\\.setAccessible\\s*\\(|\\.getMethod\\s*\\(|\\.getField\\s*\\(",
			"the Hub bans reflection"),
		new Rule("class loading", "\\bClass\\.forName\\b|\\w*ClassLoader\\b|\\.defineClass\\s*\\(",
			"the Hub bans loading code at runtime; load resources with getClass().getResourceAsStream"),
		new Rule("Java serialization", "\\bObject(Input|Output)Stream\\b",
			"serialize with the injected Gson"),
		new Rule("native access",
			"\\bsun\\.misc\\.Unsafe\\b|\\borg\\.lwjgl\\b|\\bcom\\.sun\\.jna\\b|\\bSystem\\.load(Library)?\\s*\\(|\\bnative\\s+[\\w<>\\[\\]]+\\s+\\w+\\s*\\(",
			"the Hub bans JNI, JNA, Unsafe and LWJGL"),
		new Rule("input injection", "\\bjava\\.awt\\.Robot\\b|\\bnew\\s+Robot\\s*\\(|\\bKeyboardFocusManager\\b",
			"the Hub bans injecting input and moving focus"),
		new Rule("Desktop", "\\bjava\\.awt\\.Desktop\\b|\\bDesktop\\.(getDesktop|isDesktopSupported)\\b",
			"open links with LinkBrowser.browse"),
		new Rule("LinkBrowser.open", "\\bLinkBrowser\\.open\\b",
			"use LinkBrowser.browse"),
		new Rule("HTTP client", "\\bHttpURLConnection\\b|\\bjava\\.net\\.http\\b|\\borg\\.apache\\.http\\b|\\.openConnection\\s*\\(",
			"@Inject OkHttpClient"),
		new Rule("blocking OkHttp call", "\\.execute\\s*\\(\\s*\\)",
			"use enqueue(), never execute()"),
		new Rule("new Gson", "\\bnew\\s+Gson(Builder)?\\s*\\(",
			"@Inject Gson and derive with gson.newBuilder()"),
		new Rule("JFileChooser", "\\bJFileChooser\\b",
			"use Filepath.Chooser"),
		new Rule("restricted API", "\\.hopToWorld\\s*\\(|\\bFilepath\\.Unchecked\\b|\\.setCanSendPackets\\s*\\(",
			"any use forces a manual Hub review"),
		new Rule("net.runelite package", "^\\s*package\\s+net\\.runelite\\b",
			"keep the plugin's code in com.cotswoldsclan"),
		new Rule("template name", "\\bcom\\.example\\b|\\bExample(Plugin|Config)\\b",
			"rename everything from the example-plugin template")
	);

	private static final List<String> NON_JAVA = Arrays.asList(".kt", ".kts", ".scala", ".groovy", ".clj");

	private ForbiddenApis()
	{
	}

	/**
	 * The violations in one file under {@code src/main}.
	 *
	 * @param path the path relative to {@code src/main}, with forward slashes
	 * @param source the file's text, for Java sources; comments are ignored
	 */
	static List<String> check(String path, String source)
	{
		List<String> violations = new ArrayList<>();
		if (path.contains("META-INF/services/"))
		{
			violations.add(path + ": META-INF/services file: RuneLite finds the plugin without it");
		}
		for (String ext : NON_JAVA)
		{
			if (path.endsWith(ext))
			{
				violations.add(path + ": not Java: the Hub accepts only Java 11");
			}
		}

		String[] lines = stripComments(source).split("\n", -1);
		for (int i = 0; i < lines.length; i++)
		{
			for (Rule rule : RULES)
			{
				if (rule.pattern.matcher(lines[i]).find())
				{
					violations.add(path + ":" + (i + 1) + ": " + rule.name + ": " + rule.instead);
				}
			}
		}
		return violations;
	}

	/** Blanks out comments, keeping string literals and line breaks, so a comment may name a banned API. */
	static String stripComments(String source)
	{
		StringBuilder out = new StringBuilder(source.length());
		int i = 0;
		while (i < source.length())
		{
			char c = source.charAt(i);
			if (c == '"' || c == '\'')
			{
				int end = i + 1;
				while (end < source.length() && source.charAt(end) != c && source.charAt(end) != '\n')
				{
					end += source.charAt(end) == '\\' ? 2 : 1;
				}
				end = Math.min(end + 1, source.length());
				out.append(source, i, end);
				i = end;
			}
			else if (source.startsWith("//", i))
			{
				while (i < source.length() && source.charAt(i) != '\n')
				{
					i++;
				}
			}
			else if (source.startsWith("/*", i))
			{
				int end = source.indexOf("*/", i + 2);
				end = end < 0 ? source.length() : end + 2;
				for (int j = i; j < end; j++)
				{
					out.append(source.charAt(j) == '\n' ? '\n' : ' ');
				}
				i = end;
			}
			else
			{
				out.append(c);
				i++;
			}
		}
		return out.toString();
	}
}
