# NagMinder

A personal Android app (Kotlin, Jetpack Compose) that keeps reminding until a repeating task is done. An alert that
doesn't fire is the one failure that matters.

## Commands

- `./gradlew test`: unit tests
- `./gradlew assembleRelease`: signed APK

Both need the Android SDK, which downloads from `dl.google.com`.

## Main rules

- **Pushing a new `version.txt` to `main` publishes a public release.** Ask the owner before pushing to `main`.
- Never replace `app/release.keystore`. Updates signed with another key can't install over the app.
- When a decision changes, update its file in `docs/spec/` in the same commit as the code.
- Write each rule in one place and link to it.
- Add no library unless a feature can't be built without one.
- The repository is public: no personal details, and no keys other than the release key already here.
- Match the code around you: a KDoc on public functions, comments only for the why, lines up to 120 characters, and
  `else` and `catch` on a new line.
- When an AI makes the same mistake twice, add the rule where it would have seen it, or better, a test that catches it.

## Code graph

[CodeGraph](https://github.com/colbymchenry/codegraph) can answer "what calls this" and "what breaks if I change it" with
its `codegraph_explore` tool. `.mcp.json` sets it up, and its index stays on your machine.

- If there is no `.codegraph/` folder, build the index first:
  `CODEGRAPH_TELEMETRY=0 npx -y @colbymchenry/codegraph@1.6.7 init --local-only --yes`
- Search the code too before you rely on it. It misses calls made through `context.engine`, such as the ones in
  `AlertReceiver.kt`.

## Where to look

- [SPEC.md](SPEC.md): what the app does, and which file covers each topic
- [TODO.md](TODO.md): open work
- [README.md](README.md): installing, updating, versions and releases
- `app/src/main/java/com/nagminder/app/CLAUDE.md`: rules for the app code
- `.claude/agents/reviewer.md`: run it on a change before it goes to `main`
