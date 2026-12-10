# RuneLite API feasibility for the Clan Companion ideas

Research for [plugin#4](https://github.com/Cotswolds-Clan/plugin/issues/4). It covers what a Plugin Hub plugin can do for each idea, which API surface it would use, the caveats, and where it collides with policy (`AGENTS.md` and the RuneLite wiki).

Sources were pinned when this was written (2026-12-10). Each link goes to the exact file and line(s):

| Short name | Repository @ commit |
|---|---|
| RL | [runelite/runelite @ `6402791`](https://github.com/runelite/runelite/tree/6402791f22aefd575b4534f4fe6452700cef4714) |
| Dink | [pajlads/DinkPlugin @ `580dbe6`](https://github.com/pajlads/DinkPlugin/tree/580dbe6e37854b64fd4386fde3790b0611ff1315) |
| WOM | [wise-old-man/wiseoldman-runelite-plugin @ `1db5cee`](https://github.com/wise-old-man/wiseoldman-runelite-plugin/tree/1db5ceeb45259492aa2b9d3b7b3852123709b193) |
| WikiSync | [weirdgloop/WikiSync @ `1ff4ea0`](https://github.com/weirdgloop/WikiSync/tree/1ff4ea0653395b552844d658d3668815d82e0a79) |
| Wiki | [runelite/runelite.wiki @ `03ce272`](https://github.com/runelite/runelite/wiki) (mainly [Rejected or Rolled-Back Features](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features), "RRBF" below) |

## Summary

| # | Idea | Verdict | Main API surface | Policy flag |
|---|---|---|---|---|
| 1 | Clan members joining/leaving; real login vs hop | **Partly** | `ClanMemberJoined` / `ClanMemberLeft`, `ClanChannelChanged`, `ClanChannelMember.getWorld()`, `GameState.HOPPING` | **High.** Reporting *other* members' online state to our server is close to "crowdsourcing data about other players" (RRBF). Use self-reporting instead. |
| 2 | "Messages you missed"; inserting chat lines | **Partly.** The game keeps no history, so the server must supply it. Inserting lines works. | `ChatMessage` event, `ChatMessageManager.queue(QueuedMessage)` / `client.addChatMessage` | Inserting lines into the chat *history* is not autotyping. Relaying clan chat to a server is a privacy question (a hub precedent exists). |
| 3 | Collection log diff on login | **Partly.** Counts can be read at login. Which items were gained needs the log opened. | `VarPlayerID.COLLECTION_COUNT*` varps, chat message `New item added to your collection log:`, script 4100 while the log is open | Medium. The "Sync" trick calls `client.menuAction` (WikiSync precedent). It must be started by a user click. |
| 4 | Trigger a Wise Old Man update | **Feasible** | `POST https://api.wiseoldman.net/v2/players/{rsn}` with `accountHash`, sent with OkHttp `enqueue()` on `LOGIN_SCREEN`/`HOPPING` | It needs the third-party warning. It can be left to the WOM / XP Updater plugins, or the clan server can call WOM itself. |
| 5 | Suppress or alter the built-in Discord plugin | **No** (not acceptable) | It is technically possible with `ConfigManager.setConfiguration("discord", ...)` or `DiscordService` | **Forbidden.** RRBF says "Plugins which modify other plugin's configs". Give users guidance instead. |
| 6 | "Someone right-clicked / examined me" | **No.** Only interaction targeting is visible. | `InteractingChanged`, `Actor.getInteracting()`, `PlayerSpawned/Despawned`, `ChatMessageType.TRADEREQ` / `CHALREQ_*` | Showing it locally is fine. Uploading other players' names is crowdsourcing (forbidden). |
| 7 | Dink-style drops, pets, clog, levels, XP, quests, diaries, CAs, clues, KC, deaths | **Feasible** | Chat-message regexes, `ServerNpcLoot`/`NpcLootReceived`/`LootReceived`, `StatChanged`, varbits, `WidgetLoaded`, `ActorDeath`, scripts 3346/3347 | Low. It needs the third-party warning and must not export "excessively". |
| 8 | Stable identity and proof of account | **Partly.** A stable ID exists. Cryptographic proof does not. | `client.getAccountHash()`, `AccountHashChanged`, `Player.getName()`, `client.getLauncherDisplayName()` | Low. Treat the account hash as an identifier, not a credential. Verification needs an out-of-band step. |

---

## 1. Clan members joining/leaving the clan channel

**Verdict: partly.** Join and leave events exist and carry the member's world. The API has no "logged in" / "logged out" / "hopped" flag, so a hop has to be inferred. Policy pushes the design towards self-reporting anyway.

### API surface
- `ClanMemberJoined(ClanChannel clanChannel, ClanChannelMember clanMember)` and `ClanMemberLeft(...)`: [RL ClanMemberJoined.java](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/events/ClanMemberJoined.java), [ClanMemberLeft.java](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/events/ClanMemberLeft.java).
- `ClanChannelMember.getName()`, `getRank()`, `getWorld()`: [ClanChannelMember.java L38-L53](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/clan/ClanChannelMember.java#L38-L53).
- `ClanChannelChanged(clanChannel, clanId, guest)` fires when the **local** player joins or leaves a clan channel. The channel is `null` on leave. See [ClanChannelChanged.java](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/events/ClanChannelChanged.java).
- `client.getClanChannel()` gives a snapshot of the online members (`getMembers()`), and `client.getClanSettings()` gives the full roster with ranks: [Client.java L2027-L2066](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/Client.java#L2027-L2066).
- The local player's own state comes from `GameStateChanged`: `LOGGING_IN`, `HOPPING`, `CONNECTION_LOST`, `LOGIN_SCREEN`, `LOGGED_IN` ([GameState.java](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/GameState.java)), plus `WorldChanged`.

### Telling a real login/logout from a hop
- **Another member hopping** shows up as a `ClanMemberLeft` followed shortly by a `ClanMemberJoined`, with a different `getWorld()`. RuneLite's own Chat Channels plugin hides hops by buffering each join/leave for `MESSAGE_DELAY = 10` ticks (about 6 s). A leave and a join for the same member inside that window cancel each other out. See [ChatChannelPlugin.java L102](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/plugins/chatchannel/ChatChannelPlugin.java#L102), [L213-L230](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/plugins/chatchannel/ChatChannelPlugin.java#L213-L230), [queueJoin/queueLeave L252-L287](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/plugins/chatchannel/ChatChannelPlugin.java#L252-L287) and `addActivityMessages`. Copy this debounce (or do it server-side with a longer window, such as 30 s, because hops through the lobby can be slow).
- **The local player hopping or logging in**: `GameState` goes to `HOPPING` (hop) or `LOGGING_IN` / `LOGIN_SCREEN` (login/logout). The clan channel is then rebuilt and `ClanChannelChanged` fires. Any join/leave noise around that point should be ignored. RuneLite's Team plugin recounts from `ClanChannelChanged` rather than trusting individual events: [TeamPlugin.java L292-L316](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/plugins/team/TeamPlugin.java#L292-L316). The client is obfuscated, so the source does not show whether a burst of `ClanMemberJoined` events follows a hop. **This needs an in-game check**: log the events across a hop with `log.debug`.

### Caveats
- Events only arrive while the observing player is logged in. A server that aggregates presence will have gaps unless several members run the plugin.
- `ClanChannel` lists only members who are in the channel. Someone online but outside the channel looks offline.

### Policy flag (high)
RRBF bans plugins that "'crowdsource' data about other players, such as player locations, gear, names, etc." and those that "expose significant amounts of player information" ([RRBF L35, L38](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features)). AGENTS.md repeats this ("No crowdsourcing data about other players"). Uploading *other* members' online status and world from each client is exactly that pattern. **Recommendation:** each plugin reports **only its own** session to the server: login, logout, hop/world, using `GameStateChanged` plus the account hash. That makes the clan-channel events unnecessary for presence. They stay fine for local-only UI, such as a join/leave toast. One precedent: `clansocket` is on the hub with a broad warning ("submits your IP address, RSN, in-game location, and extensive account data"), but it reports roster snapshots. We should not rely on that kind of reviewer leniency.

## 2. Clan chat history across hop/login; "messages you missed"; inserting messages

**Verdict: partly.** The game keeps no clan chat backlog. A "missed messages" feature has to be fed from our server. Showing those lines in the chatbox is allowed.

### Does history survive a hop or login?
- Not in the vanilla client: the chat buffers reset. RuneLite's built-in **Chat History** plugin has `retainChatHistory` ("Retains chat history when logging in/out or world hopping", [ChatHistoryConfig.java L35-L37](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/plugins/chathistory/ChatHistoryConfig.java#L35-L37)). It keeps the last 100 messages it **saw** in memory, including `CLAN_CHAT` and `CLAN_MESSAGE`. It replays them after the `WELCOME` message, using `client.addChatMessage(..., postEvent=false)`: [ChatHistoryPlugin.java L107, L123-L178](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/plugins/chathistory/ChatHistoryPlugin.java#L123-L178).
- Messages sent while the player was offline (or during the gap of a hop) are never delivered to the client. No API surface can recover them.

### What "messages you missed" would need
1. A source of truth for clan chat. Some plugin user who stays online uploads clan chat lines from `ChatMessage` events of type `CLAN_CHAT`/`CLAN_MESSAGE` (sender, text, timestamp). Alternatively the server gets them some other way.
2. On login, the plugin asks the server for messages since its last-seen timestamp (OkHttp `enqueue()`). It then shows them on the client thread (`clientThread.invoke`).
3. Dedupe against Chat History's own replay if the user has it on.

### Inserting into the chatbox
- `ChatMessageManager.queue(QueuedMessage)`, built with `ChatMessageBuilder`: [ChatMessageManager.java L830-L870](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/chat/ChatMessageManager.java#L830-L870), [QueuedMessage.java](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/chat/QueuedMessage.java). The lower-level `client.addChatMessage(type, name, message, sender[, postEvent])` is at [Client.java L120-L132](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/Client.java#L120-L132).
- **This is not autotyping.** RRBF defines autotyping as inserting text "into the user's chatbox **input**" or modifying outgoing messages ([RRBF L39-L40](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features)). Adding lines to the chat **history** is what core plugins do (Chat History, Chat Channels join/leave messages). Nothing is sent to the server.
- Caveats: use `postEvent=false` (or a distinct sender) so our own handler, and other plugins such as Dink, do not treat replayed lines as new. Dink already filters `GAMEMESSAGE` from sender `runelite` ([DinkPlugin.java L289-L292](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/DinkPlugin.java#L289-L292)). Mark replayed lines visibly, for example with a "[missed]" prefix or a different colour. Do not make them look like live clan chat from a player.

### Policy flag (medium)
Uploading clan chat sends **other players'** names and messages to a third-party server. A hub precedent exists: [`clan-chat-webhook`](https://github.com/pascalla/clan-chat-webhook) relays clan chat to Discord. It still needs the third-party warning, should be opt-in, and needs a clan-level privacy notice. Whether only consenting members' lines are relayed is a product decision.

## 3. Collection log: detecting slots gained while the plugin was off

**Verdict: partly.** At login a plugin can read **how many** slots the player has, overall and per tab. It **cannot** read **which** items without the collection log interface open.

### Readable without opening the interface (varps, valid once `LOGGED_IN`)
From [VarPlayerID.java](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/gameval/VarPlayerID.java):
- `COLLECTION_COUNT` (2943) and `COLLECTION_COUNT_MAX` (2944), the unique slots obtained and the total ([L1159-L1160](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/gameval/VarPlayerID.java#L1159-L1160)).
- Per tab: `COLLECTION_COUNT_BOSSES/_MAX`, `_RAIDS`, `_CLUES`, `_MINIGAMES`, `_OTHER` (4613-4622), plus `COLLECTION_COUNT_HIGHSCORES` (4612) and `COLLECTION_COUNT_UNSYNCED` (4848). Their semantics are unverified. See [L2139-L2149, L2296](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/gameval/VarPlayerID.java#L2139-L2149).
- A handful of `COLLECTION_ITEMS_*` varps exist, but they are only a sparse subset, not a per-item bitmap.
- Dink reads `COLLECTION_COUNT` on the first `LOGGED_IN` tick and keeps it updated from `VarbitChanged`: [CollectionNotifier.java L104-L134](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/CollectionNotifier.java#L104-L134). This is enough for messages like "you gained 3 boss slots since we last saw you", by comparing against the last value the server stored.

### Live detection while running
- Chat message `New item added to your collection log: <item>` ([CollectionNotifier.java L46](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/CollectionNotifier.java#L46)). It only appears when the in-game setting `VarbitID.OPTION_COLLECTION_NEW_ITEM` (11959) has the chat option on. Dink checks `== 1` ([L136-L147](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/CollectionNotifier.java#L136-L147)).
- In popup mode, Dink catches the popup through `ScriptID.NOTIFICATION_START` (3346) and `NOTIFICATION_DELAY` (3347) ([L149-L160](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/CollectionNotifier.java#L149-L160); [ScriptID.java L392-L399](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/ScriptID.java#L392-L399)).

### Needs the interface open (the full item list with quantities)
- While the collection log is open, its **search** runs client script **4100** once for every obtained item. Plugins capture it in `ScriptPreFired`, where `args[1]` is the item id and `args[2]` the quantity. WikiSync (the official wiki plugin, on the hub) does exactly this ([WikiSyncPlugin.java L206-L220](https://github.com/weirdgloop/WikiSync/blob/1ff4ea0653395b552844d658d3668815d82e0a79/src/main/java/com/andmcadams/wikisync/WikiSyncPlugin.java#L206-L220)).
- To trigger the search, WikiSync injects a "Sync" button into the log (after script 7797, `COLLECTION_LOG_SETUP`). When it is clicked, it calls `client.menuAction(-1, InterfaceID.Collection.SEARCH_TOGGLE, MenuAction.CC_OP, 1, -1, "Search", null); client.runScript(2240);` ([SyncButtonManager.java L110-L123](https://github.com/weirdgloop/WikiSync/blob/1ff4ea0653395b552844d658d3668815d82e0a79/src/main/java/com/andmcadams/wikisync/SyncButtonManager.java#L110-L123)). `COLLECTION_COUNT` tells you when every item has arrived.
- So the flow is: on login compare counts, and if they went up, prompt "open your collection log and press Sync".

### Policy flag (medium)
`client.menuAction` programmatically fires a widget op. AGENTS.md says "No injecting input events". The WikiSync pattern was accepted because a **user click** on the plugin's own button starts it, and it only opens the log's search. Copy that shape exactly. Never run it automatically on login.

## 4. Triggering a Wise Old Man update

**Verdict: feasible.**

- The WOM plugin sends a POST to `api.wiseoldman.net/v2/players/{username}` with `{accountHash}`, through OkHttp `enqueue` ([WomClient.java L530-L539](https://github.com/wise-old-man/wiseoldman-runelite-plugin/blob/1db5ceeb45259492aa2b9d3b7b3852123709b193/src/main/java/net/wiseoldman/web/WomClient.java#L530-L539)). It does this:
  - once on the first `LOGGED_IN` tick;
  - on `LOGIN_SCREEN` / `HOPPING` if total XP moved by more than `XP_THRESHOLD = 10_000` or a level was gained ([WomUtilsPlugin.java L161, L866-L900, L904-L930](https://github.com/wise-old-man/wiseoldman-runelite-plugin/blob/1db5ceeb45259492aa2b9d3b7b3852123709b193/src/main/java/net/wiseoldman/WomUtilsPlugin.java#L866-L900)).
  - It skips tournament worlds.
- The core **XP Updater** plugin has an opt-in `wiseoldman` toggle (default off) that does the same thing on logout/hop. It posts form `accountHash` to `/v2` (or `/league` on seasonal worlds) and skips DMM, no-save and tournament worlds: [XpUpdaterPlugin.java L95-L115, L200-L226](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/plugins/xpupdater/XpUpdaterPlugin.java#L200-L226); [XpUpdaterConfig.java L55-L66](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/plugins/xpupdater/XpUpdaterConfig.java#L55-L66).
- Caveats: WOM pulls from the official hiscores, which only reflect progress after logout, so the plugin cannot push stats itself. Unranked skills and bosses stay unknown. Because the update only needs an RSN, **the clan server can call WOM's API itself** (for example when the plugin reports a logout), without a second third-party call from the client.
- Policy: any client-side call to WOM is a third-party server call. It must be opt-in, carry the IP warning, and be off by default (AGENTS.md "Config"). Reading another plugin's config (as WOM reads `xpupdater.wiseoldman`) is fine. Writing it is not (see #5).

## 5. Suppressing or altering the built-in Discord plugin

**Verdict: no.** It is technically possible but not acceptable on the hub.

- What it shares: area types (city, dungeon, boss, minigame, raid, region) and skilling activity, each with a toggle in config group `discord` (`showCityActivity`, `showDungeonActivity`, `showRegionsActivity`, ...): [DiscordConfig.java L33, L87-L158](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/plugins/discord/DiscordConfig.java#L87-L158).
- Technically, `ConfigManager` is an injectable singleton with `setConfiguration(group, key, value)` ([ConfigManager.java L94-L96, L904-L920](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/config/ConfigManager.java#L904-L920)). `DiscordService.updatePresence` is injectable too ([DiscordService.java L141](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-client/src/main/java/net/runelite/client/discord/DiscordService.java#L141)), but the Discord plugin would overwrite it on its next update.
- Policy: RRBF lists "**Plugins which modify other plugin's configs**" as rejected ([RRBF L45](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features)). Toggling or disabling another plugin through `PluginManager` falls under the same spirit.
- Alternative: show an info panel or chat hint telling members which Discord plugin toggles to switch off. The plugin may read `discord.*` config to tell whether the warning is needed.

## 6. "Another player right-clicked / examined / interacted with me"

**Verdict: no** for right-click and examine. Interaction targeting is partly visible.

- Right-clicking (opening a menu on) another player, and examining, are purely client-side for the clicking player. Nothing is sent to the target's client, so it cannot be detected.
- What can be detected:
  - `InteractingChanged(source, target)` where `target == client.getLocalPlayer()`. Another player in view starts **following, attacking, trading or using an item on** you, and the server sets their interacting target to you ([InteractingChanged.java](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/events/InteractingChanged.java), [Actor.getInteracting() L65-L83](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/Actor.java#L65-L83)). Dink uses the same event the other way round, to track the local player's last target ([DeathNotifier.java L186-L190](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/DeathNotifier.java#L186-L190)).
  - Requests appear as chat messages: `TRADEREQ` (101), `CHALREQ_TRADE` (103, duel), `CHALREQ_FRIENDSCHAT`, `CHALREQ_CLANCHAT` ([ChatMessageType.java L139-L178](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/ChatMessageType.java#L139-L178)).
  - Players near me: `PlayerSpawned` / `PlayerDespawned`, within about 15 tiles (follow AGENTS.md "track via spawn events, don't scan").
  - Friends logging in/out: `LOGINLOGOUTNOTIFICATION`.
- Policy: local-only display is fine. Sending names of nearby or interacting players to a server is crowdsourcing (RRBF L38). Anything that looks like "who is targeting me" in PvP/PvM is restricted ("No NPC focus identification" and the PvP target rules in AGENTS.md).

## 7. Dink-style notifications: triggers Dink uses

**Verdict: feasible.** These are proven in Dink, which is on the hub. All chat triggers go through `DinkPlugin.onChatMessage`, which routes `GAMEMESSAGE`, `CLAN_MESSAGE`/`FRIENDSCHATNOTIFICATION` and `MESBOX` to the notifiers ([DinkPlugin.java L265-L330](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/DinkPlugin.java#L265-L330)). Paths below are under `src/main/java/dinkplugin/notifiers/` at the Dink commit.

| Event | Dink trigger(s) |
|---|---|
| **Drops** | `ServerNpcLoot` (`net.runelite.client.events`), `NpcLootReceived`, `PlayerLootReceived`, `LootReceived` (loot tracker), plus game-message parsing ([LootNotifier.java L142-L195](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/LootNotifier.java#L142-L195)) |
| **Pets** | Game message `You have a funny feeling like you...` / `You feel something weird sneaking...` (`PET_REGEX` L52). The pet name comes from the clan broadcast `CLAN_REGEX` (L55, matched only when the user is the local player, L149-L167), `Untradeable drop:`, and `NOTIFICATION_DELAY` for clog popups ([PetNotifier.java](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/PetNotifier.java#L52-L57)) |
| **Collection log** | Chat `New item added to your collection log:`, varbit `OPTION_COLLECTION_NEW_ITEM`, scripts 3346/3347 for popups, and varps `COLLECTION_COUNT`/`_MAX` for progress and rank ([CollectionNotifier.java L46-L162](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/CollectionNotifier.java#L46-L162)) |
| **Levels** | `StatChanged`, with levels compared against a baseline seeded on login. Virtual levels go up to 126 ([LevelNotifier.java L117-L170](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/LevelNotifier.java#L117-L170)) |
| **XP milestones** | Same `StatChanged` path. Fires when XP crosses a multiple of `xpInterval` million, only for level 99+ skills ([LevelNotifier.java L158-L164](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/LevelNotifier.java#L158-L164)) |
| **Quests** | `WidgetLoaded` for `InterfaceID.QUESTSCROLL`, reading `Questscroll.QUEST_TITLE`. Progress comes from `VarbitID.QUESTS_COMPLETED_COUNT`/`QUESTS_TOTAL_COUNT`, `VarPlayerID.QP`, `VarbitID.QP_MAX` ([QuestNotifier.java L34-L51](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/QuestNotifier.java#L34-L51)) |
| **Diaries** | `VarbitChanged` on the per-diary completion varbits (`domain/AchievementDiary.DIARIES`, baseline initialised 4 ticks after login), with the `MESBOX` `Congratulations! You have completed all of the ... tasks` as fallback ([DiaryNotifier.java L51, L96, L131-L160](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/DiaryNotifier.java#L131-L160)) |
| **Combat achievements** | Game message `Congratulations, you've completed a(n) <tier> combat task: <task>.`, with points from `VarbitID.CA_POINTS` and `CA_THRESHOLD_*` ([CombatTaskNotifier.java L25-L75, L142-L147](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/CombatTaskNotifier.java#L25-L75)) |
| **Clues** | Game message `You have completed N <tier> Treasure Trails.` plus `WidgetLoaded` `InterfaceID.TRAIL_REWARDSCREEN` (items in `TrailRewardscreen.ITEMS`) ([ClueNotifier.java L38-L90](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/ClueNotifier.java#L38-L90)) |
| **Kill counts** | Game messages `Your <boss> kill count is: N` (and the chest/completion/lap variants), `Your completed <x> count is`, and the time/PB regex. Also friends-chat notifications for raids, and the Barbarian Assault widget for the Penance Queen ([KillCountNotifier.java L45-L107](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/KillCountNotifier.java#L45-L107)) |
| **Deaths** | `ActorDeath` where the actor is the local player, plus special cases: the Fortis doom message, the ToA death message, and a ToB portal script read through `ScriptPreFired`. The killer comes from `InteractingChanged` ([DeathNotifier.java L146-L190](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/DeathNotifier.java#L146-L190)) |
| (Slayer, speedruns, etc.) | Game-message regexes ([SlayerNotifier.java L25-L29](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/notifiers/SlayerNotifier.java#L25-L29)) and `WidgetLoaded` `QUESTSCROLL_SPEEDRUN` |

Caveats: chat-based triggers depend on English message text and on the player's in-game broadcast and notification settings. Dink's README documents these settings, and the Clan Companion onboarding should too. Replacing Dink means maintaining these regexes when Jagex changes wording. Dink's BSD-2 licence allows reuse with attribution. Policy: report only the local player's own achievements (not other members' clan broadcasts), and keep the third-party warning.

## 8. Stable player identity and proving which account the plugin runs on

**Verdict: partly.** There is a stable per-account identifier. There is no way to prove it to a server.

- `client.getAccountHash()` is "a unique per-RuneScape-Account identifier or -1 if the client has not logged in yet" ([OAuthApi.java L27-L32](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/com/jagex/oldscape/pub/OAuthApi.java#L27-L32); `Client extends OAuthApi`). It survives name changes. Changes are announced by the `AccountHashChanged` event ([AccountHashChanged.java](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/events/AccountHashChanged.java)). WOM and the XP Updater send it with every update. ClanSocket sends it as `Long.toUnsignedString`. Dink sends a salted SHA-224 hash of it (`dinkAccountHash`, [Utils.java L430](https://github.com/pajlads/DinkPlugin/blob/580dbe6e37854b64fd4386fde3790b0611ff1315/src/main/java/dinkplugin/util/Utils.java#L430)).
- RSN: `client.getLocalPlayer().getName()` is available after login and changes on a name change. `client.getLauncherDisplayName()` is set only when launched from the Jagex launcher ([Client.java L155-L160](https://github.com/runelite/runelite/blob/6402791f22aefd575b4534f4fe6452700cef4714/runelite-api/src/main/java/net/runelite/api/Client.java#L155-L160)). The account type comes from `VarbitID.IRONMAN`.
- **Proof:** nothing in the client is signed by Jagex. A modified client or a plain `curl` can claim any hash and RSN. Options for the server:
  1. Treat `(accountHash, RSN)` as a claim, and bind it to a server-issued token on first contact ("trust on first use"). A later RSN change under the same hash is a rename. A hash claiming an RSN already bound elsewhere gets flagged.
  2. One-time verification out of band. The server issues a short code and the **player types it themselves** in clan chat. Typing it manually is fine; the plugin must never type it, because that is autotyping. Other members' plugins see it through `ChatMessage` `CLAN_CHAT`, and so might a clan bot account, or the player could post it in Discord. Note that this re-uses "observe other players' chat", so keep it to verification codes only.
  3. Cross-check the RSN against the clan roster from `client.getClanSettings().getMembers()` (reported by the player themselves) and against WOM group membership.
- The hash is account-identifying, so don't log it at INFO and don't expose it publicly. Hashing it with a server secret before storage, as Dink does, is good practice.

---

## Other findings worth tracking
- **Name collision:** a Plugin Hub entry `clan-companion` already exists (marked `disabled=unmaintained`, from NickypooRS/clan-companion). Pick a distinct `internalName` / hub folder name, such as `cotswolds-clan-companion`.
- **Hub precedents:** `clansocket` (a broad clan-telemetry plugin with an extended warning), `clan-chat-webhook` (relays clan chat), `clan-activity-tracker` (other members' last-seen data, **local CSV only**), and `dink`, `wikisync` and `wom-utils` as above.
- Every server call goes through injected OkHttp `enqueue()`, never on the client thread. A feature toggle that contacts our server must be opt-in and carry the IP warning (AGENTS.md "Config"). The wiki's [Information about the Plugin Hub](https://github.com/runelite/runelite/wiki/Information-about-the-Plugin-Hub) also requires the warning to explain *what data* is sent.
