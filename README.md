# Mob Tactics

Auto chess (TFT / Auto Chess style) with Minecraft mobs. Fabric, Minecraft 26.3, **singleplayer**, client-side install only.
You play against 7 bots (8 players, last one standing wins).

## Quick start
1. Build with GitHub Actions (or `gradle build`) and put `mob-tactics-*.jar` in `mods/` together with Fabric API.
2. Enter a singleplayer world and stand on **flat, open ground** (the mod flattens about 21 x 16 x 9 blocks east of you and restores the terrain when the match ends; chests and other block data inside that area cannot be restored, so pick an empty spot).
3. Type `/tactics start`. The arena appears to the east. Press **G** (or `/tactics menu`) to open the board.

Commands: `/tactics start`, `/tactics menu`, `/tactics stop` (alias `/mt`). Key `G` can be changed in Controls.

## How a match works
* **Rounds**: round 1 and every 8th round after (9, 17, 25...) is a **carousel**; rounds 2-4 and every 6th round (6, 12, 18...) are **monster (PvE) rounds** that drop item components; all other rounds are PvP against another player (odd one out fights a ghost copy and takes no risk to the ghost's owner).
* **Planning phase (30 s)**: buy champions from the 5-slot shop, move them between the 9-slot bench and your half of the board, equip items, level up. Press *Fight now!* to skip the wait.
* **Combat**: units fight automatically in the 3D arena. Your units are green, enemies red. Each mob is a puppet driven by the simulation (mobs have their AI disabled, they cannot hurt you).
* **Damage**: the loser takes `2 + round/4` (max 8) plus the number of surviving enemy units. 100 HP. At 0 HP you are out. Placement is shown at the end.
* **Economy**: income = base (2-5) + interest (1 per 10 gold, max 5) + streak bonus (win or loss streaks of 2/4/5+ give 1/2/3) + 1 per PvP win. Reroll 2g, buy 4 XP for 4g. You also get 2 XP every round. Board size equals your level (max 9).
* **Merging**: 3 copies of the same champion automatically become one with +1 star (max 3 stars). Stats scale x1.8 per star. Items on merged units move to the new unit.
* **Items**: 8 basic components. Combine two to craft one of 36 items (click one component, then another in the items row, or click a component and then a champion that already holds a component). A champion holds up to 3 items.
* **Augments**: choose 1 of 3 at rounds 4, 11 and 19 (13 different augments).
* **Shop odds** follow your level (level 1-2: only 1-cost; level 9: up to 15% 5-cost). The champion pool is shared with all bots and finite (29 / 22 / 18 / 12 / 10 copies per champion for cost 1-5).
* **Combat rules**: 7 x 8 grid, 8-direction movement, ranged units attack from 3-4 cells. Mana fills from attacking and being hit; at full mana the champion casts its ability. Physical damage uses armor, magic damage uses magic resist. After 25 seconds a sudden-death bleed begins so fights always end.

## Origins and classes
| Trait | Type | Breakpoints | Effect (members only) |
|---|---|---|---|
| Undead | Origin | 2/4/6 | Lifesteal 10% / 20% / 35% |
| Nether | Origin | 2/4/6 | Attacks burn: 2% / 4% / 7% of target max HP |
| Ender | Origin | 2/3/4 | Dodge 15% / 25% / 40% |
| Illager | Origin | 2/3/4 | Spell power +30% / +60% / +100% |
| Wild | Origin | 2/4/6 | Attack speed +15% / +30% / +50% |
| Aquatic | Origin | 2/4 | Start with a shield: 150 / 400 |
| Warrior | Class | 2/4/6 | Armor +20 / +45 / +80 |
| Archer | Class | 2/4 | Attack damage +25% / +60% |
| Mage | Class | 2/4 | Spell power +25% / +60%, start mana +20 / +40 |
| Assassin | Class | 2/4 | Leap to backline, crit +20% / +40% |
| Guardian | Class | 2/4 | Damage reduction 15% / 30% |

## Champions (30)
| Cost | Champion | Origin | Class | Ability |
|---|---|---|---|---|
| 1 | Zombie | Undead | Warrior | Rotten Resolve (shield) |
| 1 | Skeleton | Undead | Archer | Arrow Rain (volley) |
| 1 | Piglin | Nether | Archer | Golden Bolt (bolt) |
| 1 | Pillager | Illager | Archer | Piercing Bolt (bolt) |
| 1 | Wolf | Wild | Assassin | Pounce (execute) |
| 1 | Endermite | Ender | Assassin | Warp Bite (bolt) |
| 1 | Turtle | Aquatic | Guardian | Shell Up (shield) |
| 1 | Frog | Aquatic | Assassin | Tongue Lash (stun) |
| 2 | Husk | Undead | Guardian | Sand Slam (stun) |
| 2 | Blaze | Nether | Mage | Fireball (blast) |
| 2 | Vindicator | Illager | Warrior | Axe Cleave (execute) |
| 2 | Spider | Wild | Assassin | Web Trap (stun) |
| 2 | Drowned | Aquatic | Archer | Trident Throw (bolt) |
| 2 | Magma Cube | Nether | Guardian | Molten Slam (blast) |
| 2 | Silverfish | Ender | Warrior | Swarm (frenzy) |
| 2 | Creeper | Wild | Mage | Detonate (blast) |
| 3 | Wither Skeleton | Undead | Assassin | Wither Strike (execute) |
| 3 | Hoglin | Nether | Warrior | Tusk Charge (stun) |
| 3 | Evoker | Illager | Mage | Fang Summon (blast) |
| 3 | Enderman | Ender | Assassin | Blink Slash (execute) |
| 3 | Polar Bear | Wild | Guardian | Maul (stun) |
| 3 | Guardian | Aquatic | Mage | Laser Beam (bolt) |
| 4 | Stray | Undead | Archer | Frost Volley (volley) |
| 4 | Piglin Brute | Nether | Warrior | Brutal Swing (execute) |
| 4 | Witch | Illager | Mage | Healing Brew (heal) |
| 4 | Shulker | Ender | Guardian | Shell Bunker (shield) |
| 4 | Axolotl | Aquatic | Mage | Regen Dance (heal) |
| 5 | Warden | Wild | Warrior | Sonic Boom (bolt) |
| 5 | Ravager | Illager | Guardian | Roar (stun) |
| 5 | Wither | Undead | Mage | Skull Barrage (blast) |

## Ability types
bolt (single-target magic hit), blast (area magic hit), heal (heals lowest-HP ally), shield (shield for self and adjacent allies), frenzy (attack speed for nearby allies), stun (damage + stun), volley (3 physical hits on the 3 nearest enemies), execute (big physical hit, 1.5x on targets under 40% HP). Spell power from items and traits scales all of them.

## Notes and limits
* Singleplayer only: the match runs on the integrated server. Closing the world abandons the match (stray mobs are cleaned up the next time you start one).
* The game logic is plain Java (`com.mobtactics.core`) with no Minecraft dependency. `tools/` contains headless simulations used to test it (`SimMain`, `Balance`, `Fuzz`).
* Items have stat effects only (no special item abilities). Bots follow simple heuristics.
