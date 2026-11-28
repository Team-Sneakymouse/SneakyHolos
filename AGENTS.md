# Agent instructions

<!-- BEGIN TEAM-POLICY MANAGED BOOTSTRAP -->
This project follows the Team-Sneakymouse development policy, kept in a sibling checkout that `.team-policy/pointer.json` names.

The policy root is the first `local_candidates` path in the pointer, resolved from this project's root, that exists. If none exists, clone the pointer's `remote` into the first candidate with the developer's Git credentials and say so. Before implementation work (not for read-only investigation), run `git fetch` in the checkout, then fast-forward it to `origin/<track_branch>` if it is behind and clean; if the fetch fails or local changes block the fast-forward, report it and ask.

Before implementing, read `<policy-root>/README.md`. It is the policy index and says which documents apply to which kind of change. If the policy root can't be resolved or read, stop and report that instead of working from memory or another copy.

Build commands, architecture facts and recorded local exceptions in this file are authoritative for this repository. Where this file and the policy require incompatible actions, say so before expanding the work. Running checks and writing tests are separate decisions: a source edit does not by itself require a new test.
<!-- END TEAM-POLICY MANAGED BOOTSTRAP -->

## Project facts

- A library, not a plugin: consumers shade it (SneakyMannequins bundles it unrelocated; SneakyMobile, SneakyDancing and SneakyBridgeCrew shade it, SneakyMobile relocated). So several copies can run on one server at once. Never share anything between copies through fixed names or numbers: entity ids come from the server's counter (`Bukkit.getUnsafe().nextEntityId`), and the Netty handler name is `sneakyholos_listener/<owner>` (`HoloHandler262(owner)`).
- Public API is called from Java plugins (SneakyMobile): new API takes `fun interface`s, `java.util.function` types, `@JvmOverloads` / `@JvmField`, never Kotlin function types.
- `HoloHUD` is the mannequin HUD (faces the viewer around a fixed origin). `HoloPanel` / `HoloWheel` are the eye-anchored panels; `HoloController.openPanel` runs them.
- Shipping a change: push `main` (CI publishes `sneakyholos:<yyyy.MM.dd>-<hash12>`), bump SneakyMannequins' pin (HoloUX-Workspace/AGENTS.md), then the other consumers' pins (SneakyMobile's `sneakyHolosVersion`).
