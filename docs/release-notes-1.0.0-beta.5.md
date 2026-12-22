Hotfix: book prices and typing on 26.3 fixed.
For Minecraft 26.2 and 26.3, with Fabric Loader 0.20.1 or newer.
Needs Lumio 1.0.0 Beta 5, Fabric API and Java 25.

<img src="https://github.com/tim1337xd/Lumio-SkyBlock/raw/v1.0.0-beta.5/docs/readme/release.png" alt="Lumio: Hypixel SkyBlock 1.0.0 Beta 5 · Minecraft 26.2 · 26.3 · Fabric · Java 25" width="100%">

## Download

| Minecraft | File | Needs |
|---|---|---|
| 26.3 | [lumio-skyblock-1.0.0-beta.5-26.3.jar](https://github.com/tim1337xd/Lumio-SkyBlock/releases/download/v1.0.0-beta.5/lumio-skyblock-1.0.0-beta.5-26.3.jar) | Fabric API 0.165.0+26.3 and [Lumio 1.0.0 Beta 5](https://github.com/tim1337xd/Lumio/releases/tag/v1.0.0-beta.5) |
| 26.2 | [lumio-skyblock-1.0.0-beta.5-26.2.jar](https://github.com/tim1337xd/Lumio-SkyBlock/releases/download/v1.0.0-beta.5/lumio-skyblock-1.0.0-beta.5-26.2.jar) | Fabric API 0.161.0+26.2 and [Lumio 1.0.0 Beta 5](https://github.com/tim1337xd/Lumio/releases/tag/v1.0.0-beta.5) |

## All changes

<details>
<summary><b>Fixed</b> 4</summary>

- Enchanted books show their price everywhere, also those only sold at auction or shown under a new name.
- A book nobody has a buy order for shows its lowest offer with "no buy orders".
- A book without any price says so.
- On 26.3 you can type again in the inventory button editor and its icon search, and rename wardrobe sets, bind sets and dungeon waypoints.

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
| `lumio-skyblock-1.0.0-beta.5-26.3.jar` | `7ed6cc2cec717c60a891b24399309258cf42e849898516cffac4f76018ea909d` |
| `lumio-skyblock-1.0.0-beta.5-26.2.jar` | `ef61e9d2c51c9c945e93dbaab1e4a6bc5d7d16355d14bb89b8fb408ade860408` |

Each jar has its `.sig` beside it: the jar's Ed25519 signature, which Lumio's updater checks against the key built into Lumio before it installs an update.

</details>

**Full changelog:** [v1.0.0-beta.4...v1.0.0-beta.5](https://github.com/tim1337xd/Lumio-SkyBlock/compare/v1.0.0-beta.4...v1.0.0-beta.5)
