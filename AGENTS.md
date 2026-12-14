# RuneLite Plugin Development — Agent Guidelines

## Pull requests

- Start each new task on a feature branch from the latest `origin/master`. Never commit or push directly to `master`.
- Keep follow-up changes on the same feature branch. If it’s unclear whether a request belongs to the current branch, ask before committing.
- When asked to “commit and push”, push the feature branch to GitHub, open a pull request against `master` (or update the existing one), and share the PR link with the user.
- Leave the PR open for review. Only merge or enable auto-merge when the user explicitly requests it.

## Banned APIs

`ForbiddenApiTest` fails `./gradlew test` (and CI) on every API and file the Hub bans outright, such as `Thread.sleep`, reflection, `new Gson()` or `execute()` on OkHttp, and names the fix. When a new ban is mechanical, add a rule to `ForbiddenApis` rather than a line here.

## Hub rules

Designing a feature or reviewing a diff: check `docs/hub-rules.md`, the features the Plugin Hub rejects (boss, PvP, menu, interface, input, privacy and content rules, plus the restricted APIs that force a manual review).

## Logging

- Use `log.debug()` for developer/diagnostic logging.
- Do not use `log.info` for per-frame or per-event logging - RuneLite runs at INFO level in production, so high-frequency info logs will pollute user logs. `log.info()` is fine for one-time startup/shutdown messages or infrequent events.

## Threading & Concurrency

- Keep `startUp()` and `shutDown()` non-blocking: stop executors with `shutdownNow()`.
- Never do blocking network IO or disk IO on the client thread. The OkHttp thread pool can be used for blocking network requests.
  If you need to call back into `client` from the okhttp threadpool, such as from the response queued with `enqueue()`, use `clientThread.invoke()`
- Explicitly cancel scheduled tasks (e.g. `ScheduledFuture`) on shutdown, in addition to shutting down the executor.
- For batching async work, use `CompletableFuture.allOf()` — not `CountDownLatch`.

## Performance

- Don't scan the entire scene every tick or frame. Use events such as object and npc (de)spawn to track what you care about and maintain your own collection.
- Keep the computations in Overlays, which are run each frame, to a minimum.

## API Usage

- Use `net.runelite.api.gameval` package constants — `ItemID`, `InterfaceID`, `ObjectID`, etc. Never hardcode magic numbers when gameval constants can be used instead.
- When looking up Widgets, pass the component ID from gamevals (eg `client.getWidget(InterfaceID.DomEndLevelUi.LOOT_VALUE)`) - do not manually combine interface + component child IDs.

## HTTP & JSON

- `@Inject OkHttpClient` for all HTTP requests, sent with `enqueue()`.
- `@Inject Gson`; derive variants with `.newBuilder()`.
- Do not add transitive dependencies from `runelite-client` directly to `build.gradle`, such as gson, guice, or okhttp.

## File I/O

- All file i/o must go through the Filepath utility. Use of Filepath requires setting PluginDescriptor `internalName` to the internal name of the plugin.
- To migrate a legacy plugin data folder from .runelite automatically, set PluginDescriptor `legacyDataDirectory` to the name of the legacy folder.

## Config

- Config group names must be specific — e.g. `"deadman-prices"`, not `"deadman"`.
- Never rename a config key or config group without providing a migration. Renaming silently resets users' saved settings.
- If you add a `@ConfigItem` that toggles a feature involving a third-party server, it must:
  - Be **disabled by default** (opt-in)
  - Have a `warning` field set to: `"This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers"`
- A plugin-wide alternative is a `warning=` line in the Plugin Hub manifest, naming what data is sent. It is shown only at install, and reviewers will not let it be widened later (plugin-hub#20883), so cover every kind of data the plugin will ever send. Anything outside it needs its own off-by-default `@ConfigItem` with the warning above.
- Players' own typed chat and screenshots always need their own opt-in toggle, whatever the install warning says. Only ever send the local player's own messages.
- Set one User-Agent on every request to a third-party server, including a link to this repo.

## Plugin Setup & Packaging

- Rename everything from the template. Do not leave `com.example`, `ExamplePlugin`, `ExampleConfig`, or `example` as the config group. Rename the package path, class names, config group, `build.gradle` group, `settings.gradle` project name, and `runelite-plugin.properties`.
- Do not commit build artifacts — no `.class` files, `out/` directories, or `.tmp` directories.
- `build.gradle` must target Java 11** and match the structure of the example-plugin template.
- Retain a permissive license, such as BSD-2.

## Resources & Assets

- Optimize icon PNGs. Java loads images at full resolution in memory (`width × height × 4` bytes), so a seemingly small file can use significant memory.
- Ensure PNGs are actually PNGs — do not rename JPEGs or ICOs to `.png`.

## Cleanup

- Remove unused config classes, fields, and imports.
- Clean up subscriptions, listeners, and overlays in `shutDown()`.
- Do not mix code reformatting with feature changes in the same commit — it makes diffs unreadable for reviewers.

## Testing

You cannot verify plugin behavior yourself. Even if you have screen-capture or computer-use tools available, **do not use them to interact with RuneScape** — automating game input violates Jagex's third-party client guidelines and will get the user's account banned. Only the user can confirm a plugin works in-game.

After completing a task, do not declare it done. Instead:

1. Offer to launch RuneLite for the user. Until the Site is live, start the stub Site in the background with `./gradlew stub`, then run `./gradlew run -PsiteUrl=http://localhost:8787`; `StubSite`'s Javadoc covers linking and making reports fail. Once the Site is live, plain `./gradlew run`.
2. Instruct the user to follow the "Using Jagex Accounts" instructions found at https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts to login to the development client.
3. Tell the user *what to test* — the specific behavior you changed, the golden path, and any edge cases worth exercising.
4. Wait for the user to confirm the feature works in-game before considering the task complete. A clean JVM start is not a passing test.

## Submitting

When submitting a pull request to runelite/plugin-hub, append an attribution footer to the PR description structured like:

Generated-by: Claude Code

## Agent skills

### Issue tracker

Issues are tracked in GitHub Issues via the `gh` CLI, shared with the `bot` and `site` repos. This repo is **public**; `bot` and `site` are private, so planning (wayfinder maps included) and anything about bot or Site internals goes there. See `docs/agents/issue-tracker.md`.

### Triage labels

Default vocabulary: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

The clan glossary lives in the bot repo. See `docs/agents/domain.md`.

