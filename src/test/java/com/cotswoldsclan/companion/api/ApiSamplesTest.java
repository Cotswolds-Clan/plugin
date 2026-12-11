package com.cotswoldsclan.companion.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * The golden samples of docs/api.md: the bodies the plugin sends and the Site answers with.
 * The Site tests against copies of these files, so they must stay well-formed and complete.
 */
public class ApiSamplesTest
{
	private static final List<String> REPORT_KINDS = Arrays.asList(
		"pet", "collection_log", "loot", "level", "xp_milestone", "quest", "speedrun", "clue", "diary",
		"combat_achievement", "slayer", "kill_count", "player_kill", "toa_unique", "leagues");

	private static final List<String> ACCOUNT_TYPES = Arrays.asList(
		"NORMAL", "IRONMAN", "ULTIMATE_IRONMAN", "HARDCORE_IRONMAN", "GROUP_IRONMAN",
		"HARDCORE_GROUP_IRONMAN", "UNRANKED_GROUP_IRONMAN");

	@Test
	public void everyReportKindHasAWellFormedSample() throws IOException
	{
		for (String kind : REPORT_KINDS)
		{
			JsonObject report = sample("reports/" + kind + ".json");
			assertEquals(kind, report.get("kind").getAsString());
			assertEquals(kind + ": id must be a UUID", report.get("id").getAsString(),
				UUID.fromString(report.get("id").getAsString()).toString());
			assertTrue(kind + ": at must be UTC", report.get("at").getAsString().endsWith("Z"));
			Instant.parse(report.get("at").getAsString());
			assertTrue(kind + ": account_type", ACCOUNT_TYPES.contains(report.get("account_type").getAsString()));
			assertTrue(kind + ": data must be an object", report.get("data").isJsonObject());
			assertEquals(kind + ": unexpected envelope field", 5, report.size());
		}
	}

	@Test
	public void tradeIsReservedAndHasNoSample()
	{
		assertNull(getClass().getResource("/api/v1/reports/trade.json"));
	}

	@Test
	public void leaguesVariantsAreLeaguesReports() throws IOException
	{
		for (String type : Arrays.asList("area", "relic", "mastery"))
		{
			JsonObject report = sample("reports/leagues-" + type + ".json");
			assertEquals("leagues", report.get("kind").getAsString());
			assertEquals(type, report.getAsJsonObject("data").get("type").getAsString());
		}
	}

	@Test
	public void linkRequestCarriesTheHashOfTheDocumentedToken() throws IOException
	{
		// docs/api.md's worked example: the token made from the bytes 0x00..0x1f.
		JsonObject request = sample("link-request.json");
		assertEquals("ea866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd0",
			request.get("token_sha256").getAsString());
		assertTrue(request.get("account_hash").getAsJsonPrimitive().isString());
		assertTrue(ACCOUNT_TYPES.contains(request.get("account_type").getAsString()));
	}

	@Test
	public void linkResponseHasACodeAndExpiry() throws IOException
	{
		JsonObject response = sample("link-response.json");
		assertTrue(response.get("code").getAsString().matches("[A-Z]+-[0-9]{4}"));
		Instant.parse(response.get("expires_at").getAsString());
	}

	@Test
	public void everyLinkStateHasASample() throws IOException
	{
		assertEquals("dm", sample("link-status-pending-dm.json").get("hint").getAsString());
		assertEquals("link_command", sample("link-status-pending-link-command.json").get("hint").getAsString());
		assertEquals("not_your_rsn", sample("link-status-refused.json").get("reason").getAsString());
		for (String state : Arrays.asList("linked", "declined", "expired"))
		{
			assertEquals(state, sample("link-status-" + state + ".json").get("state").getAsString());
		}
	}

	@Test
	public void thresholdsSampleHasEveryField() throws IOException
	{
		JsonObject thresholds = sample("thresholds.json");
		for (String field : Arrays.asList("version", "loot_min_value", "level_milestones", "level_every_from",
			"restricted_skills", "restricted_level_milestones", "restricted_level_every_from",
			"combat_level_milestones", "xp_milestone_step", "kill_count_step", "slayer_task_step",
			"clue_always_tiers", "combat_task_tiers", "diary_tiers", "leagues_task_tiers"))
		{
			assertTrue("thresholds missing " + field, thresholds.has(field));
		}
		assertEquals(15, thresholds.size());
	}

	@Test
	public void errorAndAcceptedBodies() throws IOException
	{
		JsonObject error = sample("error.json");
		assertEquals("not_linked", error.get("error").getAsString());
		assertTrue(error.has("message"));
		JsonObject accepted = sample("report-accepted.json");
		UUID.fromString(accepted.get("id").getAsString());
		assertTrue(accepted.get("duplicate").getAsJsonPrimitive().isBoolean());
	}

	@Test
	public void samplesNeverContainNull() throws IOException
	{
		// Optional fields are left out, never sent as null (Gson drops nulls by default).
		for (String path : allSamplePaths())
		{
			assertFalse(path + " contains null", sample(path).toString().contains(":null"));
		}
	}

	@Test
	public void everyJsonExampleInTheDocIsASample() throws IOException
	{
		List<JsonElement> samples = new ArrayList<>();
		for (String path : allSamplePaths())
		{
			samples.add(sample(path));
		}
		String doc = new String(Files.readAllBytes(Paths.get("docs", "api.md")), StandardCharsets.UTF_8)
			.replace("\r\n", "\n");
		Matcher block = Pattern.compile("```json\n(.*?)```", Pattern.DOTALL).matcher(doc);
		int blocks = 0;
		while (block.find())
		{
			blocks++;
			JsonElement example = new JsonParser().parse(block.group(1));
			assertTrue("docs/api.md example matches no sample:\n" + block.group(1), samples.contains(example));
		}
		assertTrue("no JSON examples found in docs/api.md", blocks > 0);
	}

	private static List<String> allSamplePaths() throws IOException
	{
		Path root = Paths.get("src", "test", "resources", "api", "v1");
		try (Stream<Path> files = Files.walk(root))
		{
			return files.filter(f -> f.toString().endsWith(".json"))
				.map(f -> root.relativize(f).toString().replace(File.separatorChar, '/'))
				.sorted()
				.collect(Collectors.toList());
		}
	}

	private static JsonObject sample(String path) throws IOException
	{
		try (InputStream in = ApiSamplesTest.class.getResourceAsStream("/api/v1/" + path))
		{
			assertNotNull("missing sample " + path, in);
			try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
			{
				JsonElement json = new JsonParser().parse(reader);
				return json.getAsJsonObject();
			}
		}
	}
}
