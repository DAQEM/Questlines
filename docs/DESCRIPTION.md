# Questlines

**The quest mod you can build completely in-game, and still read, edit, and version-control as clean YAML files.**

![Questlines Quest Book Overview](images/quest_book_overview.png)

Questlines is built for both sides of Minecraft: players who want a clean, responsive quest book that actually helps them figure out what to do next, and packmakers who are tired of giant hex-ID files they can never open in a text editor or review in Git.

Build your entire quest book visually inside Minecraft by dragging nodes around, linking arrows, and picking items from grids. When you hit **Publish**, Questlines writes tiny, human-readable YAML files (one file per quest, path-based IDs, your comments kept intact) and saves an automatic backup.

---

## Why Players Love It

### Never Wonder "What Do I Do Next?"

Open the book and land on the **What's next** dashboard. Ready-to-claim quests sit right at the top with one-click Claim buttons, followed by quests you are almost done with and whatever just unlocked. No more clicking through 15 chapters hunting for a blinking dot.

![What's Next Dashboard](images/whats_next_home.png)

### Clean Quest Pages, Zero Guesswork

Clicking a quest slides open a detail panel right beside the map so you never lose your place.

- **Rich Markdown descriptions** with multiple pages, inline `{item:...}` tooltips, and clickable `[[quest links]]` that jump straight to related quests
- **Live progress bars** for every objective, plus **Choice Rewards**, weighted reward tables with drop-chance previews, and **Unlocks** chips
- **Reward Inbox:** If your inventory is full (or you were offline when your team finished a quest), rewards wait safely in your inbox instead of spilling on the floor or disappearing
- **Quick navigation:** Free pan and cursor zoom, minimap (`M`), live search (`/`), state filter chips, a grouped **List View** (`L`), Fit to screen (`F`), Next Available (`N`), back/forward history, waypoint copy buttons, and clickable chat sharing

![Quest Detail Panel](images/quest_detail_panel.png)

### Animated Reward Crates

Turn any reward table into a physical **Reward Crate** with custom names, colors, glint, and a spinning opening reel. Tables can even opt in to dropping crates from mobs (with entity filters and tags so bosses or specific mobs stay balanced).

![Opening a Reward Crate](images/reward_crate.png)

### 4 Built-in Themes & Real Accessibility

Switch themes anytime with `T`: **Parchment** (default), **Dark**, **Classic**, or **High Contrast**. Modpacks can ship custom resource-pack themes and per-questline backgrounds too.

- Full keyboard navigation on the quest graph (arrow keys follow quest links, `Tab` moves between controls, `Enter` opens)
- Vanilla narrator support for quests, objectives, rewards, and menus
- Every quest state has its own icon and shape cue, never relying on color alone
- Independent text scaling (`0.5x` to `2.0x`) and fully rebindable shortcuts

![Built-in Themes: Parchment, Dark, Classic, and High Contrast](images/themes_showcase.png)

---

## Built for Multiplayer, Teams & Live Servers

Most quest mods only think about singleplayer or basic shared teams. In Questlines, **every quest chooses its own scope**:

| Scope         | What it does                   | Great for                               |
| :------------ | :----------------------------- | :-------------------------------------- |
| 👤 **Player** | Tracked per player             | Storylines, tutorials, personal dailies |
| 👥 **Team**   | Shared across a party or team  | Classic co-op modpack progression       |
| 🌐 **Server** | Everyone online works together | Community events, server-wide goals     |

![Server-Wide Community Goal](images/server_community_goal.png)

- **Built-in Parties out of the box** (`/questlines party`) with an in-book Party screen, configurable join/leave merge policies, and merge previews before you confirm. Also supports vanilla scoreboard teams and **Open Parties and Claims**.
- **Contributor leaderboards & smart reward scopes:** Give a reward to every member, only players who actually contributed, only the first to claim, or the **top N contributors**.
- **Repeating & Timed Events:** Set quests to repeat `daily`, `weekly`, on a cooldown (`2h`), or on a **cron schedule**. Add countdown timers (`time_limit`), real-world event windows (`available_from` / `available_until`), or fail conditions (`fail_on: death`, `logout`, or any Arc action).
- **Server-enforced secrets:** Hidden and `secret` quests are stripped on the server and never sent over the network until a player unlocks them.

---

## World Blocks & Pinned HUD

Bring quests out of the menu and straight into your spawn hub or factory floor. Every block is optional and can be toggled off individually in `questlines-server.yaml` if you want a book-only pack.

![World Blocks and Tracked Quests HUD](images/world_blocks_hud.png)

- 📌 **Tracked Quests HUD:** Pin any quest or let Auto-Track follow what you are working on. Move, re-anchor (all 9 corners/edges), scale, and adjust opacity live in the drag-and-snap **HUD Editor** (`/questlines hud`).
- 📋 **Quest Board:** Display a questline or your server's daily quests right on a wall. Right-clicking opens the book straight to it.
- 🖥️ **Quest Display:** Resizable in-world progress panel (up to 4x4 blocks) showing live objectives for a quest.
- 📥 **Submission Station:** Automates `submit_item` and `submit_fluid` quests with hoppers and item/fluid pipes, only pulling what the bound player or team still needs.
- 🚧 **Quest Barrier:** Solid wall that only lets players walk through after completing a quest or earning a stage.
- 🔴 **Quest Detector:** Emits a redstone signal once a quest is completed, or flips to Trigger mode so a redstone pulse completes a custom objective.

---

## A Packmaker's Dream: In-Game Editor + Clean Files

Hit **Edit** in the book (or run `/questlines edit`) to build everything live in-game, then publish straight to `config/questlines/book/`.

![In-Game Quest Editor](images/in_game_editor.png)

### What You Can Do In-Game

- **Direct graph editing:** Double-click to create quests, drag to move on a snapping grid, `Ctrl`-drag to link arrows, `Alt`-drag to duplicate, multi-select, copy/paste, and full **Undo / Redo** (`Ctrl+Z` / `Ctrl+Y`).
- **Live Inspector:** Every quest, objective, reward, and ArcLib action gets real controls (searchable item, block, entity, effect, and quest pickers, "Use held item" and "Use what you look at" shortcuts, and a live "Players see" preview).
- **Multiplayer live co-editing:** Multiple pack devs can edit the same draft at the same time, seeing each other's colored selection outlines with automatic per-quest locks.
- **Playtest Mode:** Click **Playtest** to test your questline as a real player on a sandboxed copy of your progress, complete with objective sliders and quick Unlock/Complete/Reset controls. Real progress is never touched and rewards are skipped.
- **Bulk Generate (`Ctrl+G`):** Generate a full row or grid of quests in seconds from an item/block tag, recipe outputs, or the chest you are looking at (with optional auto-chaining and one-step undo).
- **Templates (`Ctrl+T`), Find & Replace (`Ctrl+F`), and Stats Overlay (`Ctrl+I`):** Save reusable quest patterns, replace text or items across the whole book in one step, and view real server completion rates and median finish times right on the map to spot where players get stuck.
- **Safe Publishing:** Everything stays in a server-side draft until you hit **Publish** (`Ctrl+S`). Publishing validates every quest, flags problems (cycles, unreachable quests, missing items) with exact file/line numbers, writes clean files, and keeps a timestamped backup (`/questlines backup restore`).
- **Lock it down for releases:** Set `editor.enabled: false` in `questlines-server.yaml` to hide the editor and playtest tools for everyone in a shipped modpack.

### Clean Files You Actually Want to Open

No random hex strings. No 10,000-line chapter blobs. One tiny YAML or JSON file per quest:

```yaml
# frontier:overworld/iron_forging
title: Iron & Fire
subtitle: Time to forge real gear
icon: minecraft:iron_pickaxe
position: [9, 1]
requires:
  - frontier:overworld/stone_tools
objectives:
  - id: iron_ore
    type: break_block
    block: "#minecraft:iron_ores"
    count: 16
    anti_exploit: true
  - id: iron_pick
    type: craft
    item: minecraft:iron_pickaxe
rewards:
  - type: crate
    table: frontier:adventurer_crate
    count: 1
  - type: xp
    amount: 120
```

- **Datapacks & Patching:** Ship books in mods, datapacks, or global packs, and patch or disable single quests from `config/questlines/book/`.
- **IDE Autocomplete:** Run `/questlines export schema` for a full JSON Schema (including every ArcLib action, condition, and reward) in VS Code or IntelliJ, or `/questlines export docs` for a Markdown reference.
- **Server-Synced Translations:** Drop lang files inside your quest book and the server syncs them to clients automatically, with no resource pack required (`/questlines export lang` extracts every key for you).
- **Git Friendly:** External file edits reload straight into your open editor draft, with a built-in conflict resolver if someone edited the same quest on disk.

---

## Switching from FTB Quests?

Bring your existing book over in one command:

```text
/questlines import ftbquests --dry-run
/questlines import ftbquests
```

Questlines converts modern SNBT chapters, quests, dependencies, tasks (including fluids!), rewards, reward tables, loot crates, mob drops, shapes, positions, and translations into clean Questlines files with readable IDs, writes a report of anything approximated, and can even import **player progress** for live servers.

---

## 30+ Objectives, ArcLib Power & Mod Integrations

Out of the box you get 30+ friendly objective presets (`break_block`, `place_block`, `harvest_crop`, `kill`, `tame`, `breed`, `craft`, `smelt`, `brew`, `enchant`, `trade`, `fish`, `travel`, `have_item`, `submit_item`, `submit_fluid`, `submit_xp`, `in_biome`, `in_structure`, `in_area`, `stat`, `stage`, `checkmark`, and more) plus:

- **`anti_exploit: true`** to ignore player-placed blocks
- **Data component & enchantment matching** on items
- **Built-in Stages** (player, team, or server-wide) with no extra mod needed
- **Full ArcLib integration:** Use any ArcLib action, condition, or reward directly in quests, plus Questlines adds `questlines:quest_completed`, `questlines:quest_active`, `questlines:has_stage`, `questlines:questline_progress`, `questlines:on_quest_complete`, and `questlines:unlock_quest` for other mods to hook into.

### Optional Integrations (Auto-Detected)

- 🔎 **JEI & REI:** Click (or press `R` on) any objective or reward item to view recipes, browse the built-in **Quest Rewards** category, and drag items from the viewer straight into editor fields.
- 🔒 **ItemRestrictions:** Show which quest unlocks a restricted item right in its tooltip (with click-to-open!) and display an **Unlocks Items** grid inside the quest detail panel.
- ⚒️ **Jobs+:** Gate quests behind job levels, hand out job XP/coins/multipliers as rewards, and get job/powerup autocomplete in the editor.
- 🛡️ **Open Parties and Claims:** Hooks in automatically as a team provider for shared team quests.
- 💬 **Text Placeholder API:** Drop quest counts, completion percentages, and tracked quest progress into scoreboards, tab lists, and chat.
- 🔑 **Permission Mods:** Full permission nodes (`questlines.editor`, `questlines.admin.view`, `questlines.barrier.bypass`, `questlines.command.*`, `questlines.party.*`) on both Fabric and NeoForge.

---

## Requirements

Questlines runs on **Fabric** and **NeoForge** for **Minecraft 26.4** (Java 25) and requires:

- **Knot**
- **UILib**
- **YamlConfig**
- **ArcLib**
- _(Fabric only)_ **Fabric API**

---

## Links & Support

- 💻 **Source Code & Issues:** [GitHub (DAQEM/Questlines)](https://github.com/DAQEM/Questlines)
- 🌐 **Website:** [daqem.com](https://daqem.com)
- 📄 **License:** Apache-2.0
