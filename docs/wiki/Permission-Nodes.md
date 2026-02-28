# HawkEye Permission Nodes

See also: [Commands](https://github.com/MinecraftOldschoolEdition/HawkEye-MCOSE/wiki/Commands)

## Overview
HawkEye permission checks are performed in `Permission.java`, while grouped and child nodes are declared in `plugin.yml`.

Permission behavior notes:
- Node checks are implemented in `uk.co.oliwali.HawkEye.util.Permission`.
- Group/child definitions are declared in `src/main/resources/plugin.yml`.
- OP handling depends on `general.op-permissions` and the active permission handler fallback.

## Core Node Mapping

| Permission node | Purpose | Applies to commands | Notes |
| --- | --- | --- | --- |
| `hawkeye.*` | Aggregate grant of HawkEye command nodes | All active commands that require explicit permissions | Includes children listed under `plugin.yml` (`search`, `tpto`, `rollback`, `tool`, `tool.bind`, `notify`, `preview`, `page`, `rebuild`, `delete`, `search.*`). |
| `hawkeye.tool.*` | Aggregate tool permissions | `/hawk tool`, `/inspect`, `/hawk tool bind`, `/hawk tool reset` | Declared as grouped node with children `hawkeye.tool` and `hawkeye.tool.bind`. |
| `hawkeye.search.*` | Aggregate action-specific search permissions | Search-family commands when `a:` is used | Covers all `hawkeye.search.<action>` children in `plugin.yml`. |
| `hawkeye.search` | Base permission to run search commands | `/hawk search`, `/hawk here` | Action-level checks may additionally apply if `a:` is specified. |
| `hawkeye.tpto` | Teleport to entry location | `/hawk tpto` | Player-only command. |
| `hawkeye.rollback` | Rollback access | `/hawk rollback`, `/rollback`, `/hawk undo` | `undo` reuses rollback permission. |
| `hawkeye.tool` | Use inspect tool | `/hawk tool`, `/inspect` | Player-only command path. |
| `hawkeye.tool.bind` | Manage bound tool parameters | `/hawk tool bind`, `/hawk tool reset` | Player-only command path. |
| `hawkeye.preview` | Preview rollback controls | `/hawk preview`, `/hawk preview apply`, `/hawk preview cancel` | Player-only command path. |
| `hawkeye.page` | View paged search results | `/hawk page` | Works for player and console. |
| `hawkeye.rebuild` | Rebuild entries | `/hawk rebuild` | Player-only command. |
| `hawkeye.delete` | Delete entries from DB | `/hawk delete` | Works for player and console. |
| `hawkeye.notify` | Notification node | No active command currently mapped | Declared and checked in permission utility, but not wired to a public command in this codebase. |

## Exhaustive `hawkeye.search.<action>` Nodes

Applies to commands (for every action node below):
- `/hawk search`
- `/hawk rollback`
- `/rollback`
- `/hawk rebuild`
- `/hawk preview`
- `/hawk delete`
- `/hawk tool bind` (when binding includes `a:`)

| Permission node | Action key | Applies to commands |
| --- | --- | --- |
| `hawkeye.search.block-break` | `block-break` | Search-family commands listed above |
| `hawkeye.search.block-place` | `block-place` | Search-family commands listed above |
| `hawkeye.search.sign-place` | `sign-place` | Search-family commands listed above |
| `hawkeye.search.chat` | `chat` | Search-family commands listed above |
| `hawkeye.search.command` | `command` | Search-family commands listed above |
| `hawkeye.search.join` | `join` | Search-family commands listed above |
| `hawkeye.search.quit` | `quit` | Search-family commands listed above |
| `hawkeye.search.teleport` | `teleport` | Search-family commands listed above |
| `hawkeye.search.lava-bucket` | `lava-bucket` | Search-family commands listed above |
| `hawkeye.search.water-bucket` | `water-bucket` | Search-family commands listed above |
| `hawkeye.search.open-container` | `open-container` | Search-family commands listed above |
| `hawkeye.search.door-interact` | `door-interact` | Search-family commands listed above |
| `hawkeye.search.pvp-death` | `pvp-death` | Search-family commands listed above |
| `hawkeye.search.flint-steel` | `flint-steel` | Search-family commands listed above |
| `hawkeye.search.lever` | `lever` | Search-family commands listed above |
| `hawkeye.search.button` | `button` | Search-family commands listed above |
| `hawkeye.search.other` | `other` | Search-family commands listed above |
| `hawkeye.search.explosion` | `explosion` | Search-family commands listed above |
| `hawkeye.search.block-burn` | `block-burn` | Search-family commands listed above |
| `hawkeye.search.block-form` | `block-form` | Search-family commands listed above |
| `hawkeye.search.leaf-decay` | `leaf-decay` | Search-family commands listed above |
| `hawkeye.search.mob-death` | `mob-death` | Search-family commands listed above |
| `hawkeye.search.other-death` | `other-death` | Search-family commands listed above |
| `hawkeye.search.item-drop` | `item-drop` | Search-family commands listed above |
| `hawkeye.search.item-pickup` | `item-pickup` | Search-family commands listed above |
| `hawkeye.search.block-fade` | `block-fade` | Search-family commands listed above |
| `hawkeye.search.water-flow` | `water-flow` | Search-family commands listed above |
| `hawkeye.search.lava-flow` | `lava-flow` | Search-family commands listed above |
| `hawkeye.search.container-transaction` | `container-transaction` | Search-family commands listed above |
| `hawkeye.search.sign-break` | `sign-break` | Search-family commands listed above |
| `hawkeye.search.painting-break` | `painting-break` | Search-family commands listed above |
| `hawkeye.search.painting-place` | `painting-place` | Search-family commands listed above |
| `hawkeye.search.enderman-pickup` | `enderman-pickup` | Search-family commands listed above |
| `hawkeye.search.enderman-place` | `enderman-place` | Search-family commands listed above |
| `hawkeye.search.tree-grow` | `tree-grow` | Search-family commands listed above |
| `hawkeye.search.mushroom-grow` | `mushroom-grow` | Search-family commands listed above |
| `hawkeye.search.entity-kill` | `entity-kill` | Search-family commands listed above |

## Important Note on Action Nodes
`hawkeye.search.<action>` checks are only evaluated when an explicit `a:` action filter is parsed (for example `a:block-break,explosion`).

## Source of Truth
- `src/main/resources/plugin.yml`
- `src/main/java/uk/co/oliwali/HawkEye/HawkEye.java`
- `src/main/java/uk/co/oliwali/HawkEye/commands/*.java`
- `src/main/java/uk/co/oliwali/HawkEye/util/Permission.java`
- `src/main/java/uk/co/oliwali/HawkEye/SearchParser.java`
- `src/main/java/uk/co/oliwali/HawkEye/ToolManager.java`
