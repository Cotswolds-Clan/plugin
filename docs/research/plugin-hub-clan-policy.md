# Plugin Hub policy for clan-server plugins

Research for [Cotswolds-Clan/plugin#3](https://github.com/Cotswolds-Clan/plugin/issues/3). Researched 2026-12-10.

**Question:** What does the RuneLite Plugin Hub accept and reject for a clan-specific plugin that sends data to a private clan server? What does that mean for each idea we have for the Clan Companion?

**Sources used**

- RuneLite wiki: [Rejected or Rolled-Back Features][rej] (and its git history), [Plugin Hub Review][review], [Information about the Plugin Hub][info]
- [plugin-hub README][readme] and the manifest files in [`plugins/`][manifests]
- Reviewer comments on runelite/plugin-hub PRs (linked one by one below)
- [Jagex third-party client guidelines][jagex] (2022-06-01)
- RuneLite client source ([`ConfigItem`][configitem], [`ChatChannelConfig`][chatchannel])
- The source of the plugins named below, at the commits the Hub has pinned

Anything marked **(inferred)** is my reading of precedent. No source states it.

---

## 1. Key findings

1. **Clan-specific plugins are accepted.** Dozens have been merged: Valiance, Reval, ClanSocket, Unity, triglav-clan, tsg-hub, goblin-scape and others. Reviewers sometimes ask "why not use Dink?" or "why not make it generic?". When the author declines, they review the plugin anyway ([#9397][pr9397] riktenx: *"If you are not willing or otherwise unable to use/contribute to Dink then we can review this as-is"*; [#7040][pr7040] LlemonDuck: *"It's fine to leave it as is, we just prefer people contribute to existing plugins if possible"*).
2. **A clan server needs a `warning=` line in the Hub manifest.** That warning is shown **only at install** and **cannot later be widened** to cover new data. Anything added later needs its own opt-in `@ConfigItem` with a `warning` ([#20883][pr20883]).
3. **Other players' chat** is the line reviewers drew for Valiance. Collecting chat that players type needs a separate opt-in toggle, and each player shares only **their own** messages ([#20883][pr20883]).
4. **Modifying another plugin's config is explicitly rejected** ([rejected list][rej]; [#21710][pr21710]). That rules out switching off location sharing in RuneLite's Discord plugin.
5. Sending **your own** location to a clan server, opt-in, has been accepted (triglav-clan, goblin-scape). Crowdsourcing **other** players' locations is rejected.

---

## 2. Do / don't constraints

### Third-party server and warnings

| # | Rule | Source |
|---|------|--------|
| D1 | **Do** add a `warning=` line to the Hub manifest file (`plugins/<name>`). It must say that the player's **IP address** is exposed and that the server is **not controlled or verified by RuneLite developers**, and it should name what data is sent. Reviewers often write or rewrite it for you. | [Info FAQ][info] ("required to have a warning either on the plugin, or on the configuration option enabling the setting, explaining what data is being sent"); [#21213][pr21213] (rsbfox: *"Plugin Hub policy also requires the warning to disclose that the player's IP address is exposed and that the servers are not controlled or verified by RuneLite developers"*); [#9397][pr9397]; [#12616][pr12616] |
| D2 | **Do** write the install warning broadly enough for **everything we plan to send, now and later**. It is shown only at install, and reviewers revert attempts to widen it later. Once it is set, any new kind of data needs a new opt-in `@ConfigItem` with a `warning`. The only way to re-prompt existing users is to disable the old manifest and publish a new internal name, which forces everyone to reinstall. | [#20883][pr20883] (rsbfox: *"The warning is only shown on install, so you cannot change it afterwards and start submitting anything to a server without consent from hundreds of players"*; *"you would just need to disable `valiance-clan` and make a new marker file"*); [#21213][pr21213] (*"The warning shouldn't really be updated later because it's only shown on install, so I've gone ahead and made it shorter while covering you for current and future uses"*) |
| D3 | **Do**, per feature that talks to a 3rd party, add a `@ConfigItem` that is **off by default** and carries `warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers"`. This is the alternative to D1 and how anything added after launch must be done. | [AGENTS.md](../../AGENTS.md) Config section; [#20883][pr20883]; [#19877][pr19877] (author follows this pattern) |
| D4 | **Do** say "clan data in general" in the warning. Reviewers accepted *"may submit various account information"* wording and, for a clan plugin, offered to cover *"collection log, combat achievements, boss kill counts… and anything similar to that in future"*. **Player chat and screenshots stay behind their own opt-in toggles whatever the install warning says.** | [#20883][pr20883] (rsbfox: *"Because it is a clan plugin and there is some trust involved… I would only request that chat collection and screenshot collection… will have to be behind opt in toggles for privacy reasons"*) |
| D5 | **Do** set one User-Agent on all requests and include a repository link or contact details. | [#21213][pr21213] (rsbfox: *"The User-Agent should include contact information or a link to the repository"*); [#7637][pr7637] (LlemonDuck: *"Make sure to set a proper user agent"*) |
| D6 | **Do** use the injected `OkHttpClient` with `enqueue()` and the injected `Gson`. Don't start a thread per request, and don't hand-write JSON. | [rejected list – forbidden patterns][rej]; [#7637][pr7637]; [#9397][pr9397] (riktenx: *"don't abuse thread creation"*) |
| D7 | Network IO is a **"sensitive API"**: every update that touches it may need a manual review instead of the auto-approve bot. | [rejected list – Sensitive APIs][rej]; [#20883][pr20883] ("PR will have to have a manual review label") |
| D8 | **Don't** lock significant features behind a paid external service (new plugins since 2026-10-14). A free clan server is fine. | [rejected list – paid services][rej] |

### Other players' data, chat and location

| # | Rule | Source |
|---|------|--------|
| P1 | **Don't** "crowdsource" data about other players (locations, gear, names, etc.). | [rejected list][rej] |
| P2 | **Don't** expose *significant amounts* of player information, or export it *with excessive frequency*. This was relaxed on 2026-12-02 from the stricter "Plugins which expose player information over HTTP". (AGENTS.md still quotes the old wording.) | [rejected list][rej]; wiki commit `86377f2` ("rejected: expand player data over http rule") |
| P3 | **Do** keep chat a player types behind a **separate opt-in toggle with its own warning**, and send only that player's **own** messages. Reviewers suggested reminding non-sharers in chat to turn it on, and said a plugin may *consume* `onChatboxInput` to block clan-chat messages while sharing is off. | [#20883][pr20883] (rsbfox: *"By chat I only meant chat from players. Collecting game chat without a new warning config is fine."*; *"you will need to gate the chat collection behind the new config"*). The merged Valiance config has `shareClanChat` (off by default, own warning) and `clanChatHistoryCount` ([source][valconfig]) |
| P4 | Game/system messages (broadcasts, drop/PK announcements) **do not** need a chat toggle. | [#20883][pr20883]; triglav-clan's manifest warning lists "the text of clan chat drop and PK death announcements" ([manifest][triglav]) |
| P5 | **Do** put your **own** location behind its own opt-in, off by default, and name it in the warning. triglav-clan's accepted version also never sends from Wilderness, PvP, DMM or LMS worlds or instances without a *second* opt-in, and withdraws the position on logout. | [#18035][pr18035] (merged); goblin-scape ([#7040][pr7040], merged; sends clan members' map locations to the clan site); [#12616][pr12616] ClanSocket warning names "in-game location" |
| P6 | **Don't** build a messaging or presence relay that "exposes this much information about the player/client state" or works around in-game mutes, even if it is opt-in. FriendScape was rejected **after** a full code review. | [#14785][pr14785] (Alexsuperfly) |
| P7 | **Don't** highlight or alert on specific players by name, out of respect for their Private/Off messaging setting. | [#18729][pr18729]; [rejected list][rej] ("Highlighting 'Offline' Friends") |
| P8 | Sending **who in the clan is online** (other members' names and worlds) has merged **only via the auto-approve bot**: tsg-hub [#21635][pr21635] (merged by `runelite-github-app`) and triglav-clan's warning ("which clan members are online"). That makes it weak precedent. **(inferred)** A human reviewer could object under P1/P2. | [#21635][pr21635]; [triglav manifest][triglav] |

### Other plugins, UI and code

| # | Rule | Source |
|---|------|--------|
| U1 | **Don't** modify other plugins' configs. That includes RuneLite's own Discord plugin. | [rejected list][rej] ("Plugins which modify other plugin's configs", added 2026-10-13); [#21710][pr21710] (rejected); [#19435][pr19435] (raiyni: *"You also shouldn't be overwriting other plugin's configs"*) |
| U2 | **Don't** move or alter core RuneLite UI: other plugins' overlays and info boxes, overlay anchors, root frame or sidebar. **Your own** overlays, side panel and chat messages are fine. Many merged clan plugins have them, e.g. triglav-clan's minimap countdown and Clan Feed's in-chat messages. **(inferred)** that "your own overlays" are fine, based on that precedent. | [rejected list][rej]; [#18035][pr18035]; [#11342][pr11342] |
| U3 | **Don't** use `Desktop.browse` (use `LinkBrowser.browse`), `java.io` file access (use `Filepath`), `Thread.sleep`, `System.getenv`, reflection or a second HTTP client. | [rejected list – forbidden][rej]; [#21213][pr21213] |
| U4 | `client.menuAction` is allowed **only** for the collection-log search toggle (the one way to read the whole collection log). | [rejected list – Sensitive APIs][rej] |
| U5 | **Don't** set `enabledByDefault = false`, and keep images small. The bot blocks Velexity on both. | [#22160][pr22160] |
| U6 | **Don't** open duplicate PRs. Update the marker file in the existing PR, because a new PR sends you to the back of a queue of 200+. | [#21213][pr21213]; [#22054][pr22054]; [#20782][pr20782] |
| U7 | **Do** pick a unique internal name. `clan-companion` is **already taken** (NickypooRS, now `disabled=unmaintained`). | [#22181][pr22181]; [manifest][clancompanion] |
| U8 | **Do** write the README for end users (it is published on runelite.net) and use the template BSD-2 LICENSE. | [#20782][pr20782] |

### Single-clan servers, URLs and tokens

| # | Rule | Source |
|---|------|--------|
| S1 | A **hardcoded clan URL is accepted.** Reval hardcodes `https://api.revalosrs.ee/...`, Velexity hardcodes `velexityosrs.com`, and clan-lfg uses "a fixed https constant". | [reval source][reval]; [#22160][pr22160]; [#19925][pr19925] |
| S2 | A **configurable URL is also accepted.** ClanSocket has `serverWsUrl` (blank = default), Valiance has `valianceServerUrl` (default set, "don't change"), and Clan Feed and Clan Sync have no default and need the user to configure them. Reviewers say they *prefer* generic or configurable plugins but don't require it ([#7637][pr7637] tylerwgrass; [#7040][pr7040] YvesW / LlemonDuck). | [clansocket config][csconfig]; [valiance config][valconfig]; [#11342][pr11342]; [#19877][pr19877] |
| S3 | **Inferred:** a plugin that only talks to a server the **user** types in (like Dink's webhook URL) usually has no manifest `warning=`. Dink, clan-chat-webhook and clan-feed have none. A **hardcoded** clan server always gets one. Since we hardcode our server, assume we need the warning. | [manifests][manifests] |
| S4 | **Auth tokens in config are fine in precedent.** Clan Feed has a secret key in config and Clan Sync has a "personal code". RuneLite's `@ConfigItem` has `secret = true`, which hides the value in the UI. **(inferred)** Use it for our token, and never ask for game or Jagex credentials (P6, and the "credential manager" rule now dropped from the wiki but still in AGENTS.md). | [#11342][pr11342]; [#19877][pr19877]; [ConfigItem.java][configitem] |
| S5 | **Do** gate sends on clan membership and include the account hash with every event, so the server can reject spoofed senders. A reviewer recommended this. | [#9397][pr9397] (iProdigy) |

### Privacy / GDPR

| # | Rule | Source |
|---|------|--------|
| G1 | The Hub has **no stated GDPR or privacy-policy rule**. Reviewers enforce privacy through the warning and opt-in toggles (D1–D4, P3, P5). Some authors add a privacy policy or retention statement anyway (Velexity's `PRIVACY.md`; clan-lfg's 90-day purge and "Leave group deletes data"). | [#22160][pr22160]; [#19925][pr19925] |
| G2 | **Inferred, not legal advice:** as a UK clan running the server, we are the data controller under UK GDPR for anything stored, chat logs most of all. The Hub won't check this, but a short privacy note, retention limits and a delete-my-data path are cheap. They also give reviewers what they look for in opt-in descriptions. | (inferred) |

---

## 3. Precedent table

| Plugin | Hub status | What reviewers required / said |
|---|---|---|
| **Velexity Clan Companion** ([repo](https://github.com/LiquidCRA/Velexity-clan-companion), [#22160][pr22160]) | **Open** (submitted 2026-12-10). Read-only polling of a hardcoded clan API, with a privacy policy. | Bot blockers: 6.3 MB logo image; `enabledByDefault = false` not allowed. No human review yet. |
| **ClanSocket** ([repo](https://github.com/osrs-clansocket/clansocket-plugin), [#12616][pr12616]) | **Live.** Merged 2026-06-24. Disabled 2026-10-15 in "disable unmaintained plugins", re-enabled [#19194][pr19194]. Update [#21734][pr21734] (owner-initiated data requests that the member must confirm) is **open**. | `build=standard`; reviewer **wrote the warning**: *"submits your IP address, RSN, in-game location, and extensive account data to a 3rd-party server…"*. Configurable `wss://` endpoint, 24 per-stream toggles. |
| **Valiance Clan** ([repo](https://github.com/Sicryption/ValianceClanPlugin), [#7637][pr7637]) | **Live.** Merged 2025-04-01, many updates since. | Initial: use injected OkHttp, set a User-Agent, unregister from the eventbus, use Gson. "Could this be PR'd to existing plugins?" was asked but not enforced. [#20883][pr20883]: **reviewer reverted an attempt to widen the install warning**. Clan-chat sharing (for chat replay and a staff log) had to go behind its own opt-in `@ConfigItem` with a warning. |
| **Reval Clan** ([repo](https://github.com/revalOSRS/reval-cc-plugin), [#9397][pr9397]) | **Live.** Merged 2025-12-30, frequent updates. | "Can you just use Dink?", then reviewed as-is. Attribute the Dink and Temple licences; use `enqueue`, not a thread per call; don't pin your own gson; add a `warning=` (reviewer wrote: *"…comprehensive records of your account activity and progress…"*); `authors=` must be GitHub usernames. Hardcoded URL accepted. |
| **Unity Clan** ([#21213][pr21213]) | **Live.** Merged 2026-11-23. | `Desktop.browse` → `LinkBrowser`; use `Filepath`; reviewer wrote a broad warning naming Unity, WOM and TempleOSRS; one User-Agent with a repo link; stop timers in `shutDown`. Duplicate PR [#22054][pr22054] closed. |
| **triglav-clan** ([#18035][pr18035]) | **Live.** Bot-merged. | Opt-in live location sharing to the clan site (off by default, no Wilderness/PvP/instances without a second opt-in). Very long explicit warning, including online clan members and the clan member list. |
| **tsg-hub** ([#21635][pr21635]) | **Live.** Bot-merged 2026-12-02. | Sends online clan members and their worlds, plus location when opted in. No human comment, so weak precedent. |
| **goblin-scape-clan-plugin** ([#7040][pr7040]) | **Live.** Merged 2024-11-27. | Sends members' map locations to the clan website. Asked "why clan-specific?"; told it's fine as-is. |
| **Clan Feed** ([#11342][pr11342]) | **Live.** Merged 2026-05-04. | Receive-only websocket from a user-configured URL with a secret key; shows clan event messages in chat. No manifest warning. |
| **CozyGielinor** ([#20782][pr20782]) | **Open.** | Own clan chat relayed to Discord and Discord replies shown in game. Asked for the template LICENSE, an end-user README and `Filepath`. Duplicate [#21550][pr21550] closed. |
| **Clan Sync & Loot Tracker** ([#19877][pr19877]) | **Open.** | No default URL; every upload opt-in with the standard warning. Raid party names are sent; "players merely seen nearby are never sent". |
| **Clan Web Companion** ([#22181][pr22181]) | **Open.** | Told `clan-companion` is already taken; renamed. |
| **Clan Party Hub** ([#21826][pr21826]) | **Open.** | Bot flags `javax.sound`; finder server address empty by default, warning on set. |
| **FriendScape** ([#14785][pr14785]) | **Rejected** after review. | *"exposes this much information about the player/client state, even if it is all opt in"*. Presence/location/chat relay. |
| **Clan Broadcasts** ([#9041][pr9041]), **pbsync** ([#9034][pr9034]), **Gim chat logger** ([#9852][pr9852]) | **Closed** in 2025. | Under the then-current rule "no new Discord webhook plugins, use Dink". **That rule was removed from the wiki on 2025-12-14** (commit `01d36b4`), but "contribute to Dink instead?" still comes up. |
| **activity-overlay-presets** ([#21710][pr21710]) | **Rejected.** | Modifies other plugins' configs and overlays. |

---

## 4. Per-idea verdicts

| Idea | Verdict | Conditions / why |
|---|---|---|
| **Drop / pet / collection-log / level notifications to the clan server** (Dink replacement) | **OK with conditions** | Direct precedent: Valiance, Reval, ClanSocket, triglav. Needs a manifest `warning=` that covers all planned account data (D1, D2, D4). Expect "why not Dink?" ([#9397][pr9397]); answer with the clan-specific reasons (membership gating, server-side filters, one install for members). Use OkHttp `enqueue`, Gson and a User-Agent (D5, D6). If we borrow Dink code, attribute its licence ([#9397][pr9397]). |
| **Clan chat join/leave notices** | **OK** if local only; **OK with conditions / risky** if sent to the server | Local: RuneLite's core Chat Channels plugin already has `clanChatShowJoinLeave` ([source][chatchannel]), so a reviewer may call it redundant **(inferred)**. Sending who is online to the server is other players' data: P1/P2. Only bot-approved precedent exists (P8). If we do it, name it in the warning and keep it low-frequency. |
| **Store clan chat to replay missed messages after a hop** | **OK with conditions** | Valiance does exactly this ([#20883][pr20883]). Each player must turn on a **separate opt-in toggle with its own warning**, and the plugin sends only **their own** typed messages. Never log other players' lines from your client. The replay can then show others' opted-in messages from the server. Game/system broadcasts need no toggle. Privacy note and retention advised (G2). |
| **Discord Events pushed as in-game notices** | **OK** | Inbound only. Precedent: Clan Feed (chat messages), triglav (minimap countdown), Velexity (reminders). Use our own chat messages, overlay or panel; don't touch other overlays (U2). Still covered by the IP warning, since we poll our server. |
| **Wise Old Man auto-sync** | **OK with conditions** | WOM is another 3rd party, so name it in the warning as Unity did ([#21213][pr21213]). Reviewers may point at the existing WOM plugin **(inferred)**. Calling our own server, which then talks to WOM, avoids the extra host. |
| **Collection log backfill on login** | **OK with conditions** | Reval and Valiance do this. The only allowed `client.menuAction` use is the collection-log search toggle (U4). Data can only be read when the log is opened, so this can't be silent on login **(inferred)**. Cover it in the warning. |
| **Opt-in hide-and-seek: suppress location in RuneLite's Discord plugin** | **Likely rejected** | "Plugins which modify other plugin's configs" is explicitly rejected ([rej][rej], [#21710][pr21710]). Alternative **(inferred)**: show a reminder telling the player to turn off Discord's location activity themselves. |
| **Opt-in hide-and-seek: use players' positions** | **OK with conditions** | Each player sends **their own** position, opt-in, off by default, named in the warning (triglav, goblin-scape; P5). Exclude Wilderness, PvP worlds and instances, and withdraw on logout (as triglav does). Never send other players' positions seen in your scene (P1). Show seekers only what the game logic needs **(inferred)**, keeping clear of FriendScape-style "too much client state" (P6). |

---

## 5. Open questions for the map

- **Warning wording.** Since it's install-only (D2), we must fix the full data inventory *before* the first Hub submission. Which ideas go in the base warning, and which ship as later opt-in toggles?
- **Internal name.** `clan-companion` is taken (U7). We need another, e.g. `cotswolds-clan`.
- **Hardcoded or configurable URL?** Both are accepted. Configurable makes it more generic, which reviewers prefer but don't require.
- **Online-member data.** Will the server need other members' presence? If yes, accept the review risk (P8). If no, derive presence from each member's own plugin heartbeat.
- **Privacy note and retention** for chat logs and locations (G2). Who owns this in the clan?

[rej]: https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features
[review]: https://github.com/runelite/runelite/wiki/Plugin-Hub-Review
[info]: https://github.com/runelite/runelite/wiki/Information-about-the-Plugin-Hub
[readme]: https://github.com/runelite/plugin-hub/blob/master/README.md
[manifests]: https://github.com/runelite/plugin-hub/tree/master/plugins
[jagex]: https://secure.runescape.com/m=news/third-party-client-guidelines?oldschool=1
[configitem]: https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/config/ConfigItem.java
[chatchannel]: https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/plugins/chatchannel/ChatChannelConfig.java
[triglav]: https://github.com/runelite/plugin-hub/blob/master/plugins/triglav-clan
[clancompanion]: https://github.com/runelite/plugin-hub/blob/master/plugins/clan-companion
[valconfig]: https://github.com/Sicryption/ValianceClanPlugin/blob/9f163ce80a204c8ab2a9d648b98db10044ad395b/src/main/java/com/encryptiron/ValianceConfig.java
[csconfig]: https://github.com/osrs-clansocket/clansocket-plugin/blob/master/src/main/java/com/clansocket/ClanSocketConfig.java
[reval]: https://github.com/revalOSRS/reval-cc-plugin
[pr7040]: https://github.com/runelite/plugin-hub/pull/7040
[pr7637]: https://github.com/runelite/plugin-hub/pull/7637
[pr9034]: https://github.com/runelite/plugin-hub/pull/9034
[pr9041]: https://github.com/runelite/plugin-hub/pull/9041
[pr9397]: https://github.com/runelite/plugin-hub/pull/9397
[pr9852]: https://github.com/runelite/plugin-hub/pull/9852
[pr11342]: https://github.com/runelite/plugin-hub/pull/11342
[pr12616]: https://github.com/runelite/plugin-hub/pull/12616
[pr14785]: https://github.com/runelite/plugin-hub/pull/14785
[pr18035]: https://github.com/runelite/plugin-hub/pull/18035
[pr18729]: https://github.com/runelite/plugin-hub/pull/18729
[pr19194]: https://github.com/runelite/plugin-hub/pull/19194
[pr19435]: https://github.com/runelite/plugin-hub/pull/19435
[pr19877]: https://github.com/runelite/plugin-hub/pull/19877
[pr19925]: https://github.com/runelite/plugin-hub/pull/19925
[pr20782]: https://github.com/runelite/plugin-hub/pull/20782
[pr20883]: https://github.com/runelite/plugin-hub/pull/20883
[pr21213]: https://github.com/runelite/plugin-hub/pull/21213
[pr21550]: https://github.com/runelite/plugin-hub/pull/21550
[pr21635]: https://github.com/runelite/plugin-hub/pull/21635
[pr21710]: https://github.com/runelite/plugin-hub/pull/21710
[pr21734]: https://github.com/runelite/plugin-hub/pull/21734
[pr21826]: https://github.com/runelite/plugin-hub/pull/21826
[pr22054]: https://github.com/runelite/plugin-hub/pull/22054
[pr22160]: https://github.com/runelite/plugin-hub/pull/22160
[pr22181]: https://github.com/runelite/plugin-hub/pull/22181
