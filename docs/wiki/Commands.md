# HawkEye Commands

See also: [Permission Nodes](Permission-Nodes.md)

## Overview
HawkEye commands are primarily run with `/hawk`.

You can also run:
- `/inspect` for inspect mode
- `/rollback <parameters>` for rollback actions

If you run `/hawk` with no arguments, HawkEye defaults to `/hawk help`.

## Quick Index

| Command | Description | Permission node | Player only? | Console usable? |
| --- | --- | --- | --- | --- |
| `/hawk help` | Shows command list you can use; `help <command>` shows detailed usage for one command. | None (`permission() == true`) | No | Yes |
| `/hawk search <parameters>` | Queries logged actions with filters and stores results for paging. | `hawkeye.search` | No | Yes |
| `/hawk page <page>` | Shows a specific page from your most recent search/inspect result set. | `hawkeye.page` | No | Yes |
| `/hawk tpto <id>` | Teleports you to the world/location of a specific log entry ID. | `hawkeye.tpto` | Yes | No |
| `/hawk here [radius] [player]` | Searches here-capable actions around your current location using radius + optional player filter. | `hawkeye.search` | Yes | No |
| `/hawk tool` | Toggles inspect mode; lets you click/place the tool block to query logs at a location. | `hawkeye.tool` | Yes | No |
| `/hawk tool bind <parameters>` | Saves search filters to inspect mode so each inspect uses those filters automatically. | `hawkeye.tool.bind` | Yes | No |
| `/hawk tool reset` | Restores inspect-mode filters to configured defaults. | `hawkeye.tool.bind` | Yes | No |
| `/hawk preview <parameters>` | Runs a local-only rollback preview visible to you before applying globally. | `hawkeye.preview` | Yes | No |
| `/hawk preview apply` | Applies your active preview results to the real world. | `hawkeye.preview` | Yes | No |
| `/hawk preview cancel` | Cancels your active preview and reverts local previewed changes. | `hawkeye.preview` | Yes | No |
| `/hawk rollback <parameters>` | Rolls back matching logged changes globally. | `hawkeye.rollback` | Yes | No |
| `/hawk undo` | Reverses your last rollback/rebuild edit set. | `hawkeye.rollback` | Yes | No |
| `/hawk rebuild <parameters>` | Re-applies matching historical changes in rebuild order. | `hawkeye.rebuild` | Yes | No |
| `/hawk delete <parameters>` | Permanently deletes matching entries from the HawkEye database. | `hawkeye.delete` | No | Yes |
| `/inspect` | Direct inspect command that toggles tool mode for block-based lookups. | `hawkeye.tool` | Yes | No |
| `/rollback <parameters>` | Direct rollback command form for global rollbacks. | `hawkeye.rollback` | Yes | No |

## Parameter Reference

### Search-family parameters (`search`, `rollback`, `rebuild`, `preview`, `delete`, `tool bind`)
- `a:` action filter list (comma-separated), for example `a:block-break,block-place`
- `p:` player filter list (comma-separated)
- `u:` alias of `p:`
- `u:#entity` include non-player entity-style actor, for example `u:#tnt`
- `u:!#entity` exclude non-player entity-style actor, for example `u:!#creeper`
- `w:` world filter list
- `f:` keyword filter list
- `t:` time filter

### Additional parameters
- `search` additionally supports:
  - `l:` location filter (`l:x,y,z` or `l:here`)
  - `r:` radius around location
- `rollback`, `rebuild`, `preview` support:
  - `r:` radius
  - they do not document/use `l:` in command help
- `delete` uses the same parameter format as `search`
- `here` is a specialized command and does not use `a:`

### Time filter examples (`t:`)
- Relative: `t:10h45m10s`
- From date/time: `t:2011-06-02,10:45:10`
- Between date/times: `t:2011-06-02,10:45:10,2011-07-04,18:15:00`

## Detailed Command Reference

### `/hawk help`
- Syntax: `/hawk help [command]`
- Description: Displays available HawkEye commands based on your permissions; when a command name is provided, it shows that command’s usage and detailed help text.
- Required permission: None (`permission() == true`).
- Example:
  - `/hawk help`
  - `/hawk help rollback`
- Notes:
  - Works from player and console.

### `/hawk search <parameters>`
- Syntax: `/hawk search <parameters>`
- Description: Parses your filters (`a/p/u/w/l/r/f/t`) and runs a database search in descending time order, then saves those results as your current pageable result set.
- Required permission: `hawkeye.search`
- Example:
  - `/hawk search u:Player789 r:20 t:1h`
  - `/hawk search a:container-transaction u:#tnt t:1d`
- Notes:
  - Supports `a: p/u: w: l: r: f: t:`.
  - Per-action nodes (`hawkeye.search.<action>`) are validated when `a:` is parsed.

### `/hawk page <page>`
- Syntax: `/hawk page <page>`
- Description: Reads your most recent saved result set and prints that page of entries (5 entries per page) in the formatted in-game log view.
- Required permission: `hawkeye.page`
- Example:
  - `/hawk page 2`
- Notes:
  - Works from player and console.

### `/hawk tpto <id>`
- Syntax: `/hawk tpto <id>`
- Description: Looks up the specified entry ID, validates that the world exists, and teleports you to that exact logged coordinate.
- Required permission: `hawkeye.tpto`
- Example:
  - `/hawk tpto 12345`
- Notes:
  - Player-only command.

### `/hawk here [radius] [player]`
- Syntax: `/hawk here [radius] [player]`
- Description: Builds a location-centered search around your player position using the provided radius (or default radius) and optional player filter, limited to here-capable actions.
- Required permission: `hawkeye.search`
- Example:
  - `/hawk here`
  - `/hawk here 30 Player789`
- Notes:
  - Player-only command.
  - Does not take `a:`.
  - Uses the command's predefined here-capable action set.

### `/hawk tool`
- Syntax: `/hawk tool`
- Description: Enables/disables inspect mode; when enabled, HawkEye can provide location-specific history when you left-click a block or place the configured tool block.
- Required permission: `hawkeye.tool`
- Example:
  - `/hawk tool`
- Notes:
  - Player-only command.

### `/hawk tool bind <parameters>`
- Syntax: `/hawk tool bind <parameters>`
- Description: Validates and stores search parameters for inspect mode so future inspect clicks use those filters automatically instead of default action filters.
- Required permission: `hawkeye.tool.bind`
- Example:
  - `/hawk tool bind a:block-place,block-break t:1d`
  - `/hawk tool bind u:#tnt t:30m`
- Notes:
  - Player-only command.
  - Validates parameters using `SearchParser` at bind time.
  - Bound parameters are reused by tool searches until changed/reset.

### `/hawk tool reset`
- Syntax: `/hawk tool reset`
- Description: Clears custom inspect bindings and restores inspect filters from `general.default-tool-command`.
- Required permission: `hawkeye.tool.bind`
- Example:
  - `/hawk tool reset`
- Notes:
  - Player-only command.

### `/hawk preview <parameters>`
- Syntax: `/hawk preview <parameters>`
- Description: Finds rollback-capable matching entries and applies them as a local preview visible only to you, without changing the world for other players.
- Required permission: `hawkeye.preview`
- Example:
  - `/hawk preview u:Player789 r:20 t:30m`
  - `/hawk preview a:explosion,block-burn u:#tnt t:2h`
- Notes:
  - Player-only command.
  - Supports `a: p/u: w: r: f: t:`.
  - Can be finalized with `/hawk preview apply` or reverted with `/hawk preview cancel`.

### `/hawk preview apply`
- Syntax: `/hawk preview apply`
- Description: Takes your current preview result set and executes it as a global rollback against the world.
- Required permission: `hawkeye.preview`
- Example:
  - `/hawk preview apply`
- Notes:
  - Player-only command.

### `/hawk preview cancel`
- Syntax: `/hawk preview cancel`
- Description: Cancels your active preview by undoing the local preview edits that were shown only to you.
- Required permission: `hawkeye.preview`
- Example:
  - `/hawk preview cancel`
- Notes:
  - Player-only command.

### `/hawk rollback <parameters>`
- Syntax: `/hawk rollback <parameters>`
- Description: Finds rollback-capable matching entries and executes a global rollback task that edits the real world state.
- Required permission: `hawkeye.rollback`
- Example:
  - `/hawk rollback u:Player789 r:30 t:2h`
  - `/hawk rollback a:explosion u:#tnt t:1d`
- Notes:
  - Player-only command.
  - Supports `a: p/u: w: r: f: t:`.

### `/hawk undo`
- Syntax: `/hawk undo`
- Description: Replays stored undo state from your previous rollback/rebuild operation to reverse those edits.
- Required permission: `hawkeye.rollback`
- Example:
  - `/hawk undo`
- Notes:
  - Player-only command.

### `/hawk rebuild <parameters>`
- Syntax: `/hawk rebuild <parameters>`
- Description: Finds rollback-capable matching entries and reapplies them (rebuild) in ascending order to restore prior changes.
- Required permission: `hawkeye.rebuild`
- Example:
  - `/hawk rebuild u:Player789 r:20 t:1h`
  - `/hawk rebuild a:tree-grow,mushroom-grow t:12h`
- Notes:
  - Player-only command.
  - Supports `a: p/u: w: r: f: t:`.

### `/hawk delete <parameters>`
- Syntax: `/hawk delete <parameters>`
- Description: Runs a filtered delete query that permanently removes matching HawkEye records from the database.
- Required permission: `hawkeye.delete`
- Example:
  - `/hawk delete a:chat t:7d`
  - `/hawk delete u:Player789 a:block-place t:30d`
- Notes:
  - Works from player and console.
  - Uses same parameter style as `search`.

### `/inspect`
- Syntax: `/inspect`
- Description: Starts/stops inspect mode directly, equivalent behavior to using the tool toggle command flow.
- Required permission: `hawkeye.tool`
- Example:
  - `/inspect`
- Notes:
  - Player-only command.
  - After inspecting a block, use `/hawk page <number>` to cycle through that inspect result list.

### `/rollback <parameters>`
- Syntax: `/rollback <parameters>`
- Description: Runs the same rollback workflow as `/hawk rollback`, using the shorter direct command form.
- Required permission: `hawkeye.rollback`
- Example:
  - `/rollback u:Player789 r:20 t:1h`
- Notes:
  - Player-only command.
  - This is the short direct command form of `/hawk rollback`.

## Inactive Compatibility Note
`/hawk werollback` exists as a stub class in source, but it is not registered in `HawkEye.registerCommands()` and is unsupported on this server build.

## Source of Truth
- `src/main/resources/plugin.yml`
- `src/main/java/uk/co/oliwali/HawkEye/HawkEye.java`
- `src/main/java/uk/co/oliwali/HawkEye/commands/*.java`
- `src/main/java/uk/co/oliwali/HawkEye/util/Permission.java`
- `src/main/java/uk/co/oliwali/HawkEye/SearchParser.java`
- `src/main/java/uk/co/oliwali/HawkEye/ToolManager.java`
