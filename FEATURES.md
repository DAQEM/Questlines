# Questlines 2

Minecraft 26.4, Fabric and NeoForge, Java 25. Built on Knot, UILib, ArcLib and YamlConfig.

This started as the design doc for the rewrite. A good chunk of it is built by now (see `changelog.md` for what's actually in), and the rest is still the plan. Some details below will drift from the code; when they disagree, the code wins.

---

## 1. Why

The short version: the in-game editor and the files on disk should be the same thing.

People like FTB Quests because you never have to open a file. The flip side is that you can't really open them even if you want to. Ids are random hex, each chapter is one huge file, translations use their own format, and there's no way to ship quests in a datapack or a mod. I want to keep the first part and fix the second.

Who it's for:

- **Players** should always know what to do next, see it on the HUD, and never have to click a "submit" button for no reason.
- **Packmakers** should be able to build everything by dragging stuff around in-game and end up with small, readable files they can also edit by hand, generate, or review in a PR.
- **Mod and server devs** get a proper API and events, datapack support, and progress per player, team or server. That last one opens up things FTB Quests can't do, like daily quests, server-wide goals and timed events.

### FTB Quests parity checklist

If you're coming from FTB Quests, everything you used there should have an equivalent here:

| FTB Quests feature                                                                                | Questlines 2                                                                                    |
| ------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------- |
| Chapter groups, chapters                                                                          | Categories, questlines (2)                                                                      |
| Dependencies: all / one / N of, started or completed                                              | Requirement modes (3.1)                                                                         |
| Mutually exclusive branches                                                                       | Exclusive groups (3.1)                                                                          |
| Quest links, chapter images                                                                       | Quest links (3.1), decorations (2)                                                              |
| Optional, repeatable, sequential tasks, flexible progression                                      | Quest properties (3.2), `progress_before_unlock` (3.1)                                          |
| Visibility options, invisible quests                                                              | Visibility properties, server-enforced `secret` (3.2)                                           |
| 15 task types including item, fluid, XP, stat, observation, checkmark, custom                     | Event and state objectives (3.3)                                                                |
| Item, choice, random, loot, command, XP, stage, toast, custom rewards; reward tables; loot crates | Rewards (3.4), Reward Crate (8)                                                                 |
| Autoclaim modes, claim all, team rewards, reward blocking                                         | Claiming and reward scope (3.4), reward freeze (10)                                             |
| Team progress via FTB Teams                                                                       | Team scope with built-in parties and adapters (5)                                               |
| Pinned quests HUD, search, toasts, key bindings                                                   | Tracker, canvas search, notifications (6)                                                       |
| Theme file                                                                                        | Themes (6.6)                                                                                    |
| In-game editor with undo/redo and live multi-user editing                                         | Editor (7)                                                                                      |
| Task screens, barriers, detector, quest book item                                                 | World integration (8)                                                                           |
| Progress commands, edit mode, locking                                                             | Commands and administration (10)                                                                |
| Emergency items                                                                                   | A `player`-scope repeatable quest with a cooldown and `claim: manual`; no special system needed |
| Recipe viewer hooks, KubeJS, stages                                                               | Integrations (9), stages (6.4)                                                                  |

### Non-goals

- No dependency on FTB Library, FTB Teams or Architectury.
- No custom scripting language. Arc conditions, commands and the Java API cover it, and a KubeJS binding can come later.
- No NPCs or dialogue for now. The API should leave room for another mod to add them though.

---

## 2. Concepts

| Concept             | Meaning                                                                                                                                                                                 |
| ------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Book**            | Everything a server offers. Merged from all loaded sources.                                                                                                                             |
| **Category**        | A named group of questlines in the sidebar (FTB: chapter group).                                                                                                                        |
| **Questline**       | One canvas of quests (FTB: chapter). Keeps the mod's name meaningful.                                                                                                                   |
| **Quest**           | A node on the canvas with objectives, rewards and requirements.                                                                                                                         |
| **Objective**       | One thing to do, with a target count (FTB: task).                                                                                                                                       |
| **Reward**          | One thing to receive.                                                                                                                                                                   |
| **Reward table**    | A reusable weighted list of rewards.                                                                                                                                                    |
| **Decoration**      | Image, text label or frame placed on a canvas, with layer, rotation, tint, optional visibility requirement and optional click action (open quest, open link, show recipe, run command). |
| **Progress holder** | Who owns progress for a quest: a player, a team, or the server.                                                                                                                         |

### Quest states

`hidden` → `locked` → `available` → `active` → `completed` → `claimed`, plus `failed` and `expired` for timed quests, and `excluded` when a mutually exclusive branch was chosen.

`available` and `active` are separate only for quests with `accept: manual`. By default a quest becomes active as soon as it unlocks.

---

## 3. Quest model

### 3.1 Requirements (the dependency graph)

Quests form a directed graph, not a tree. A quest can require any number of quests, whole questlines, or single objectives.

- **Modes:** `all` (default), `any`, `at_least: N`.
- **Requirement state:** "completed" (default) or "started".
- **Exclusive choices:** a quest can declare `exclusive_group: <name>`. Completing or accepting one quest in the group marks the others `excluded`. This is clearer than FTB's `max_completable_dependents`.
- **Conditions:** any Arc condition can gate a quest, evaluated on demand. This covers JobsPlus job levels, scoreboard values, dimension, time of day and any third-party condition without Questlines knowing about them.
- **Cycle detection** runs on load and in the editor. In the editor, a cycle is an error that blocks saving. On load (hand-written or generated files), each cycle is reported as an error and broken predictably: the requirement held by the alphabetically last quest in the cycle is ignored, so the quests can still unlock. The problem names that quest, and no dependency is ever dropped silently.
- Cross-questline requirements draw a portal marker on the node that jumps to the other canvas.
- **Quest links:** a quest can also appear as a linked node in other questlines, with its own position and shape, sharing one progress record.
- **Edges have properties:** hidden, style (straight, elbow, curved) and optional control points, per edge.
- **`progress_before_unlock`:** optionally let objectives count while the quest is still locked, so a player who already mined the stone is not asked to do it again.

### 3.2 Quest properties

| Group      | Properties                                                                                                                                                                                              |
| ---------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Identity   | id (from file path), `aliases` (old ids, so progress survives renames), tags                                                                                                                            |
| Text       | title, subtitle, description (rich text, pages), completion text                                                                                                                                        |
| Look       | icon (item, texture, entity, or auto from first objective), shape, size, position, accent color, node style preset                                                                                      |
| Flow       | requirements, mode, exclusive group, `accept` (auto/manual), `objectives_order` (any/sequential), `optional` (not needed for questline completion)                                                      |
| Scope      | `scope`: `player`, `team` or `server` (see 5)                                                                                                                                                           |
| Visibility | `visibility` (always / when requirements visible / when unlocked / when completed / never), `hide_details_until_unlocked`, `secret` (never sent to clients until visible), `reveal_after_objectives: N` |
| Repeat     | `repeat`: none, `cooldown: 2h`, `daily`, `weekly`, cron-style schedule; `max_completions`                                                                                                               |
| Time       | `time_limit`, `available_from` / `available_until` (real dates, for events), `fail_on` (Arc action, for example "on death")                                                                             |
| Rewards    | reward list, `claim` (manual / auto / auto_silent), `reward_scope` default                                                                                                                              |
| Links      | guide link, recipe-viewer focus, `on_complete` actions (commands, stage changes, unlock toast)                                                                                                          |

Questline-level defaults exist for shape, size, scope, visibility, claim mode and objective order, so a quest file only states what differs. A questline can also name a `focus` quest that the canvas centers on when first opened.

### 3.3 Objectives

Objectives come in two families. Both show a progress bar and auto-generated text and icons.

**Event objectives** count occurrences of an Arc action that passes its conditions. They cost nothing while nothing happens. The quest file embeds the action directly; there is no second file.

Friendly presets cover the common cases and expand to Arc actions internally:

| Preset                                                              | Backed by                                                   |
| ------------------------------------------------------------------- | ----------------------------------------------------------- |
| `break_block`, `place_block`, `interact_block`                      | `arc:on_break_block`, `on_place_block`, `on_interact_block` |
| `harvest_crop`, `plant_crop`, `till_soil`, `strip_log`              | matching Arc actions                                        |
| `kill`, `hurt_entity`, `tame`, `breed`, `interact_entity`, `trade`  | combat and entity actions                                   |
| `craft`, `smelt`, `brew`, `enchant`, `grind`, `use_anvil`           | item and player actions                                     |
| `eat`, `drink`, `use_item`, `throw_item`, `fish`, `pickup_item`     | item and player actions                                     |
| `travel` (walk, sprint, swim, crouch, elytra, ride; distance)       | movement actions                                            |
| `earn_advancement`, `change_dimension`, `add_effect`, `jump`, `die` | player actions                                              |
| `arc`                                                               | any Arc action id with any conditions, for everything else  |

**State objectives** are true or false (or a number) at a point in time. They are re-evaluated only when a relevant trigger fires, never on a blind per-tick loop.

| Type                                                  | Completes when                                                      | Re-check trigger                    |
| ----------------------------------------------------- | ------------------------------------------------------------------- | ----------------------------------- |
| `have_item`                                           | Inventory holds N of an item, tag or component match                | Inventory change                    |
| `submit_item`                                         | N items handed in and consumed (inventory, or a Submission Station) | Player action or automation         |
| `submit_xp`                                           | Levels or points handed in                                          | Player action                       |
| `submit_fluid`                                        | Fluid delivered to a Submission Station                             | Automation                          |
| `have_advancement`                                    | Advancement already earned or newly earned                          | Join, advancement event             |
| `stat`                                                | Vanilla stat reaches a value                                        | Stat change                         |
| `in_dimension`, `in_biome`, `in_structure`, `in_area` | Player is there (ids or tags, box or radius)                        | Section change, dimension change    |
| `observe`                                             | Player looks at a block or entity for a time                        | Client hint, server verifies        |
| `condition`                                           | Any Arc condition list holds                                        | Chosen trigger, default slow bucket |
| `quest`                                               | Another quest is completed N times                                  | Quest completion                    |
| `stage`                                               | A stage is held (see 6.4)                                           | Stage change                        |
| `checkmark`                                           | Player ticks it                                                     | Click                               |
| `custom`                                              | A mod or script reports progress through the API                    | API call                            |

Objective options: `count`, `optional`, `hidden_until_previous`, `title` and `icon` overrides, `only_from_crafting`, `consume`, `anti_exploit` (ignore player-placed blocks, using Arc's placed-block cache), and for team or server scope a `per_member_cap` so one player cannot do everything.

### 3.4 Rewards

- **All Arc rewards** are usable as quest rewards (nearly 40 today: items, effects, commands, heal, recipes, teleport and so on).
- **Native rewards:** `item`, `xp`, `choice` (pick one of several), `random` (weighted table roll), `loot_table` (a vanilla loot table id, which FTB Quests never implemented), `table` (all entries of a reward table), `command`, `stage`, `advancement`, `toast`, `quest_unlock`, `custom`.
- **Integration rewards:** JobsPlus job experience and coins; ItemRestrictions unlock notices.
- **Scope per reward:** each member gets it, or the team gets it once, or the top contributors get it (server-scope quests).
- **Claiming:** manual click, claim-all, or auto-claim. Rewards that cannot fit go to a **reward inbox** and never drop on the floor or vanish. Offline team members find theirs in the inbox at next login.
- **Preview:** players see what a table can roll, with chances, unless the packmaker hides it.
- **Scaling:** amounts can use Arc number providers (for example scale with team size or job level).

---

## 4. File format and storage

### 4.1 Sources

The book is merged from, in increasing priority:

1. `data/<namespace>/questlines/` in mods and datapacks (JSON or YAML).
2. Knot global packs (`config/knot/global_packs/data`).
3. `config/questlines/book/<namespace>/` (YAML). **This is where the in-game editor writes.**

A later source can override or patch a single quest from an earlier one, or disable it. The editor shows where each object comes from. Editing a quest that lives in a jar saves an override into the config folder.

### 4.2 Layout

```
config/questlines/book/mypack/
  book.yaml                       # title, category order, defaults
  questlines/
    getting_started/
      _questline.yaml             # title, icon, category, defaults, decorations
      first_tree.yaml             # quest mypack:getting_started/first_tree
      stone_age.yaml
  reward_tables/
    starter_loot.yaml
  presets/                        # node style presets, quest templates
```

Translations are ordinary resource-pack lang files (`assets/<ns>/lang/en_us.json`). The server sends the quest translations a client needs through Knot's `LANGUAGE_LOAD` hook, so a server-only pack still shows translated text.

### 4.3 Example quest

```yaml
# mypack:getting_started/stone_age
title: Stone Age
icon: minecraft:stone_pickaxe
position: [4, 0]
requires:
  - getting_started/first_tree
description: |
  Wood only gets you so far.

  **Mine some cobblestone** and upgrade your tools. See [[getting_started/smelting]] next.
objectives:
  - type: break_block
    block: minecraft:cobblestone
    count: 16
  - type: craft
    item: minecraft:stone_pickaxe
rewards:
  - type: item
    item: minecraft:torch
    count: 16
  - type: xp
    amount: 50
```

A power-user objective, using Arc directly (condition field names here are illustrative; the real ones are Arc's):

```yaml
objectives:
  - type: arc
    action: arc:on_kill_entity
    count: 10
    conditions:
      - type: arc:entity_type
        entity_type: minecraft:zombie
      - type: arc:time_of_day
        min: 13000
        max: 23000
    title: Slay 10 zombies at night
```

### 4.4 Rules that keep files friendly

- **Ids are paths.** `mypack:getting_started/stone_age`. No generated ids anywhere.
- **One file per quest.** Editing one quest changes one file.
- **Only non-default values are written.** Key order is fixed. Comments written by hand are preserved when the editor saves.
- **Text can be inline or a lang key.** Inline is the default for speed. The editor has "extract to lang file" for packs that want translations. Missing keys fall back to derived keys such as `quest.mypack.getting_started.stone_age.title`.
- **Rich text is a small Markdown subset:** bold, italic, color, headings, lists, links, `[[quest links]]`, inline `{item:…}`, images and page breaks. JSON text components are accepted too.
- **Renames are safe.** Renaming in the editor adds the old id to `aliases` and updates references in other files.
- **Validation is strict and helpful.** Errors name the file, line and field, and are listed in-game for editors. One broken quest never stops the rest from loading. Unknown types keep the quest loaded but disabled, with a visible warning.
- **A JSON Schema is generated from the type definitions** (`/questlines export schema`), giving autocomplete and validation in VS Code and IntelliJ.
- **Hot reload:** `/questlines reload` and an optional file watcher in edit mode. Reloading preserves player progress.

### 4.5 Progress storage

- Stored per progress holder in world data (`<world>/data/questlines/…`), not in player NBT, so team and server scopes work and offline players can be read.
- Saved by quest id with objective counters, timestamps, completion count and claim state.
- Progress for a quest that no longer exists is kept dormant, not deleted, so a temporarily broken pack update loses nothing.
- Writes are atomic and only for dirty holders.

---

## 5. Progress scopes and teams

Each quest decides who owns its progress. Honestly this is the biggest thing FTB Quests is missing.

| Scope    | Use                                                 | Notes                               |
| -------- | --------------------------------------------------- | ----------------------------------- |
| `player` | Personal story, tutorials, daily quests             | Works with no team mod installed    |
| `team`   | Classic modpack progression                         | Contributions tracked per member    |
| `server` | Community goals: "the server mines 1,000,000 stone" | Leaderboard and contributor rewards |

**Team providers.** Questlines defines a small `TeamProvider` interface. Shipped providers:

- Built-in parties: `/questlines party create|invite|join|leave`, with a party screen in the book. Works out of the box.
- Vanilla scoreboard teams.
- Adapters for FTB Teams, Argonauts and Open Parties and Claims, loaded only when present.

**Joining and leaving.** Policy is configurable: merge by highest progress, keep the team's, or keep the player's. Completion counts and cooldowns are merged too (FTB loses them). A join preview shows what will change before the player confirms.

---

## 6. Player experience

Same look as JobsPlus: a hand-drawn parchment book with custom sprites, an accent color per questline and vanilla-friendly fonts. Packs that want something else can theme it (6.6).

### 6.1 The quest book

- **Sidebar:** categories and questlines with icon, progress ring, an "unclaimed reward" dot and a "new" dot. Collapsible, pinnable, searchable.
- **Canvas:** free pan, smooth zoom anchored on the cursor, minimap for large questlines, "fit to screen" and "jump to next available quest" keys. View position is remembered per questline.
- **Nodes:** shape, size, icon, state ring (locked, available, in progress with percentage arc, completed, claimable pulse). Locked quests show _why_ on hover ("Requires: Stone Age").
- **Edges:** orthogonal or curved, colored by state, highlighted on hover in both directions, optional flow animation for the path you are on.
- **Hidden content:** quests can show as "???" placeholders so players know more exists, or not render at all.
- **Search and filter on the canvas:** typing dims non-matching nodes. Filters for state, tag, "has unclaimed rewards" and "rewards item X".
- **List view:** an alternative "quest log" grouped by state for players who dislike graphs, and for accessibility.

### 6.2 Quest detail

A side panel that slides in next to the canvas, so the graph stays visible. It can be expanded to a full page.

- Title, subtitle, rich description with pages, images and inline item icons.
- Objectives as rows: icon, generated or custom text, progress bar, count. Item icons open the recipe viewer. Tag and multi-item objectives cycle their icons.
- Rewards as slots with tooltips, table previews and a claim button.
- "Requires" and "Unlocks" chips that jump to the linked quest; back and forward history.
- Buttons: pin to HUD, share to chat (clickable link that opens the quest for others), set waypoint when the objective has a location.

### 6.3 Tracker HUD and feedback

- **Tracker:** pinned quests with live objective progress. Auto-track mode follows the most recently progressed quest. Position, scale and opacity are set in a drag-and-snap HUD editor (the JobsPlus one, generalised).
- **Progress feedback:** a small progress toast or action-bar line when an objective advances, aggregated per tick so mass actions do not spam.
- **Completion:** toast with jingle, optional chat line, optional fullscreen "questline complete" card. Each can be turned off per player.
- **Reward inbox** button with a count badge.
- **"What's next"** home page: recently progressed, newly unlocked, claimable, and a recommended quest chosen by the packmaker or by graph distance.

### 6.4 Stages

A built-in, minimal stage system (named flags per player, team or server) so packs do not need a second mod. Stages can gate quests, be granted as rewards, and are exposed as an Arc condition (`questlines:has_stage`) so ItemRestrictions and JobsPlus can use them. An adapter maps to GameStages when it is installed.

### 6.5 Accessibility and input

- Full keyboard navigation of the graph (arrow keys follow edges), with narration for nodes, objectives and rewards.
- State is never shown by color alone: every state has an icon and a shape cue. A high-contrast theme ships with the mod.
- Text scale setting independent of GUI scale.
- Every key is rebindable, and on-screen hints read the actual binding.

### 6.6 Theming

- A theme is a resource pack: a sprite set plus a `theme.json` of color and metric tokens.
- Built-in themes: Parchment (default), Dark, Vanilla, High Contrast.
- Packmakers can set the theme per book or per questline, and set per-questline backgrounds.
- Players can choose among themes the pack allows.

---

## 7. Packmaker experience: the in-game editor

Edit mode is a toggle in the book for players with the `questlines.editor` permission, including singleplayer owners. No command is needed first. A modpack can turn the editor and playtest off for everyone with `editor.enabled: false` in the server config, so players can't change the quests it ships.

### 7.1 Direct manipulation

| Action                                  | How                                                                                                                                                        |
| --------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Create a quest                          | Double-click empty canvas, or drag an item from the recipe viewer or inventory onto the canvas (creates a `have_item` quest with icon and title filled in) |
| Move                                    | Drag. Snaps to grid; alignment guides appear against neighbours. Shift disables snapping. Arrow keys nudge                                                 |
| Link                                    | Drag from a node's edge handle to another node. Drag onto empty space to create a new dependent quest                                                      |
| Unlink                                  | Select an edge and press Delete                                                                                                                            |
| Multi-select                            | Shift-click, or drag a box on empty canvas                                                                                                                 |
| Duplicate                               | Ctrl+D, or Alt-drag                                                                                                                                        |
| Copy and paste                          | Ctrl+C / Ctrl+V. The clipboard holds **YAML text**, so pasting works across questlines, worlds, instances, Discord and text editors. Multi-object          |
| Align and distribute                    | Toolbar buttons for selections; "auto-layout selection" for a quick tidy graph                                                                             |
| Move to another questline               | Drag onto the sidebar entry, or cut and paste                                                                                                              |
| Reorder questlines, objectives, rewards | Drag                                                                                                                                                       |
| Undo and redo                           | Ctrl+Z / Ctrl+Y, with a visible history list. Every editor operation is undoable                                                                           |

Every action is also in a right-click context menu, and every menu entry shows its shortcut. A command palette (Ctrl+P) searches all actions and all quests.

### 7.2 Inspector

Selecting anything opens an inspector panel docked to the side, not a separate screen.

- Forms are generated from the same field definitions the loader checks files against, so every property of every type, including third-party ones, is editable with no extra code.
- Real controls: checkboxes, sliders, dropdowns, color picker, searchable item / block / entity / tag / quest pickers, list editors with drag reorder.
- Search box filters properties. Non-default values are marked and have a reset button.
- Inherited values show where they come from ("from questline default").
- Changes apply live with inline validation errors. There is no all-or-nothing Accept button.
- Multi-selection edits shared properties in bulk.

### 7.3 Objective and reward builder

- Pick a preset, then fill in the blanks. "Look at" and "hold" helpers fill block, entity or item from what the editor is looking at or holding.
- The Arc builder lists actions and conditions with their descriptions and shows a live sentence preview of the result.
- **Test button:** simulates the objective against the editor's current state and says which condition fails.
- Convert between item and tag, set count by scroll wheel, use as quest icon.

### 7.4 Rich text editor

Formatting toolbar, live preview beside the source, quest-link and item pickers, image picker with drag-resize, spell-check-friendly plain Markdown underneath.

### 7.5 Productivity tools

- **Templates:** save any selection as a reusable template (for example "tiered machine quest ×5").
- **Bulk generate:** create a row of quests from a tag, a recipe type, or the contents of a chest.
- **Find and replace** across the book (text, items, ids).
- **Problems panel:** broken references, cycles, unreachable quests, quests with no objectives or no rewards, missing translations, items that do not exist in the current pack.
- **Playtest mode:** "view as player" with a sandboxed progress copy, plus set / reset / complete controls per quest, without touching real progress.
- **Stats overlay:** completion rate and median time per quest on the canvas, from server data, to find where players get stuck.

### 7.6 Collaboration and safety

- Several editors can work at once. Others' selections show as colored outlines; edits arrive live.
- Edits are kept in a draft. **Publish** makes them live for players and writes files; **Discard** reverts. Players never see a half-built questline.
- Every publish makes a timestamped backup. `/questlines backup list|restore`.
- Because files are small and readable, a pack team can also use Git; the editor reloads external changes and reports conflicts.

### 7.7 Import

- **FTB Quests importer:** `/questlines import ftbquests` reads `config/ftbquests/quests`, converts chapters, quests, dependencies, tasks, rewards, reward tables, positions, shapes and lang tables, generates readable ids from titles, and writes a report of anything it could not map.
- Player progress import for the same book, so a live server can switch.
- The importer is built on a public `BookImporter` interface, so other formats can follow.

---

## 8. World integration

| Object                       | Purpose                                                                                                                               |
| ---------------------------- | ------------------------------------------------------------------------------------------------------------------------------------- |
| **Quest Book** item          | Opens the book. Optional starting item; configurable keep-on-death                                                                    |
| **Quest Board** block        | Shows a chosen questline or the daily quests; right-click opens it. Useful at server spawns                                           |
| **Submission Station** block | Accepts items and fluids from hoppers and pipes for `submit_*` objectives, bound to a team or player                                  |
| **Quest Display** block      | In-world panel showing one quest's progress (FTB's task screen, single block, resizable)                                              |
| **Quest Barrier**            | Passable only with a quest completed or a stage held                                                                                  |
| **Quest Detector**           | Emits redstone while a quest is completed; a trigger mode completes a `custom` objective on a pulse                                   |
| **Reward Crate** item        | Holds a reward-table roll, with an opening screen. Tables can opt in to dropping crates from mobs, with an entity tag to exclude mobs |

Blocks are optional content and can be disabled in config for packs that want a book-only experience.

---

## 9. Integrations

| Mod                                | Integration                                                                                                                                                                                                                                                                                                              |
| ---------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| **ArcLib**                         | Objectives, conditions and rewards. Questlines registers its own: conditions `questlines:quest_completed`, `quest_active`, `has_stage`, `questline_progress`; rewards `questlines:complete_objective`, `grant_stage`, `unlock_quest`; action `questlines:on_quest_complete`, so other Arc-based mods can react to quests |
| **JobsPlus**                       | Job level as a quest requirement; job experience and coins as rewards; quest completion as a job action                                                                                                                                                                                                                  |
| **ItemRestrictions**               | "Locked until quest X" restrictions; item tooltips say which quest unlocks an item and link to it; a quest's detail panel lists what it unlocks                                                                                                                                                                          |
| **Recipe viewers** (JEI, REI, EMI) | Open recipes from objective and reward icons; drag ingredients into the editor; optional "quest" recipe category showing which quest rewards an item                                                                                                                                                                     |
| **Permissions** (via Knot)         | Nodes for editing, admin commands, party management, bypassing barriers                                                                                                                                                                                                                                                  |
| **Team mods**                      | Providers as in section 5                                                                                                                                                                                                                                                                                                |
| **KubeJS**                         | Events and a binding for custom objectives and rewards, in an add-on module                                                                                                                                                                                                                                              |
| **Placeholder mods**               | Placeholders for quest progress, for scoreboards and chat formats                                                                                                                                                                                                                                                        |

All integrations are optional and loaded only when the other mod is present.

---

## 10. Commands and administration

```
/questlines open [quest]
/questlines edit [on|off]
/questlines reload
/questlines validate
/questlines progress <targets> get|complete|reset|set <quest|questline|objective|all> [value]
/questlines rewards <targets> grant|reset <quest>
/questlines stage <targets> add|remove|list <stage>
/questlines party …
/questlines import ftbquests [path]
/questlines export lang|schema|docs
/questlines backup list|restore <id>
/questlines debug objective <player> <quest>      # explains why progress is or is not counting
```

- Targets can be players, teams or `server`.
- Admin screen: browse any player's or team's progress in the book UI, with lock and reward-freeze switches.
- Server config (YamlConfig, editable in its in-game screen): editor on or off, defaults for scope, claim mode, notifications, team merge policy, anti-exploit options, sync limits, enabled blocks.
- Client config: HUD, notifications, sounds, theme, text scale, legacy controls.

---

## 11. Architecture

### 11.1 One definition per type

Every object type (quest, questline, objective type, reward type, decoration) has one list of fields (`EditableType`): each field's name, its other accepted names, and its JSON Schema type, range, choices (made from the enum it reads) or picker. An objective or reward type is registered in one call with its fields and its parser, next to each other in the source. From the fields come:

- the check every document gets before its parser runs, and the other names of a field (a deprecated one with a warning), so parsers only read field names,
- the editor's inspector form,
- the exported JSON Schema and generated documentation.

The parser builds the runtime object and checks what the field types cannot (ranges between fields, references). Adding a property is a field and the line that reads it. A third-party objective type gets an editor form from its fields, and a test checks that every key the sample book uses is a field of its type.

### 11.2 Model and view are separate

`questlines-common` has no client classes. Objective and reward types are plain data plus server logic. The client attaches renderers by type id, with a generic fallback, so a server-side add-on can add types without writing UI.

### 11.3 Sync

- **Visibility-filtered:** the server sends each client only the quests its holder may see. Secret quests and their rewards stay on the server until revealed.
- **Cached:** the book has a content hash per questline. A client that already has the same version receives nothing.
- **Chunked:** large books are split across payloads.
- **Deltas:** progress changes are sent per objective, to the holder's online members only. Open screens update live.
- Sent on join and after `/reload` (Knot `PLAYER_JOIN` and `RELOAD_SYNC_PLAYERS`).

### 11.4 Performance

- Only objectives of **active** quests are subscribed. Completed and locked quests cost nothing.
- Event objectives are indexed by action type per holder, so an event touches only objectives that listen for it.
- State objectives re-check on their trigger. The fallback for generic `condition` objectives is a spread, slow bucket (for example each holder once every 40 ticks, staggered).
- Inventory checks are debounced to once per tick per player and read a cached item-count summary.
- Dependency and visibility results are cached per holder and invalidated per quest, not wholesale.
- Budget: with 2,000 quests and 100 players online, quest logic stays under 0.5 ms per server tick on average.

### 11.5 API

- `QuestlinesApi`: read the book, read and change progress, register objective / reward / decoration types, team providers, importers, renderers and pickers.
- Events: quest unlocked, accepted, progressed, completed, claimed, failed, reset; book reloaded; editor published. All cancellable where it makes sense.
- Data generation helpers so mods can ship quests built in code.
- Semantic versioning, with the API in its own module.

### 11.6 Testing

- Unit tests for the graph, state machine, merge rules and codecs (round-trip every example file).
- mc-test scenarios on both loaders: objective types, team join and leave, reload with progress, editor round-trip (edit in-game, compare the file), restart persistence, multi-client live sync, and visual snapshots of the book.

---

## 12. Work needed in the libraries

A lot of this needed features the libraries didn't have yet. I'd rather build those in the libraries than hack them into Questlines, since JobsPlus and ItemRestrictions get them for free that way.

### Knot

- Data attachments for players, with offline access, and a `SavedData` helper for world-level data.
- Inventory-changed, stat-changed and XP-changed events.
- A join-time data sync event, and large-payload splitting.
- HUD layer registration with ordering, and a toast API.
- A recipe-viewer abstraction (JEI, REI, EMI): show recipe, ghost-drag targets, extra categories.
- Fluid transfer and item extraction (today item transfer is insert-only).
- Command argument-type registration helpers.

### UILib

By far the most work. Before this, UILib only had absolute positioning, components that just render, a skill tree layout where every node has one parent, and no zoom, overlays or forms.

- Input events for components, z-layers and an overlay stack (modals, context menus, dropdowns, tooltips).
- A **graph canvas** component: arbitrary positions, multiple parents, variable node sizes, cursor-anchored zoom, box select, node dragging, edge styles, minimap.
- Layout primitives: row, column, grid, anchors, docked and resizable panels.
- Form kit: checkbox, slider, number field, dropdown, color picker, list editor with drag reorder, tabs, search field.
- Pickers: searchable registry grids for items, blocks, entities and tags.
- Rich text viewer and formatting text area.
- Virtualised list and tree views.
- Theme tokens (palette and sprite set), animation utilities, scaled item rendering, progress bars.
- Narration for components, and focus traversal.
- The HUD editor from JobsPlus, moved into UILib.

### ArcLib

- Codecs for actions, conditions and rewards (today hand-written Gson and buffer code), so the editor can build forms for them.
- Inline actions: `holder` optional when an owner registers the action in code; a stable way to register external actions that survives Arc's reload.
- A per-player index of actions by type, removing the per-event copies.
- A public "evaluate these conditions now" helper.
- Missing conditions: `and`, `has_advancement`, `stat`, `in_area`, biome and item **tags**, multi-item `item_in_inventory`.
- Missing actions: inventory changed, stat changed, XP changed, entered biome / structure.
- Missing rewards: remove item, remove XP.
- A describer interface returning **icons** as well as text for any condition, replacing the `instanceof` chain in JobsPlus.
- Team-aware action dispatch hook, so a holder can belong to a team or the server.
- Debug command: explain why an action did or did not fire.

### YamlConfig

- A `DynamicOps` over its node tree (`YamlOps`), so codecs can read and write YAML with comments preserved.
- Preserve user comments and unknown keys on save.
- File watching, and permission nodes in place of the hardcoded op level for server config editing.

### ItemRestrictions

- Fail safe when a condition type is unknown: disable the rule and warn, do not restrict the item for everyone.
- An index by item, and a query API ("what unlocks this item").
- Item tooltips for restricted items, with a hook Questlines can fill.

---

## 13. Delivery phases

| Phase                 | Outcome                               | Contents                                                                                                                                                                                        |
| --------------------- | ------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **0. Foundations**    | Libraries ready                       | Knot attachments and events; ArcLib codecs, index, inline actions; YamlOps; UILib input, overlays, layout, graph canvas                                                                         |
| **1. Playable core**  | A hand-written pack is fully playable | Model, graph, file loading, validation, player scope, event and state objectives, native rewards, claiming and inbox, book UI with canvas and detail panel, tracker HUD, toasts, commands, sync |
| **2. Editor**         | Packmakers never need a text editor   | Edit mode, direct manipulation, inspector, objective builder, rich text editor, undo/redo, problems panel, draft and publish, backups                                                           |
| **3. Teams and time** | More than FTB Quests can do           | Team and server scopes, built-in parties, team providers, repeatable and scheduled quests, timed quests, stages, reward tables and crates                                                       |
| **4. Adoption**       | Existing packs can switch             | FTB Quests importer with progress, recipe-viewer integration, world blocks, JobsPlus and ItemRestrictions integration, themes, schema and docs export                                           |
| **5. Polish**         | Nice to haves                         | Templates, bulk generation, playtest mode, stats overlay, live multi-editor presence, accessibility pass, KubeJS add-on                                                                         |

Phase 1 is already usable on its own. After phase 3 it should be a better pick than FTB Quests for a new pack, and after phase 4 for existing packs too.

---

## 14. Decisions

Things I went back and forth on:

1. **YAML or JSON.** Both load everywhere. YAML is nicer for hand-written descriptions and comments, and the editor keeps your comments when it saves a YAML file.
2. **"Questline" or "chapter".** Went with questline, it's the mod's name after all. FTB users will know it as a chapter.
3. **Stages.** There's a small built-in stage system, so packs don't need another mod just for that.
4. **World blocks.** They're in the main jar, and each one can be turned off in the server config.
5. **First public release.** Still open. Probably an alpha once the core is solid and a beta once the editor is.
