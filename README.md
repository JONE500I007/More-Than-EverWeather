# More Than EverWeather

Minecraft 26.4 mod for Fabric, Forge and NeoForge.

| Folder | Contents |
| --- | --- |
| `common/` | Code, assets, data and mixins shared by every loader |
| `fabric/`, `forge/`, `neoforge/` | Entrypoint and metadata of each loader |
| `buildSrc/` | Shared Gradle build logic |
| `gradle.properties` | Mod info and all versions |

Mod id: `more-than-everweather` on Fabric, `more_than_everweather` on Forge and NeoForge (they do not allow `-`).
Assets, data and registry ids use the `more-than-everweather` namespace on every loader.

## Commands

- Build everything: `./gradlew build` (jars are in `<loader>/build/libs/`)
- Run the game: `./gradlew :fabric:runClient`, `:forge:runClient` or `:neoforge:runClient`
- Test the wind, and dust and snow in a thousand random worlds: `./gradlew :common:test` (add `-Pworlds=1000` for ten thousand)
- Test in a real world (opens the game, screenshots go to `fabric/build/run/clientGameTest/screenshots`): `./gradlew :fabric:runClientGameTest` (add `-Ptest=plants`, `-Ptest=clouds`, `-Ptest=sky` or `-Ptest=weather` for only one part, `-Ptest=speed` to compare frame rates, or `"-PwithMods=sodium.jar;iris.jar"` to test with other mods)

## Commands in the game

- `/weather drizzle|storm|cloudy|overcast [duration]`, next to `clear`, `rain` and `thunder` of the game. A storm is a blizzard where it snows.
- `/wind` tells the wind. `/wind set <percent>`, `/wind speed <blocks per second>` and `/wind direction <direction>` set it, and `/wind auto` lets it follow the weather again.

## License

MIT, see [LICENSE](LICENSE).
