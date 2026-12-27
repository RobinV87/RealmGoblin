# RealmGoblin

World Genesis | 0.1.0-alpha.1

A native Android, local-first living-world simulator. Forge a seeded realm, advance time and explore an automatically maintained codex.

- Five factions and settlements, fifty starting characters.
- Food, population, wealth, stability, diplomacy and succession drive events.
- One active world, atomically saved and restored on launch.
- Manual inspiration tags affect generation. No account, internet permission or AI needed.
- One hundred years per advance, maximum 1,000 years.

Build with JDK 17, Android SDK 35 and Gradle 8.11.1:

    gradle :app:testDebugUnitTest :app:assembleDebug

Download the RealmGoblin-debug artifact from GitHub Actions. This is debug-signed; do not rely on prototype saves surviving a future change in signing certificate.

BookGoblin import, GoblinEngine integration, AI providers, maps, export and multiple worlds are deliberately deferred. See docs/ROADMAP.md.
