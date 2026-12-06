Third beta: Diana's Ritual, corpse spots, steadier profits.
For Minecraft 26.2 and 26.3, with Fabric Loader 0.20.1 or newer.
Needs Lumio 1.0.0 Beta 3, Fabric API and Java 25.

<img src="https://github.com/tim1337xd/Lumio-SkyBlock/raw/v1.0.0-beta.3/docs/readme/release.png" alt="Lumio: Hypixel SkyBlock 1.0.0 Beta 3 · Minecraft 26.2 · 26.3 · Fabric · Java 25" width="100%">

> [!IMPORTANT]
> Needs Lumio 1.0.0-beta.3. Update both together: in the game, Update all does it in one go; by hand, replace both jars.

## Download

| Minecraft | File | Needs |
|---|---|---|
| 26.3 | [lumio-skyblock-1.0.0-beta.3-26.3.jar](https://github.com/tim1337xd/Lumio-SkyBlock/releases/download/v1.0.0-beta.3/lumio-skyblock-1.0.0-beta.3-26.3.jar) | Fabric API 0.165.0+26.3 and [Lumio 1.0.0 Beta 3](https://github.com/tim1337xd/Lumio/releases/tag/v1.0.0-beta.3) |
| 26.2 | [lumio-skyblock-1.0.0-beta.3-26.2.jar](https://github.com/tim1337xd/Lumio-SkyBlock/releases/download/v1.0.0-beta.3/lumio-skyblock-1.0.0-beta.3-26.2.jar) | Fabric API 0.161.0+26.2 and [Lumio 1.0.0 Beta 3](https://github.com/tim1337xd/Lumio/releases/tag/v1.0.0-beta.3) |

## Highlights

- **Diana · Burrows**: a spade use marks its burrow until dug, digs counted, a color per kind, metres from afar; unsure guesses show best blocks; eggs are no burrow; mute bugged music.
- **Mineshafts**: which shaft you entered in its gemstone's color, its corpses in theirs, and corpse spots: where corpses lay in that kind of shaft before, until each is found.
- **Mining**: gems the sack messages leave out on a server change count, a profile switch adds no powder, and corpses shared by the party only show in a mineshaft.

## All changes

<details>
<summary><b>Added</b> 9</summary>

- Diana · Burrows: a spade use marks its burrow until dug, digs counted, a color per kind, metres from afar; unsure guesses show best blocks; eggs are no burrow; mute bugged music.
- Diana · Warps: the line goes to the nearest burrow at once; one hint names a warp there when it pays, decided as SBO does ("Warp: Hub · Press R"), and the key sends it.
- Diana · Rare mobs: titles and sounds for mobs, cocoons and drops, an outline red until a Shuriken is on, shared ones through hills and with the line, the Sphinx's answer marked.
- Diana · Panels and chat: mobs, loot with profit per hour, kills since each rare one, loot share; a click hides a row; range, price, Reset on top; "RARE DROP | …" lines, own text, b2b.
- Diana · Crown of Avarice: the coins in your crown, its next step and about how long that takes at your pace.
- Diana · Overview: a window with every drop, your rate, the chance now and how lucky you are.
- Mineshafts: which shaft you entered in its gemstone's color, its corpses in theirs, and corpse spots: where corpses lay in that kind of shaft before, until each is found.
- Wither Dragons (M7, work in progress): which dragon spawns and which to go to, a statue timer, outlines with health, and whether Ice Spray is on it and how many of your arrows hit.
- No paths from grass: shovels and Diana spades leave grass as it is, except on your own island and in the Garden.

</details>

<details>
<summary><b>Changed</b> 9</summary>

- Profit trackers: rows by value with counts, during the activity and as long after as you like; one set of settings for all panels, a click switches all prices; "Reset numbers" clears.
- Item search: the item window moves and resizes, lists every ingredient and a recipe's cost; shards have their rarity's color; panels snap (Shift places freely), right-click clears.
- Corpses are spotted at once, also behind ice or fences; Mineshaft info and Corpse spots are in that entry now, the Voidgloom and Tarantula helpers in Slayer helpers.
- Leap: bigger cards with faces, no room, no head left on the cursor. Wardrobe: pages of one size, the open one in color. Celebrations is gone: small animations follow Animations.
- Dungeons: terminals as plain tiles with middle click, wrong clicks blocked but not in the melody; the Teleport Maze marks the pad to take, blazes are green, yellow and red.
- Dungeon alerts share one look, sound and volume and, like drop titles, stay 1.5 s; fishing alerts are one sheet, creatures as chips, "Off" is a sound; hotspots always have a label.
- One width and glow: outlines of dungeon mobs, doors and pests, lines of Powder Helper, slot binds and Livid's tracer, which has the outline's color.
- Prices: another player's item in a trade or the auction house gets its exact price when you hover it, not before.
- The Pickobulus preview is gone.

</details>

<details>
<summary><b>Fixed</b> 9</summary>

- Fishing: the bite timer's countdown shows again, in water and lava and in its panel's middle; the Hotspot Radar's waypoint lands on the hotspot, seen through walls.
- Party commands: the party is no longer forgotten after a warp, the leader comes only from the server, their own !w and !ai work; !dt is gone, Auto Requeue still waits for downtime.
- Profit trackers: numbers were counted again at every game start, so totals from beta.2 can be too high and can't be corrected; "Reset numbers" starts clean. Today ends at midnight.
- Profit trackers: what you craft or compact from what you collected no longer counts twice; the used items leave the list and what you made comes in, by hand, from the sacks or by a compactor.
- Farming: flowers count for the trackers again, pests are highlighted and announced again, drops show their price, Phillip's bonus is read from the tab list.
- Cocoons are recognised again, also another player's or your slayer boss's, labels on every island; "Only when I can cocoon" needs no Equipment panel and shows them until your belt is known.
- Mining: gems the sack messages leave out on a server change count, a profile switch adds no powder, and corpses shared by the party only show in a mineshaft.
- Dungeons: the map fills from the start and fits its grid; the Fairy room's way in is outlined until you're in; Blood camp markers end on time, the quiz works in any room, waypoint lists end right.
- Safer: other players' chat no longer changes tracker numbers, long server texts no longer slow the game, price requests send no ids of your items, and big files are read with limits.

</details>

## Good to know

<details>
<summary><b>Minecraft 26.3 crashes while starting</b> · a Java option fixes it</summary>

Minecraft 26.3 can crash while starting on some PCs, also without Lumio: add `-XX:StackShadowPages=32` to the Java arguments in your launcher.

</details>

<details>
<summary><b>Check your download</b> · SHA-256 and signature</summary>

| File | SHA-256 |
|---|---|
| `lumio-skyblock-1.0.0-beta.3-26.3.jar` | `a1e6c879ab55a6ccfd4bfedc43bcfad4d591fb5ba039ccbc7c638dfc34883384` |
| `lumio-skyblock-1.0.0-beta.3-26.2.jar` | `426de1e2be955a71dcafc14d32c1ba2f3f1675bbe7b17d9a4b2395654cd305e8` |

Each jar has its `.sig` beside it: the jar's Ed25519 signature, which Lumio's updater checks against the key built into Lumio before it installs an update.

</details>

**Full changelog:** [v1.0.0-beta.2...v1.0.0-beta.3](https://github.com/tim1337xd/Lumio-SkyBlock/compare/v1.0.0-beta.2...v1.0.0-beta.3)
