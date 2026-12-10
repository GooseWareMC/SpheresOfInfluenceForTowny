# Spheres Of Influence For Towny

## 🌍 Introduction
From the creator of ***[SiegeWar](https://github.com/TownyAdvanced/SiegeWar)*** comes a new plugin: ***[Spheres Of Influence For Towny](https://github.com/GooseWareMC/SpheresOfInfluenceForTowny)***.
* This plugin gives nations a new way to compete, by implementing national 'Spheres of Influence'.
* This plugin is most beneficial on servers without a war plugin, where nations may currently struggle to achieve meaningful "wins" over rival nations.
* This plugin also pairs well with a war plugin. Disputes over influence give nations a natural reason to go to war, while one-sided disputes (e.g. between an empire and a 1-resident town) are settled automatically, with no need for a pointless battle.

## 📦 Installation
* Requires Towny 0.103.3.0+.
* Download the latest jar from the [Releases page](https://github.com/GooseWareMC/SpheresOfInfluenceForTowny/releases/latest), put it in your server's `plugins` folder, and restart the server.

## ⚙️ Mechanical Effects
* Example:
  <img width="1111" height="573" alt="image" src="https://github.com/user-attachments/assets/94b8902a-c3ef-446b-b386-a8d8f1f76863" />
* Every town in a nation outputs influence, which is then soaked up by all nearby towns.
* The power of influence is based on the size of the source town, modified by various factors (see next section) and drops off over a distance of **3000 blocks** (`influence_distance.max_range`).
* Every hour, the influence on each town builds up the town's **loyalty** to each nation (see [Loyalty](#-loyalty)).
* A nation's 'Sphere of Influence' comprises the towns which are most loyal to that nation.
* If a town is most loyal to a foreign nation instead of its own nation, then the town falls into that foreign nation's Sphere of Influence, and the following 3 effects apply:
  * The town's map colour changes to that of the foreign nation. 
  * The town's contributions to the `/n list` page go to the foreign nation. 
  * The town's contributions to the nation level go to the foreign nation.

## 🏰 Meta Effects
* 👑 Adds a new layer of geopolitical strategy. Every choice shifts the balance of influence:
  * **Grow** - Recruit residents and claim land, especially in border towns.
  * **Settle** - Found new towns near contested regions to project influence there.
  * **Go neutral** - A town can go neutral/peaceful, reducing its normal projected influence (-80%).
  * **Position your capital** - A capital projects a lot more influence than a regular town (+40%).
  * **Ally** - Allied nations exert more influence on each other's towns (+20%). 
      * `IRL Example: East Germany considered the USSR its ally, and fell into its sphere of influence.`
  * **Make enemies** - Declaring a nation as an enemy reduces its influence on your towns (-60%).
      * `IRL Example: West Germany considered the USSR its enemy, and did not fall into its sphere of influence.` 
* 🗺️ Consolidates national territory:
  * **The problem** - Small towns planted deep inside a large nation's territory break up its map presence, and make it look smaller and more fragmented than it really is.
  * **The solution** - Such towns fall into the large nation's Sphere of Influence. They take on that nation's map colours, and count towards its `/n list` figures and nation level.
  * **The result** - A nation's map presence and standing reflect the area it actually dominates.

## 🔍 Viewing Spheres Of Influence
* Town Screen (the `[Loyalties]` hover shows the town's loyalty to each nation, e.g. `Nation X: 62%`, `Nation Y: 38%`):
  * <img width="671" height="198" alt="image" src="https://github.com/user-attachments/assets/28d22d78-27ab-44e4-bfe4-cf1a26bf627a" />
* Nation Screen:
  * <img width="718" height="165" alt="image" src="https://github.com/user-attachments/assets/10208b0c-f0d5-4065-8dea-0b69587d2f8c" />

## 📊 Calculating Nation Influence
Every town which belongs to a nation is a **source** of influence for that nation. Every town on the server is a **target** which receives influence from nearby towns (including itself).

The power of influence which a source town has on a target town is calculated as follows. Every value below is configurable in `config.yml`; the defaults are shown.

### 1. Range
* Distance is measured between the centres of the two towns' homeblocks.
* A source only affects targets within **3000 blocks** (`influence_distance.max_range`).
* Towns in different worlds never influence each other.

### 2. Base power (all of these are added together)
| Each... | Adds | Setting |
|---|---|---|
| Resident of the source town | 1 | `per_source_town_resident` |
| Claim of the source town | 0.05 | `per_source_town_claim` |
| Resident of the source town's nation | 0.01 | `per_source_nation_resident` |
| Claim of the source town's nation | 0.0005 | `per_source_nation_claim` |

So a town's own size matters most, but belonging to a big nation gives every town in it a small boost.

### 3. Fixed multipliers (every one that applies is used)
| If the source town...    | Multiplier | Setting |
|--------------------------|-------|---|
| Is its nation's capital  | x 1.4 | `source_town_is_nation_capital` |
| Is neutral / peaceful    | x 0.2 | `source_town_is_neutral` |

### 4. Dynamic multipliers (only the first one that applies is used)
| Checked in this order                                                | Multiplier | Setting |
|----------------------------------------------------------------------|-----|---|
| The source town *is* the target town (a town's influence on itself)  | x 2 | `source_town_is_target_town` |
| The source town is in the same nation as the target town             | x 1.5 | `source_nation_is_target_town_nation` |
| The target town's nation has the source nation as an ally *          | x 1.2 | `source_nation_is_allied_to_target_town_nation` |
| The target town's nation has the source nation as an enemy  *        | x 0.4 | `source_nation_is_enemied_by_target_town_nation` |
| None of the above (e.g. an unrelated nation, or a nationless target) | x 1 | |

*`*` It is intended that the influence on a town is stronger from allies than from enemies. 
This is exactly what occurs in real-world geopolitics: 
Given two allied nations, the weaker nation gains a disproportionate increase in security, trade etc., at the cost of a disproportionate increase in influence from the stronger nation, on culture, national policies etc.* 

### 5. Distance drop-off
Influence weakens with distance, using the "Power Rule".

`multiplier = 1 / (1 + floor(distance / 200)) ^ 1`

| Distance (blocks) | 0-199 | 200-399 | 400-599 | 600-799 | ... | 2800-2999 |
|---|---|---|---|---|---|---|
| Multiplier | x1 | x1/2 | x1/3 | x1/4 | ... | x1/15 |

* The step size is `power_drop_off_increment_range` (default 200).
* The exponent is `power_drop_off_exponent` (default 1).

### Example (with default settings)
Town A is the capital of Nation X. Town A has 20 residents and 100 claims; Nation X has 50 residents and 300 claims in total.

* Base power: `20 x 1 + 100 x 0.05 + 50 x 0.01 + 300 x 0.0005 = 25.65`
* Capital: `25.65 x 1.4 = 35.91`

Influence of Town A on different targets:

| Target | Dynamic | Distance | Influence |
|---|---|---|---|
| Town A itself | x2 | 0 blocks, x1 | 35.91 x 2 = **72** |
| A Nation X town, 350 blocks away | x1.5 | x1/2 | 35.91 x 1.5 / 2 = **27** |
| A nationless town, 650 blocks away | x1 | x1/4 | 35.91 / 4 = **9** |
| A town 900 blocks away whose nation counts X as an enemy | x0.4 | x1/5 | 35.91 x 0.4 / 5 = **3** |

## 🤝 Loyalty
Influence does not change spheres straight away. Instead, every town holds **loyalty points** for each nation, which change gradually.

Every hour (on Towny's new hour), for each town:
1. Every nation's loyalty points in the town drop by **1%** (`loyalty.decay_percent`), rounded down.
2. Every nation gains **100 points** for each 1 influence it has on the town.
3. If the town's total is over **10,000,000** (`loyalty.cap`), all points are scaled down to fit.

* The town falls into the Sphere of Influence of the nation with the most loyalty points (on a tie, its own nation wins).
* Players see each nation's share of the points as a percentage. A share under 1% is shown as `<1%`, and a share over 99% as `>99%`.
* Joining or leaving a nation does not change a town's loyalty.
* A town with no influence on it slowly fades back to no loyalty at all.

### Example (with default settings)
A town has long been loyal to Nation Y alone. Nation X starts influencing it as strongly as Nation Y does. Loyalty shifts gradually:

| After | 1 hour | 1 day | 3 days | 1 week | 2 weeks |
|---|---|---|---|---|---|
| Nation Y | 99% | 82% | 65% | 55% | 51% |
| Nation X | 1% | 18% | 35% | 45% | 49% |

A lower `decay_percent` makes loyalty change more slowly; a higher one, more quickly.

## 🛠️ Admin Commands
- `/soia reload` - reload config & language files.
- `/soia recalculate` - run the hourly loyalty update now (useful if a server does not want to wait for the new hour).

## 🤝 Contributing
* Found a bug or have an idea? Please [open an issue](https://github.com/GooseWareMC/SpheresOfInfluenceForTowny/issues/new/choose).
* Want to help with the code? See how to [contribute to the plugin](CONTRIBUTING.md).

## 🙏 Credits
* Designed by Goosius
* Vibe Coding / Prototyping by Goosius
* Code Cleanup & Polishing by Goosius
* Code Reviewing on GitHub by Goosius
* Local Server Testing by XLNuggets
* Beta Testing by ? (***YOUR SERVER COULD BE CREDITED HERE!***)
* Thanks to the playerbase on EMC, whose enthusiasm for improving geopolitical mechanics inspired this plugin.
* Also, a huge thanks to the [TownyAdvanced](https://github.com/TownyAdvanced) team, whose years of dedicated work have made Towny the foundation of countless Minecraft communities, and without whom this add-on would not even be possible.

## 📜 Licence
* Spheres Of Influence For Towny is released under the [GNU General Public License v3.0](LICENSE).
