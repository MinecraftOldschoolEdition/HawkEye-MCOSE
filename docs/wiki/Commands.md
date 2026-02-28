# HawkEye Commands

See also: [Permission Nodes](Permission-Nodes.md)

## Overview
HawkEye commands are routed through the primary root command `/hawk`.

Root aliases:
- `/hawkeye`
- `/he`
- `/hk`
- `/ha`

Extra top-level command aliases:
- `/inspect` -> alias of `/hawk tool`
- `/rollback <parameters>` -> alias of `/hawk rollback <parameters>`

If you run `/hawk` with no arguments, HawkEye defaults to `/hawk help`.

## Quick Index

| Command | Alias | Description | Permission node | Player only? | Console usable? |
| --- | --- | --- | --- | --- | --- |
| `/hawk help` | Root aliases apply | Lists HawkEye commands/help | None (`permission() == true`) | No | Yes |
| `/hawk search <parameters>` | Root aliases apply | Search HawkEye database | `hawkeye.search` | No | Yes |
| `/hawk page <page>` | Root aliases apply | Show a page from latest search | `hawkeye.page` | No | Yes |
| `/hawk tpto <id>` | Root aliases apply | Teleport to a result location | `hawkeye.tpto` | Yes | No |
| `/hawk here [radius] [player]` | Root aliases apply | Search around your location | `hawkeye.search` | Yes | No |
| `/hawk tool` | Root aliases apply | Toggle inspect tool | `hawkeye.tool` | Yes | No |
| `/hawk tool bind <parameters>` | Root aliases apply | Bind search parameters to tool | `hawkeye.tool.bind` | Yes | No |
| `/hawk tool reset` | Root aliases apply | Reset bound tool parameters | `hawkeye.tool.bind` | Yes | No |
| `/hawk preview <parameters>` | Root aliases apply | Preview a rollback (local only) | `hawkeye.preview` | Yes | No |
| `/hawk preview apply` | Root aliases apply | Apply previewed rollback globally | `hawkeye.preview` | Yes | No |
| `/hawk preview cancel` | Root aliases apply | Cancel preview and undo local changes | `hawkeye.preview` | Yes | No |
| `/hawk rollback <parameters>` | Root aliases apply | Roll back changes globally | `hawkeye.rollback` | Yes | No |
| `/hawk undo` | Root aliases apply | Undo your previous rollback | `hawkeye.rollback` | Yes | No |
| `/hawk rebuild <parameters>` | Root aliases apply | Re-apply (rebuild) changes | `hawkeye.rebuild` | Yes | No |
| `/hawk delete <parameters>` | Root aliases apply | Delete matching database entries | `hawkeye.delete` | No | Yes |
| `/inspect` | Top-level alias | Alias for `/hawk tool` | `hawkeye.tool` | Yes | No |
| `/rollback <parameters>` | Top-level alias | Alias for `/hawk rollback <parameters>` | `hawkeye.rollback` | Yes | No |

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
- Description: Lists all HawkEye commands, or help for one command.
- Required permission: None (`permission() == true`).
- Example:
  - `/hawk help`
  - `/hawk help rollback`
- Notes:
  - Works from player and console.

### `/hawk search <parameters>`
- Syntax: `/hawk search <parameters>`
- Description: Searches the HawkEye database.
- Required permission: `hawkeye.search`
- Example:
  - `/hawk search u:Player789 r:20 t:1h`
  - `/hawk search a:container-transaction u:#tnt t:1d`
- Notes:
  - Supports `a: p/u: w: l: r: f: t:`.
  - Per-action nodes (`hawkeye.search.<action>`) are validated when `a:` is parsed.

### `/hawk page <page>`
- Syntax: `/hawk page <page>`
- Description: Displays a page from your latest search results.
- Required permission: `hawkeye.page`
- Example:
  - `/hawk page 2`
- Notes:
  - Works from player and console.

### `/hawk tpto <id>`
- Syntax: `/hawk tpto <id>`
- Description: Teleports you to the location of a data entry.
- Required permission: `hawkeye.tpto`
- Example:
  - `/hawk tpto 12345`
- Notes:
  - Player-only command.

### `/hawk here [radius] [player]`
- Syntax: `/hawk here [radius] [player]`
- Description: Searches recent "here-capable" actions around your location.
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
- Description: Enables/disables HawkEye inspect tool.
- Required permission: `hawkeye.tool`
- Example:
  - `/hawk tool`
- Notes:
  - Player-only command.

### `/hawk tool bind <parameters>`
- Syntax: `/hawk tool bind <parameters>`
- Description: Binds search parameters to the inspect tool.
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
- Description: Resets tool parameters to configured defaults.
- Required permission: `hawkeye.tool.bind`
- Example:
  - `/hawk tool reset`
- Notes:
  - Player-only command.

### `/hawk preview <parameters>`
- Syntax: `/hawk preview <parameters>`
- Description: Previews rollback changes to the executing player only.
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
- Description: Applies the currently previewed rollback globally.
- Required permission: `hawkeye.preview`
- Example:
  - `/hawk preview apply`
- Notes:
  - Player-only command.

### `/hawk preview cancel`
- Syntax: `/hawk preview cancel`
- Description: Cancels preview rollback and undoes local preview changes.
- Required permission: `hawkeye.preview`
- Example:
  - `/hawk preview cancel`
- Notes:
  - Player-only command.

### `/hawk rollback <parameters>`
- Syntax: `/hawk rollback <parameters>`
- Description: Rolls back matching changes globally.
- Required permission: `hawkeye.rollback`
- Example:
  - `/hawk rollback u:Player789 r:30 t:2h`
  - `/hawk rollback a:explosion u:#tnt t:1d`
- Notes:
  - Player-only command.
  - Supports `a: p/u: w: r: f: t:`.

### `/hawk undo`
- Syntax: `/hawk undo`
- Description: Reverses your previous rollback.
- Required permission: `hawkeye.rollback`
- Example:
  - `/hawk undo`
- Notes:
  - Player-only command.

### `/hawk rebuild <parameters>`
- Syntax: `/hawk rebuild <parameters>`
- Description: Re-applies matching changes (inverse of rollback direction).
- Required permission: `hawkeye.rebuild`
- Example:
  - `/hawk rebuild u:Player789 r:20 t:1h`
  - `/hawk rebuild a:tree-grow,mushroom-grow t:12h`
- Notes:
  - Player-only command.
  - Supports `a: p/u: w: r: f: t:`.

### `/hawk delete <parameters>`
- Syntax: `/hawk delete <parameters>`
- Description: Permanently removes matching entries from the HawkEye database.
- Required permission: `hawkeye.delete`
- Example:
  - `/hawk delete a:chat t:7d`
  - `/hawk delete u:Player789 a:block-place t:30d`
- Notes:
  - Works from player and console.
  - Uses same parameter style as `search`.

### `/inspect`
- Syntax: `/inspect`
- Description: Top-level alias that dispatches directly to `/hawk tool`.
- Required permission: `hawkeye.tool`
- Example:
  - `/inspect`
- Notes:
  - Player-only command.
  - After inspecting a block, use `/hawk page <number>` to cycle through that inspect result list.

### `/rollback <parameters>`
- Syntax: `/rollback <parameters>`
- Description: Top-level alias that dispatches directly to `/hawk rollback <parameters>`.
- Required permission: `hawkeye.rollback`
- Example:
  - `/rollback u:Player789 r:20 t:1h`
- Notes:
  - Player-only command.
  - This is direct command routing via plugin command handling, not a chat alias/rewriter.

## Inactive Compatibility Note
`/hawk werollback` exists as a stub class in source, but it is not registered in `HawkEye.registerCommands()` and is unsupported on this server build.

## Source of Truth
- `src/main/resources/plugin.yml`
- `src/main/java/uk/co/oliwali/HawkEye/HawkEye.java`
- `src/main/java/uk/co/oliwali/HawkEye/commands/*.java`
- `src/main/java/uk/co/oliwali/HawkEye/util/Permission.java`
- `src/main/java/uk/co/oliwali/HawkEye/SearchParser.java`
- `src/main/java/uk/co/oliwali/HawkEye/ToolManager.java`
