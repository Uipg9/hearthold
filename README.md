<p align="center"><img src="src/main/resources/assets/hearthold/icon.png" width="128" alt="icon"></p>

# Hearthold

Found your own village and keep it alive. Build your villagers homes, plant enough farmland to feed
them, give them jobs, and they pay you taxes in emeralds every dawn. Neglect them and they go on
strike, and eventually pack up and leave.

Fabric mod for Minecraft 26.3 (Java 25, Mojang names). Vanilla-plus: no new blocks, items or mobs.

**Requires:** Fabric API and [Villager Pickup](https://github.com/Uipg9/villagerpickup) (your starter
villagers come as Villager Pickup items).

## Getting started

1. Press **V** (rebindable, category *Hearthold*) or type `/village`, then click **Found Village Here**.
   The village center is where you stand. One village per player, Overworld only.
2. You get **3 villagers** (as items), the **Steward's Ledger** and the **Steward's Rod**.
3. Build each villager a house, place them (right-click a block with the item), and give them work.

## What villagers need

| Need | How to meet it |
|---|---|
| **Home** | A claimed bed inside a real room: walls, a roof, a door and a light source. One bed per room is best (+8 mood); two beds -2; three or more is cramped (-6). |
| **Food** | One meal a day each. Every 6 planted farmland blocks in the village feed one villager. The rest eat from the **granary**: food in chests/barrels within 6 blocks of the center. When there isn't enough, citizens are fed in the order they joined. |
| **Work** | A profession (place a workstation). Nitwits and children are exempt. |
| **Fair taxes** | Low +6 mood, Fair 0, High -10. |
| **Safety / pride** | An iron golem (+3) and a bigger village (+2 / +4 / +6) help. |

## Moods (RimWorld-style)

Each villager's mood is 50 plus all its thoughts (needs and recent memories such as *Fresh start*,
*Moved into a new home*, *A neighbour died*). Mood drifts toward that target by up to 12 per day.
Open a citizen in the menu to see every thought.

| Mood | Band | Effect |
|---|---|---|
| 70+ | Happy | Pays taxes x1.5 |
| 50-69 | Content | Pays taxes x1 |
| 35-49 | Stressed | Pays taxes x0.5 |
| below 35 | Unhappy | **On strike**: refuses to trade, pays nothing. After 4 unhappy dawns in a row they leave the village. |

Taxes: 1 emerald per working villager per day at Fair (+0.25 per villager level), times the mood
multiplier. They go into the **treasury**: a chest next to the center, or any chest/barrel you mark
with the rod.

## Steward's Rod

A glinting stick. Right-click:
- a **chest or barrel**: make it the treasury (sneak-click it again to clear),
- a **bed**: reserve it so villagers never claim it,
- a **bell**: move the village center there.

Your respawn bed is protected while you are online. To keep a bed safe at all times (for example on a
server while you are away), reserve it with the rod.

## The ledger and the menu

The **Steward's Ledger** (titled *<village> Ledger*) is a written book that rewrites itself every dawn: house and food guides,
jobs and taxes pages (they unlock as you go), a census of every citizen and the village chronicle.

`/village` opens the menu: **Overview** (tier, mood, food, treasury, chronicle), **Citizens** (needs,
mood and thoughts of each villager) and **Steward** (new ledger, new rod, tax rate, move center, enroll
nearby villagers, buy an immigrant for 20 emeralds).

Growing from Hamlet to Village (5), Town (10) and City (20) brings a free immigrant each time.

Commands: `/village`, `/village found|center|ledger|rod|enroll|immigrant|info`, `/village tax low|fair|high`,
`/village dismiss <name>` (also a button on a citizen's page, for villagers that were lost).

The dawn update only runs while the whole village area is loaded (you are nearby). Villages you are
away from are frozen: no taxes, no hunger, no mood changes. Children never leave.

## Building

```powershell
.\gradlew.bat build          # build + unit tests
.\scripts\verify.ps1         # build + unit tests + in-game client gametest
```

The Villager Pickup jar used for compiling lives in `libs/`. License: CC0-1.0.
