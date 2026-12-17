# CLAUDE.md — packetevents (Beltaria fork)

Fork of retrooper/packetevents, kind 3 in `BELTARIA/claude-rules`: remote `upstream`, branch `beltaria`, version
`<upstream>-beltaria.N` in `gradle.properties` (`fullVersion`), tag `v<version>`. Base: upstream tag v2.14.0 (owner
decision 2026-12-17: patch the fork, do not move to 2.15.x).

- Build: `./gradlew :spigot:build`; the jar is `build/libs/packetevents-spigot-<version>.jar`. Tests live in
  `api/src/test` (the api test module depends on `:spigot`): `./gradlew :api:test`.
- Upstream Actions workflows are not ours and may not run (billing): run the build and tests locally.
- Release: no workflow builds ours; build the spigot jar at the tag and `gh release create` with it attached.
- Docs: each change goes in `BELTARIA.md` (French), upstream docs stay untouched.
- `PEVersionTask` accepts the `-beltaria.N` suffix; `PEVersions.CURRENT` stays the upstream number so plugins that
  check the packetevents version keep working.
- Fix lives in `PacketEventsEncoder.handleCompression` (spigot): never call `pipeline().names()` per packet; test
  `PacketEventsEncoderCompressionTest` counts pipeline copies.
