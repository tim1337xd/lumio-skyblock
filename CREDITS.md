# Credits

What this add-on uses of others: code, data, formats and services. Thanks to the SkyBlock modding community, whose mods showed what players need.

| Who | What is used | License |
| --- | --- | --- |
| [Odin](https://github.com/odtheking/Odin) | **Code adapted from** (each file names its part and carries Odin's license): the terminal solver's kinds, Select All words and color turns; the leap order "Odin"; the Teleport Maze's pads and rule; the Wither Dragons' places, fight boxes and spawn test; etherwarp's block rules and target walk; the dungeon map reading (also which of the server's maps is the dungeon's), the room fingerprint and rotation; the Boulder, Ice Fill, Water Board and Creeper Beams solvers; Simon Says' skip correction; Arrow Align's frames, colors and start-click limit; the run splits' phases; Thorn's lanterns and timing. **Data**, bundled with its license file: the dungeon room data, the quiz answers, the Boulder, Creeper Beams, Ice Fill and Water Board solutions, the Arrow Align layouts and three skull textures. With NoammAddons: the etherwarp rules and the Wither Dragons' places. Lists in Odin's order: the blood camp's landing values, the Watcher's greetings and the end-of-run line, the Livid names. Its dungeon waypoint format and its Mimic, Prince and Bat party texts, for compatibility | BSD-3-Clause, Copyright (c) 2025, odtheking |
| [NoammAddons](https://github.com/Noamm9/NoammAddons) | Data, bundled: the skull textures of the Watcher and his blood mobs. With Odin: the etherwarp rules and the Wither Dragons' places | CC0-1.0 |
| [SkyHanni-REPO](https://github.com/SkyHanniStudios/SkyHanni-REPO) | Data, bundled with its license file: the sea creatures, unchanged; the Sphinx's questions and the corpse spots of the Glacite Mineshafts, in our own format | MIT, Copyright (c) 2022 hannibal2 |
| [SBO](https://github.com/SkyblockOverhaul/SBO) | **Code adapted from**, changed from Kotlin to Java (each file names its part and carries the license notice): Diana's exact fit of the spade's trail, the warp decision, the dust arrow after a dig, the loot share's damage counting and the Hub island's outline. **Data**, bundled with its license file: the outline of the Hub's main island and the ranges Diana's burrows lie in, in our own format. The Diana loot panel's color order follows SBO's loot list | Apache-2.0 (SBO ships no NOTICE file) |
| [NotEnoughUpdates repository](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO) | Data, downloaded while playing, not bundled (see below): every item and its recipes, the pets' heads and skins, the sacks, the enchant levels and the Abiphone contacts | MIT |
| [SkyHanni](https://github.com/SkyHanniStudios/SkyHanni) | **Code adapted from** (each file names its part and carries the license notice): the Tarantula's egg sacs, item protection's menu titles and shop check, the Gummy Polar Bear warning and the End dragons' weight. Compatibility: its corpse sharing format is read and written, and its party message of a rare catch is read | LGPL-2.1, its text bundled; the adapted code is used under GPL-3.0, as its section 3 allows |

The jar bundles no libraries and no fonts. It needs [Lumio](https://github.com/tim1337xd/Lumio), which brings its API and its fonts.

No textures or other assets of Mojang or Hypixel are in this repository. Item names, warps and chat messages are read from the game and written
here only as far as the add-on has to recognize them.

## Third-party services

The add-on asks these services only for the features below. Each one sees your IP address, as with any web request. Your Minecraft account and
session are never read or sent, no API key is used, and every request uses HTTPS.

| Service | Used for | Feature | What is sent | When | How to turn it off | Links |
| --- | --- | --- | --- | --- | --- | --- |
| Hypixel API (`/v2/skyblock/bazaar`, `/v2/resources/skyblock/items`) | Bazaar prices and item values | Profit trackers, Item list | Nothing but the request | Bazaar at most once a minute while prices are shown and items every 10 minutes, only while a tracker runs on SkyBlock or the Item list is open | Turn off the profit trackers and the Item list | [Policies](https://developer.hypixel.net/policies/), [privacy](https://hypixel.net/privacy) |
| Hypixel API (`/v2/resources/skyblock/election`) | The mayor and minister with their perks | Info bar's Mayor segment, Custom scoreboard's Mayor line, Slayer profit tracker | Nothing but the request | At most every 20 minutes, while one of them needs it | Hide the segment and the line, and turn off the slayer tracker | As above |
| SkyCofl (`sky.coflnet.com/api/prices/neu`) | The lowest auction price of every item, until an item's own numbers come | Profit trackers, Item list | Nothing but the request | Every 5 minutes while prices are shown, through the same pacing as below | As for bazaar prices | [Site](https://sky.coflnet.com) (I found no separate terms page) |
| SkyCofl (`sky.coflnet.com/api/item/price/{id}/bin`, `/analysis?days=7`) | The one source of an auction item's numbers for every view: Lowest BIN, Median 7 days, Volume 7 days (shown with "Prices: SkyCofl", as SkyCofl asks) | Item tooltips, Item windows, Item list, Profit trackers | The item's SkyBlock id | For items on display that aren't on the bazaar: one at a time, at most one request a second (under SkyCofl's limit of 100 a minute), kept for 7 minutes; a 429 pauses every request to SkyCofl for its Retry-After; without an answer the last numbers stay, with their age | Close the item window, or turn off the Item list and the trackers | As above |
| Coflnet (`sky.coflnet.com/api/item/filters`, `/api/item/price/...`, `/api/mod/pricing/breakdown`) | What an item is worth with its enchants, stars, recombobulator, gems and so on: lowest BIN and median of items like it, and its craft cost | Item tooltips | Only the item's own data, without its UUID and date; never your name or profile | When you keep the mouse on such an item for a moment; kept for a few minutes | Turn off Lowest BIN, Median and Craft cost in the tooltip lines | [Coflnet](https://sky.coflnet.com) |
| GitHub (NotEnoughUpdates repository) | Every item and its recipes, and the pets' heads and skins | Item list, Command suggestions, Pet panel | Nothing but the request | At most once a day, when one of them first needs the list. It stays in `config/lumio/` | Turn off the Item list, Command suggestions and the Pet panel | [Repository](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO), [GitHub privacy](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) |

Links open in your browser only after you click them and confirm the game's "Open link?" prompt; the add-on fetches nothing from them. The item
window's Wiki button and the "Wiki page of the item" key open the item's page on the community [Hypixel SkyBlock Wiki](https://hypixelskyblock.minecraft.wiki/),
through the wiki's search made from the item's name (it goes straight to the page when one matches). "Prices: SkyCofl" opens the item's page on SkyCofl.

### Local connections

The add-on makes none of its own. Prices it remembers for the price line stay in `config/lumio/`.

### Hypixel

The add-on sends nothing to Hypixel of its own except what "Using it on Hypixel" in the [README](README.md) lists.

## Not affiliated

Lumio: Hypixel SkyBlock isn't affiliated with or endorsed by any of these projects or services.
