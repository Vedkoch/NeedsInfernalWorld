# Need's Infernal World

Volcanic wasteland experience for Paper (built against Paper API 26.3, Java 25).

## Build
```
gradle build          # or ./gradlew build after running `gradle wrapper`
```
Output: `build/libs/NeedsInfernalWorld.jar`. Needs JDK 25 and Gradle 9.1+.
Change the API version in `gradle.properties` (`paperVersion`) if you target another Paper build.
**Not compiled by the author** - see "Things to check" below.

## Biome support (what is real and what is simulated)
| Mode | What it is | Registered biome? |
|---|---|---|
| Generator world (`/infernal createworld <name>` or bukkit.yml `generator: NeedsInfernalWorld`) | Full custom terrain: volcanoes, craters, lava seas, caves. Biome comes from a datapack the plugin writes and registers via Paper's `DATAPACK_DISCOVERY` lifecycle event (no NMS). | **Yes, if the server accepts it.** `/infernal status` prints `REGISTERED custom biome ...` or `FALLBACK vanilla biome ...`. |
| Overlay on existing worlds (`worlds.overlay-worlds`) | Noise-defined regions; surface, vegetation, pools, ores, structures applied to NEWLY generated chunks only. | **No. Simulated.** Reported as `simulated region`. |

Effects/hazards/mobs/loot use one classifier (`RegionService`) that reports which of the above applies.
No NMS is used anywhere.

## Files (plugins/NeedsInfernalWorld/)
`config.yml` (world restrictions) · `biome.yml` · `generation.yml` · `structures.yml` · `resources.yml` · `effects.yml` · `messages.yml`
plus `datapack/` (generated; the biome JSON there is yours to edit, restart to apply).

## Commands (`/infernal`, alias `/iw`, perm `infernalworlds.admin`)
`reload` · `status` · `info` · `createworld <name>` · `tp <world>` · `ashfall start|stop` · `eruption`
Perm `infernalworlds.bypass` skips hazards/effects.

## Performance/safety notes
- One repeating task (every 10 ticks) for all effects; particles are per-player packets, capped per second, paused below `min-tps`.
- No entities spawned for effects. Custom mobs replace a natural spawn 1-for-1, capped per chunk.
- Generation is stateless/seed-hashed (safe for parallel chunk gen); all decoration writes stay inside their own chunk.
- Overlay work is queued and limited to `max-chunks-per-tick`.

## Things to check after your first compile/run
1. **Biome JSON schema.** Minecraft 1.21.11+/26.x moved sky/fog colours into an `attributes` map; `biome_template.json` follows that. If the log says the datapack failed, fix the JSON in `plugins/NeedsInfernalWorld/datapack/data/infernalworlds/worldgen/biome/`, and adjust `datapack.min-format/max-format` in `biome.yml`. Until it loads, worlds run in FALLBACK mode (and say so).
2. **Custom biome in a BiomeProvider** depends on the server accepting datapack biomes there; the plugin verifies at runtime rather than assuming.
3. **API drift.** If compile errors appear, the likely spots are `Particle.valueOf` (Util), `Registry.ENCHANTMENT/EFFECT` (Util), `ChunkData`/`LimitedRegion` calls, and Brigadier command registration. Each is a one-line fix.
4. Chest loot in generated structures uses `BlockState.update` on a `LimitedRegion`; if chests come out empty, tell me and I'll switch to lazy filling.
