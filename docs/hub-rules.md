# Plugin Rules & Restrictions

Features that are **forbidden or restricted** in RuneLite hub plugins.
Sourced from [Jagex's Third-Party Client Guidelines](https://secure.runescape.com/m=news/third-party-client-guidelines?oldschool=1) and RuneLite's [Rejected or Rolled-Back Features](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features).

Forbidden features can lead to rejection. Sensitive and restricted APIs have separate review requirements.

Last checked against the wiki page on 2026-12-11 (wiki commit `03ce272`; the page is unchanged since `1438698`). The wiki changes often: re-check it before submitting.

## Forbidden Language Features

Java 11 only. `ForbiddenApiTest` fails the build on the banned APIs (the rules are in `ForbiddenApis`). It can't see these, so they are left to review:

- No downloading code or generating code at runtime
- No minified or obfuscated code

## Sensitive APIs

RuneLite allows these APIs and may require additional review when related code changes. Using one alone does not rule out automated review.

- Network IO
- `Client.menuAction`: only one use is accepted, fetching collection log data: `client.menuAction(-1, InterfaceID.Collection.SEARCH_TOGGLE, MenuAction.CC_OP, 1, -1, "Search", null)`. It must run only when the user does it themselves (e.g. clicks a button), never automatically.
- `Client.runScript` (scripts that send server actions throw by default)

## Restricted APIs

RuneLite requires manual review for any plugin using these APIs.

- `Client.hopToWorld`
- `Filepath.Unchecked`
- `ScriptEventBuilder.setCanSendPackets`

Both API lists were checked against [RuneLite's wiki](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features#sensitive-apis) on 2026-12-26. Avoiding restricted APIs does not guarantee [automated approval](https://github.com/runelite/runelite/wiki/Plugin-Hub-Review#reviewers).

## Boss & Combat Restrictions

Applies to all bosses, Raids sub-bosses, Slayer bosses, Demi-bosses, and wave-based minigames (Fight Caves, Inferno, etc.):

- No next-attack prediction (timing or attack style)
- No projectile target/landing indicators
- No prayer switching indicators
- No attack counters
- No automatic indicators showing where to stand or not stand (manual tile marking is allowed)
- No additional visual or audio indicators of a boss mechanic, unless it is a manually triggered external helper
- No advance warning of future hazards (highlighting currently active hazards is OK)
- No "flinch" timing helpers
- No combat prayer recommendations
- No NPC focus identification (which player the NPC is targeting)
- No content simulation (e.g. boss fight simulators)

New high-end PvM boss plugins are not accepted as a blanket policy.

## PvP Restrictions

- No removing or deprioritising attack/cast options in PvP
- No opponent freeze duration indicators
- No PvP clan opponent identification
- No PvP loot drop previews
- No identifying an opponent's opponent
- No PvP target scouting information
- No player group summaries (attackable counts, prayer usage, etc.)
- No level-based PvP player indicators (highlighting attackable players or those within level range)
- No spell targeting simplification (removing menu options to make targeting easier)

## Menu Restrictions

- No adding new menu entries that cause actions to be sent to the server
- No conditional menu entry removal based on NPC type, friend status, etc. (can be overpowered)

## Interface Restrictions

- No unhiding hidden interface components (special attack bar, minimap)
- No moving or resizing click zones for 3D components
- No moving or resizing click zones for combat options, inventory, equipment, or spellbook
- No resizing prayer book click zones
- No resizing spellbook components
- No removing inventory pane background or making it click-through
- No detached camera world interaction (interacting with the game world from a camera position that isn't the player's)
- No manipulating the client window (minimising it, changing which window has focus)
- No manipulating core RuneLite UI: other plugins' overlays or info boxes, overlay/interface anchors, or Swing components such as the root frame or sidebar (your plugin's own overlays and panel are fine)
- No modifying other plugins' configs (including RuneLite's built-in plugins, e.g. the Discord plugin)

## Input Restrictions

- No injecting input events, including mouse and keyboard events
- No autotyping — plugins must not programmatically insert text into the chatbox input (includes pasting, shorthand expansion)
- No modifying outgoing chat messages after the user sends them

## Data & Privacy Restrictions

- No exposing significant amounts of player information, or exporting it with excessive frequency (relaxed on 2026-12-02 from a blanket "no exposing player information over HTTP")
- No crowdsourcing data about other players (locations, gear, names, etc.)
- New plugins (since 2026-10-14) must not lock significant functionality behind a paid external service

## Content Restrictions

- No adult or overtly sexual content
- No plugins that use player-provided IDs for their entire functionality (causes moderation issues)
- No significantly altering in-game content or assets
- No standalone content or experiences that don't meaningfully relate to or integrate with in-game activities (out of scope for the Hub)
- No predicting trap activations in Hallowed Sepulchre (removed at Jagex's request)
- No hiscores for PBs or other data not on the official hiscores (easily spoofed)
- No auto-rejoin for parties, no camera yaw/pitch/position presets, no touchscreen/controller plugins, no Twitch/BTTV/FFZ/7TV emote plugins
