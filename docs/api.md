# Site API v1

The contract between the **Cotswolds Companion** (this plugin) and the clan's **Site**. The plugin is written against it and the Site implements it. It is public on purpose, since the plugin's source shows every call anyway.

Base URL: `https://api.cotswoldsclan.com/v1/`

| Endpoint | Auth | Purpose |
|---|---|---|
| [`POST /v1/link`](#post-v1link) | none | Ask for a link code for this account |
| [`GET /v1/link`](#get-v1link) | new token | Find out whether the Member has confirmed the link |
| [`POST /v1/reports`](#post-v1reports) | token | Send a Plugin Report |
| [`GET /v1/thresholds`](#get-v1thresholds) | token | Fetch the clan's current thresholds |

There is no WebSocket in v1.

## Golden samples

Every body in this document is also a file under [`src/test/resources/api/v1/`](../src/test/resources/api/v1/): one per report kind, plus the link, thresholds, error and acknowledgement bodies. They are the golden samples. For every kind it sends, the plugin's report tests assert that it sends exactly these, and the Site tests against copies of them. Changing the API means changing the samples in the same commit. [`ApiSamplesTest`](../src/test/java/com/cotswoldsclan/companion/api/ApiSamplesTest.java) checks that the samples stay complete and well-formed, and that every JSON example in this document is one of them.

## Every request

- Bodies are JSON, UTF-8, sent with `Content-Type: application/json`.
- Every request carries one `User-Agent`. The plugin sets `CotswoldsCompanion/<version> (+https://github.com/Cotswolds-Clan/plugin)`, and RuneLite's HTTP client puts its own product token in front, so the Site receives something like `RuneLite/1.13.10-b00de60 CotswoldsCompanion/1.0.0 (+https://github.com/Cotswolds-Clan/plugin)`. The Site must look for the `CotswoldsCompanion/<version>` token anywhere in the header, never match the whole header, since the RuneLite part changes with every client release.
- Field names are `snake_case`. Times are ISO-8601 in UTC with a `Z` suffix, such as `2026-12-11T09:31:42.600Z`.
- An optional field is left out when it has no value. It is never sent as `null`.

### The token

The **plugin makes the token itself**: 32 random bytes from a `SecureRandom`, encoded as base64url without padding (43 characters). It never leaves the player's client except as an `Authorization` header to the Site.

- At link time the Site receives only `token_sha256`: the SHA-256 of the token's ASCII text, as 64 lowercase hex digits.
- On later requests the token is sent as `Authorization: Bearer <token>`. The Site hashes it and looks the hash up. It stores only the hash, never the token.

Worked example (the bytes `0x00` to `0x1f`, used by the samples):

```
token        AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8
token_sha256 ea866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd0
```

### Authenticated requests

Every request with a token also carries `X-Cotswolds-Name: <current in-game name>`: the local player's name as the game shows it, with non-breaking spaces turned into plain spaces. The name doesn't affect whether the request is accepted. It lets the Site notice a Name Change on an account with a Plugin Link.

### Errors

Every error has the same body ([`error.json`](../src/test/resources/api/v1/error.json)):

```json
{
  "error": "not_linked",
  "message": "This account isn't linked. Link it again from the Cotswolds Companion panel."
}
```

`message` is for people and may change. The plugin acts only on the status and `error`.

| Status | `error` | Meaning | What the plugin does |
|---|---|---|---|
| `400` | `invalid_request` | The body is malformed, a field is missing or has the wrong type, or `kind` is unknown | Logs it at debug and drops the request. Never retries. |
| `401` | `not_linked` | No token, or the token is unknown or revoked | Drops the token and any queued reports, then shows "Link your account". Never retries. |
| `404` | `not_found` | No such endpoint | Treats it like `400` |
| `429` | `rate_limited` | Too many requests; `Retry-After` gives the wait in seconds | Waits at least `Retry-After`, then retries |
| `5xx` | `server_error` | The Site is failing | Retries with exponential backoff and jitter. Network errors are handled the same way. |

## Linking

A Plugin Link ties one RuneScape account to one of a Member's RSNs. The Member proves it from Discord. Each account links separately, and linking never adds an RSN.

1. The Member clicks Link in the panel. The plugin makes a new token and sends `POST /v1/link` with the token's hash. It sends nothing about an unlinked account before that click.
2. The panel shows the code. The Member confirms it in Discord.
3. The plugin polls `GET /v1/link` with the new token every 5 s while the code is live. It stops at the first final state (`linked`, `declined`, `refused`, `expired`) or when `expires_at` passes.
4. On `linked`, the plugin keeps the token and starts sending reports. On any other final state, it throws the token away.

### `POST /v1/link`

No auth. Request ([`link-request.json`](../src/test/resources/api/v1/link-request.json)):

```json
{
  "name": "Oak Leaf",
  "account_hash": "1234567890123456789",
  "account_type": "IRONMAN",
  "token_sha256": "ea866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd0"
}
```

| Field | Type | |
|---|---|---|
| `name` | string | The in-game name, as for `X-Cotswolds-Name` |
| `account_hash` | string | `Client.getAccountHash()` in decimal. It's a string because it doesn't fit in a JavaScript number. |
| `account_type` | string | One of the [account types](#account-types) |
| `token_sha256` | string | 64 lowercase hex digits |

Response `201 Created` ([`link-response.json`](../src/test/resources/api/v1/link-response.json)):

```json
{
  "code": "OAK-4821",
  "expires_at": "2026-12-11T09:41:42Z"
}
```

- A code is single-use, lives 10 minutes, and is bound to that account hash, name and token hash.
- Asking again from the same account hash replaces any earlier live request: its code stops working, and its token can only ever read `expired`.

Errors: `400 invalid_request`, `429 rate_limited`, `5xx`.

### `GET /v1/link`

Bearer: the new token from the request above. Response `200` with one of:

| `state` | Final | Other fields | Panel shows |
|---|---|---|---|
| `pending` | no | `hint: "dm"` | "Check Discord: confirm the DM from the bot." ([sample](../src/test/resources/api/v1/link-status-pending-dm.json)) |
| `pending` | no | `hint: "link_command"` | "Type `/link OAK-4821` in the Cotswolds Discord." No DM will come. ([sample](../src/test/resources/api/v1/link-status-pending-link-command.json)) |
| `linked` | yes | | "Linked." ([sample](../src/test/resources/api/v1/link-status-linked.json)) |
| `declined` | yes | | "The link was declined in Discord." ([sample](../src/test/resources/api/v1/link-status-declined.json)) |
| `refused` | yes | `reason` | Depends on `reason`, below ([sample](../src/test/resources/api/v1/link-status-refused.json)) |
| `expired` | yes | | "The code expired. Ask for a new one." ([sample](../src/test/resources/api/v1/link-status-expired.json)) |

```json
{
  "state": "pending",
  "hint": "dm"
}
```

`refused` reasons:

| `reason` | Panel shows |
|---|---|
| `not_member` | "Only Cotswolds Members can link an account." |
| `not_your_rsn` | "That name isn't one of your RSNs. Ask a Steward to add it with `/rsn add`." |
| `linked_elsewhere` | "This account is already linked to someone else." |

The plugin shows a generic "The link was refused." for a reason it doesn't know, so new reasons can be added without a new API version.

After a final state other than `linked`, the token can no longer be used. `GET /v1/link` keeps answering with that state until an hour after `expires_at`, and after that it answers `401`. Errors: `401 not_linked` (unknown token), `429`, `5xx`.

## Plugin Reports

### `POST /v1/reports`

Auth required. Request ([`reports/loot.json`](../src/test/resources/api/v1/reports/loot.json)):

```json
{
  "id": "3f2c9a1e-7b4d-4c8a-9e21-5d6f7a8b9c03",
  "kind": "loot",
  "at": "2026-12-11T09:31:42.600Z",
  "account_type": "IRONMAN",
  "data": {
    "source": "Abyssal demon",
    "category": "NPC",
    "npc_id": 415,
    "items": [
      {"id": 4151, "name": "Abyssal whip", "quantity": 1, "price_each": 1520000},
      {"id": 592, "name": "Ashes", "quantity": 1, "price_each": 50}
    ],
    "value": 1520050
  }
}
```

| Field | Type | |
|---|---|---|
| `id` | string | A random UUID the plugin makes once per report and keeps across retries |
| `kind` | string | One of the kinds below |
| `at` | string | When it happened in game, ISO-8601 UTC |
| `account_type` | string | One of the [account types](#account-types), at the time of the report |
| `data` | object | Typed fields for the kind, below. No rendered text and no screenshots. |

Response `202 Accepted` ([`report-accepted.json`](../src/test/resources/api/v1/report-accepted.json)):

```json
{
  "id": "3f2c9a1e-7b4d-4c8a-9e21-5d6f7a8b9c03",
  "duplicate": false
}
```

- Sending the same `id` again changes nothing and answers `202` with `duplicate: true`, so retrying is always safe. The first body sent with an `id` is the one kept.
- `202` means only that the Site has the report. Whether it becomes a Drop Alert or is Skipped is never sent back to the plugin.
- Errors: `400 invalid_request` (including an unknown `kind`), `401 not_linked`, `429`, `5xx`.

### Kinds

v1 sends these: `pet`, `collection_log`, `loot`, `level`, `xp_milestone`, `quest`, `speedrun`, `clue`, `diary`, `combat_achievement`, `slayer`, `kill_count`, `toa_unique`, `leagues`.

`player_kill` is part of v1 and the Site accepts it, but the plugin doesn't send it.

`trade` is reserved for a later version, and v1 never sends it. Deaths, logins, chat, Grand Exchange offers and group storage are never sent.

The plugin sends a report only for the local player's own events, and only if it clears the [thresholds](#get-v1thresholds).

### Common types

**Item**: an element of `items`.

| Field | Type | |
|---|---|---|
| `id` | integer | Item ID (`net.runelite.api.gameval.ItemID`), unnoted |
| `name` | string | The item's name |
| `quantity` | integer | |
| `price_each` | integer | Grand Exchange price of one, in coins, when it was received. `0` for untradeables. |

<a id="account-types"></a>**Account types**: `NORMAL`, `IRONMAN`, `ULTIMATE_IRONMAN`, `HARDCORE_IRONMAN`, `GROUP_IRONMAN`, `HARDCORE_GROUP_IRONMAN`, `UNRANKED_GROUP_IRONMAN`.

**Skills**: RuneLite's `Skill.getName()`, such as `"Attack"` or `"Runecraft"`. Level reports also use `"Combat"` for the combat level.

**Tiers** are lowercase:

- clue: `beginner`, `easy`, `medium`, `hard`, `elite`, `master`
- diary: `easy`, `medium`, `hard`, `elite`
- combat achievement: `easy`, `medium`, `hard`, `elite`, `master`, `grandmaster`
- Leagues task: `easy`, `medium`, `hard`, `elite`, `master`

### `data` by kind

Names and shapes follow what [Dink](https://github.com/pajlads/DinkPlugin/blob/master/docs/json-examples.md) already extracts for each notification, renamed to `snake_case`. Fields marked **id** identify the event: the Site uses them, together with the account and a short time window, to spot the same drop reported twice (by the plugin and by Dink, say). Optional fields are marked *opt*.

| Kind | Field | Type | | Sample |
|---|---|---|---|---|
| `pet` | `item_id` | integer, *opt* | **id**. Left out when the game message doesn't say which pet. Then only the account and `at` tell two apart. | [pet](../src/test/resources/api/v1/reports/pet.json) |
| | `name` | string, *opt* | The pet's name | |
| | `duplicate` | boolean | It was a duplicate ("you have a funny feeling…") | |
| `collection_log` | `item_id` | integer | **id**. The new slot's item. The plugin sends no report when it can't tell which item it is. | [collection_log](../src/test/resources/api/v1/reports/collection_log.json) |
| | `name` | string | | |
| | `price` | integer | Grand Exchange price, coins. `0` for untradeables. | |
| | `completed_entries` | integer, *opt* | The new total of slots filled. Left out when the game hasn't sent the counts yet. | |
| | `total_entries` | integer, *opt* | Slots in the whole log. Left out when the game hasn't sent the counts yet. | |
| `loot` | `source` | string | **id**. The NPC or event the loot came from, as the loot tracker names it | [loot](../src/test/resources/api/v1/reports/loot.json) |
| | `category` | string | RuneLite `LootRecordType`: `NPC`, `PLAYER`, `EVENT`, `PICKPOCKET` | |
| | `npc_id` | integer, *opt* | When `category` is `NPC` | |
| | `kill_count` | integer, *opt* | When the game gave one | |
| | `items` | Item[] | **id** (each `id` and `quantity`) | |
| | `value` | integer | Total Grand Exchange value: the sum of `quantity × price_each` | |
| `level` | `skill` | string | **id**. A skill, or `"Combat"` | [level](../src/test/resources/api/v1/reports/level.json) |
| | `level` | integer | **id**. The new level, virtual levels included up to 126. `127` means 200M XP, as in Dink. | |
| `xp_milestone` | `skill` | string | **id** | [xp_milestone](../src/test/resources/api/v1/reports/xp_milestone.json) |
| | `amount` | integer | **id**. The XP total reached, a multiple of `xp_milestone_step` | |
| `quest` | `quest` | string | **id**. The quest's name | [quest](../src/test/resources/api/v1/reports/quest.json) |
| | `completed_quests` | integer | | |
| | `total_quests` | integer | | |
| | `quest_points` | integer | | |
| | `total_quest_points` | integer | | |
| `speedrun` | `quest` | string | **id** | [speedrun](../src/test/resources/api/v1/reports/speedrun.json) |
| | `time_ms` | integer | **id**. This run's time, in milliseconds | |
| | `personal_best_ms` | integer | The personal best after this run | |
| | `is_personal_best` | boolean | This run set it | |
| `clue` | `tier` | string | **id**. A clue tier | [clue](../src/test/resources/api/v1/reports/clue.json) |
| | `count` | integer | **id**. Clues of this tier completed, this one included | |
| | `items` | Item[] | The reward | |
| | `value` | integer | Total Grand Exchange value of `items` | |
| `diary` | `area` | string | **id**. Such as `"Varrock"` | [diary](../src/test/resources/api/v1/reports/diary.json) |
| | `tier` | string | **id**. A diary tier | |
| | `tasks_completed` | integer, *opt* | Diary tasks done, across all areas. The plugin doesn't send it. | |
| | `tasks_total` | integer, *opt* | Diary tasks in the game. The plugin doesn't send it. | |
| `combat_achievement` | `task` | string | **id**. The task's name | [combat_achievement](../src/test/resources/api/v1/reports/combat_achievement.json) |
| | `tier` | string | The task's tier | |
| | `task_points` | integer | Points the task is worth | |
| | `total_points` | integer | Points after it | |
| | `completed_tier` | string, *opt* | The tier whose rewards this task unlocked, if it did | |
| `slayer` | `task` | string | The monster, such as `"Kalphite"` | [slayer](../src/test/resources/api/v1/reports/slayer.json) |
| | `kill_count` | integer | Kills on this task | |
| | `tasks_completed` | integer | **id**. Tasks completed, this one included | |
| | `points` | integer | Slayer points earned for it | |
| `kill_count` | `boss` | string | **id**. As the game's count message names it, such as `"Chambers of Xeric"` | [kill_count](../src/test/resources/api/v1/reports/kill_count.json) |
| | `count` | integer | **id**. The new count | |
| | `time_ms` | integer, *opt* | This kill's time, when the game showed one. With `is_personal_best`, it is the new personal best. | |
| | `is_personal_best` | boolean, *opt* | `true` when the game said it was a new personal best. Left out otherwise. | |
| `player_kill` | `victim` | string | **id**. The victim's name. The plugin doesn't send this kind. | [player_kill](../src/test/resources/api/v1/reports/player_kill.json) |
| | `victim_combat_level` | integer | | |
| `toa_unique` | `raid_level` | integer | **id** | [toa_unique](../src/test/resources/api/v1/reports/toa_unique.json) |
| | `reward_points` | integer | **id**. The party's total | |
| | `team_size` | integer | | |
| `leagues` | `type` | string | **id**. `task`, `area`, `relic` or `mastery` | [task](../src/test/resources/api/v1/reports/leagues.json), [area](../src/test/resources/api/v1/reports/leagues-area.json), [relic](../src/test/resources/api/v1/reports/leagues-relic.json), [mastery](../src/test/resources/api/v1/reports/leagues-mastery.json) |
| | `name` | string | **id**. The task, area, relic or mastery (`"Melee"`) | |
| | `tier` | string, *opt* | `task` only: a Leagues task tier | |
| | `points` | integer, *opt* | `task` only: the task's points | |
| | `total_points` | integer, *opt* | `task` only: League points after it | |
| | `tier_number` | integer, *opt* | `relic` and `mastery` only: the relic or mastery tier | |

The ToA unique report says that a purple was seen, not which item it was. The item itself comes in a `loot` report. No report the plugin sends names any player except the account's own.

## Thresholds

### `GET /v1/thresholds`

Auth required. The plugin fetches it on login and then hourly, sending the last `ETag` it got as `If-None-Match`.

- `200` with the body below and an `ETag` header (`"<version>"`), or
- `304 Not Modified` with no body, if the thresholds haven't changed since that `ETag`.

Errors: `401 not_linked`, `429`, `5xx`. On any error the plugin keeps the thresholds it has.

Response ([`thresholds.json`](../src/test/resources/api/v1/thresholds.json)). These are the clan's current values, and also the plugin's built-in defaults until its first fetch:

```json
{
  "version": 1,
  "loot_min_value": 300000,
  "level_milestones": [50, 60, 70],
  "level_every_from": 80,
  "restricted_skills": {
    "skiller": ["slayer"]
  },
  "restricted_level_milestones": [10, 20, 30, 40, 50, 55, 60, 65],
  "restricted_level_every_from": 70,
  "combat_level_milestones": [100, 110, 120, 126],
  "xp_milestone_step": 1000000,
  "kill_count_step": 100,
  "slayer_task_step": 100,
  "clue_always_tiers": ["elite", "master"],
  "combat_task_tiers": ["hard", "elite", "master", "grandmaster"],
  "diary_tiers": ["hard", "elite"],
  "leagues_task_tiers": ["elite", "master"]
}
```

`version` goes up by one whenever any value changes. Skill names and tiers compare case-insensitively.

### How the plugin applies them

The plugin's filter is **never stricter than the Site's**. It holds back only what the Site would certainly Skip, so the Site always makes the final call. Where only the Site can know something (such as which Hiscores board a player is on), the plugin sends the report.

| Field | Rule |
|---|---|
| `loot_min_value` | A `loot` report is sent if its `value` is at least this. A `clue` below `clue_always_tiers` is sent if its `value` is at least this. |
| `level_milestones` | A `level` in a skill is sent at these levels… |
| `level_every_from` | …and at every level from this one up, virtual levels and 127 (200M XP) included. |
| `restricted_skills` | Hiscores board → its Restricted skills. Any level in a skill listed under any board is sent, because only the Site can tell which board a player is on. |
| `restricted_level_milestones` | Not applied by the plugin. The Site uses these instead of `level_milestones` for a Restricted skill on that board. |
| `restricted_level_every_from` | Not applied by the plugin. The Site uses it instead of `level_every_from` for a Restricted skill on that board. |
| `combat_level_milestones` | A `level` report for `"Combat"` is sent only at these levels. |
| `xp_milestone_step` | An `xp_milestone` is sent each time a skill's XP reaches a multiple of this, with that multiple as `amount`. |
| `kill_count_step` | A `kill_count` is sent at count 1, at every multiple of this, and for every personal best. |
| `slayer_task_step` | A `slayer` report is sent when `tasks_completed` is a multiple of this. |
| `clue_always_tiers` | A `clue` of these tiers is always sent. Others need `loot_min_value`. |
| `combat_task_tiers` | A `combat_achievement` of these tiers is sent. One that unlocks a tier's rewards (`completed_tier` set) is always sent. |
| `diary_tiers` | A `diary` of these tiers is sent. |
| `leagues_task_tiers` | A Leagues `task` of these tiers is sent. Areas, relics and masteries are always sent. |

`pet`, `collection_log`, `quest`, `speedrun` and `toa_unique` have no thresholds and are always sent.

The plugin ignores fields it doesn't know, and keeps its own value for any field missing from the response. A new field can therefore be added without a new API version. A field the plugin needs to filter by needs a plugin update before the Site starts relying on it.
