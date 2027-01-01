# FGA: Personal Order — maintenance

## Identity and coexistence

- Original upstream: https://github.com/Fate-Grand-Automata/FGA; see
  [upstream-base.txt](upstream-base.txt) for the last reviewed integration point.
- Fork: https://github.com/Type-KMT/FGA-PO. The initial upstream SHA is recorded
  independently of the fork's version number.
- Release ID `io.github.typekmt.fga.po`; Debug ID `io.github.typekmt.fga.po.test`;
  CI ID `io.github.typekmt.fga.po.debug`. Kotlin package/namespace remains upstream
  for minimal merge conflicts. The ShizukuProvider authority is based on the
  application ID, not the Kotlin package. No new provider is introduced.
- Android private preferences/cache remain app-specific. For shared storage,
  Personal Order uses a dedicated `FGA-PO` subfolder below the selected SAF directory
  (debug/test uses `FGA-PO-test`, CI uses `FGA-PO-ci`).
  Select an appropriate **parent** folder. Upstream files are not moved, imported,
  deleted or overwritten automatically. Do not point upstream FGA at the
  Personal Order subfolder.
- Existing flat JSON `.fga` battle config exports retain their upstream field
  types and keys; new command syntax is not guaranteed executable by older upstream
  versions. Storage grants are app-specific and must be selected again. Never
  include actual user battle configs or screenshots in public tests or reports.
- The former Play Core in-app update route is removed. Obtainium or a manually
  checked release may be considered only after the first signed release is approved.
  Existing screen reading, Accessibility and optional upstream root/Shizuku
  functionality remains distinct; fork additions do not extend root or Shizuku.

Automation may conflict with game terms or lead to account sanctions. Do not claim
otherwise. Do not introduce account collection, game-memory or process interaction,
VPN/CA, traffic modification, tracking, game protection bypass, or app auto-updates.

## Initial source provenance

- Based on upstream FGA commit
  [`dab8df3b7896adcbbb8577e93e5bca9ab20da987`](https://github.com/Fate-Grand-Automata/FGA/tree/dab8df3b7896adcbbb8577e93e5bca9ab20da987), MIT.
  The original [LICENSE](../LICENSE) and copyright notice
  `Copyright (c) 2017 Jerry Ho 何建霖` are retained.
- FGA-Modified v1.8.7 commit
  [`b70500e6b4388d3c382f8c001fefdf02b6841999`](https://github.com/puruuun/FGA-Modified/tree/b70500e6b4388d3c382f8c001fefdf02b6841999)
  was inspected as a behavioral reference only. Its MIT LICENSE records
  `Copyright (c) 2017 Jerry Ho 何建霖` and `Copyright (c) 2026 puruuun`.
  No Modified implementation code, icons or image assets were copied into the fork;
  no VPN, INTERNET permission, account collection, traffic interception or other
  Modified network functionality is introduced.
- Super Aoko's transformed-card image recognition and NP ownership identification
  remain unresolved. The strict selector does not establish that either recognition
  problem is solved; synthetic strict-card tests are not an Android or game-screen
  validation result.

## Verification

Use JDK 21 and the original Gradle wrapper with the original compile SDK/toolchain.
Do not downgrade the SDK or disable test/security requirements to make a build pass.

```sh
python3 -m unittest discover -s tools -p 'test_*.py' -v
./gradlew :scripts:test :app:testCiUnitTest :prefs:testCiUnitTest :app:compileDebugKotlin
./gradlew spotlessCheck
./gradlew lint
./gradlew :app:assembleRelease
python3 tools/verify_release_apk.py app/build/outputs/apk/release/app-release-unsigned.apk
```

Upstream Android lint uses `abortOnError=false`; a successful lint command alone
does not mean there are zero issues. Examine actual XML reports, review new
security/runtime issues, and report unresolved findings. APK checks use Android SDK
`apkanalyzer` and `apksigner`; inspect the merged/packaged manifest, existing permission
baseline, provider authorities and actual dependency graph. The Python manifest
guard is a targeted regression guard, not a complete vulnerability audit.

Actions fork enablement, default-branch change, “require lockfile” and other admin
settings require maintainer action/approval. The inherited `master` still contains
its original upstream workflow definitions. It is an upstream history reference,
not a branch to which this fork publishes changes. Do not dispatch inherited
workflows or push master. Before enabling Actions, review the active workflow on
the fork branch, switch default to main after approved integration, and explicitly
disable legacy workflows/review any existing runs. The workflow names are distinct
so the inherited `workflow_run` comment automation cannot follow the new verification.
Active CI runs only standard hosted runner commands and no unverified mutable Action
tags. The legacy workflows are manual-only, every job hard-skipped, and have no
credential inputs or script commands. The lockfile is unchanged because all original
`uses` sets were preserved in those inert jobs. The official extension is still
required for any change to those sets, including eventual retirement-file deletion.
The official gh-actions-lock v0.5.1 `--verify-local` confirmed complete coverage of
all six workflow files for the initial review candidate. Offline coverage does not
verify live reference reachability; `--verify` was not executed. Remove the retired
references only with an official regenerated and reviewed lockfile.

No workflow executes a release, publishes wiki/translations/comments, uploads APK
or mapping artifacts, or uses secrets.

## Upstream updates

Use an isolated clean clone. Only review and merge approved Draft PRs into `main`;
never force-push or push independent fork work to `master`. If the upstream remote is
not configured, add only the official read-only source:

```sh
git remote add upstream https://github.com/Fate-Grand-Automata/FGA.git
python3 tools/prepare_upstream_sync.py
```

The helper fetches the two approved remotes, verifies the previously recorded upstream
SHA is their common ancestor, checks for existing local/remote sync branches, stops
when sensitive permissions/security/build/CI/license paths changed, and prepares an
`upstream-sync/<sha>` local branch based on exact latest `origin/main`.
Before the initial Personal Order PR is merged, `main` may not yet have the
provenance file. If its SHA exactly matches upstream, the helper reports no
update without preparing a branch. If upstream has advanced, it stops until the
initial provenance is reviewed and present on `main`. A merge is
prepared with `--no-commit --no-ff`; conflicts remain untouched for review. Nothing
is pushed or committed by the helper. An equivalent update may already have an
open or closed PR: before pushing, inspect the fork's GitHub PR list for that branch
or upstream SHA and reuse or stop rather than duplicate it.

Review the actual merged diff including all manifests, external communication,
dependencies, permissions, license changes and CI settings against the previous
fork. A sensitive file change or unresolvable conflict requires individual review;
prepare the local branch from the reviewed origin/main and use an explicit,
reviewed merge only after the concern is resolved. If safe, update
`docs/upstream-base.txt` to the SHA incorporated in the original upstream history,
run all verification above and add regression tests as needed. Commit and push only
the isolated branch; open a Draft PR **base main**. Keep the old SHA and evidence in
history. Do not resolve security conflicts by accepting upstream wholesale.
No periodic job or automatic merge/sync is enabled.

## Unsigned release and handoff

The default independent version is `0.1.0` (code 1). CI is validation, not release
allocation. For each future distribution, first inspect the last approved release
record and choose a strictly larger integer versionCode. Specify the independently
allocated version through `FGA_PO_VERSION_CODE` and `FGA_PO_VERSION_NAME`; leave the
application ID unchanged. Never reuse an old release code or an upstream run
number merely because an upstream update was applied.

Build with `:app:assembleRelease`, then run the APK inspection command above.
Preserve the commit, build environment, dependencies, APK SHA-256, versionCode,
versionName, ABI list, debuggable status and merged manifest as release evidence.
No inherited signing key is used by this project; debug/test keys are disposable
and must not be used for distribution. Final release signing happens in a separate
maintainer-controlled environment with a new app-specific key only when expressly
approved. Never create, move, access, reuse or publish private distribution keys as
part of ordinary development. Keep signed and unsigned outputs clearly separated;
verify signed package, certificate fingerprint, checksum and version code before
any explicitly approved installation. Do not overwrite or uninstall existing apps
as a workaround. For future GitHub Releases/Obtainium updates, only expose the
approved signed APK and public checksum, with a stable package ID and key. No release,
signing, installation or public APK upload is triggered by the present setup.

## Reviewed upstream range through 653df9378302

The merge retains the eight upstream commits after `dab8df3b7896`. The recorded base
tracks reviewed ancestry, including these intentional differences from upstream.

| Upstream commit | Personal Order decision |
| --- | --- |
| `e550c9a0` (#2372) | Use explicit NP-type targets and keep legacy commands readable. Ordinary choices skip the details dialog. |
| `4d192b49` (#2373) | Stop the script, cancel preparation and wait for capture users before closing the display and leaving the foreground. Pause and ordinary script Stop retain capture. |
| `b18eaeb4` | Keep English in-game names in Vietnamese, with local maintenance only. |
| `a16337e3` (#2374) | Add an independent 1500 ms master menu delay, including the click wait, adjustable from 300 to 3000 ms in 50 ms steps. |
| `fac6b02d` (#2370) | Exclude the fastlane lockfile update. Publishing remains retired and verification does not use fastlane. |
| `c5a550a5` (#2375) | Merge Vietnamese and Korean updates, retaining fork strings and the Vietnamese next-turn label. |
| `ce90bfbf` (#2376) | Add Pearl of Genesis and Amber of Dark Seas with their two upstream images. Retain all 62 existing templates pending recognition validation. Exclude the material download and generation tooling. |
| `653df937` (#2368) | Keep the fork's visibility guard, which omits the run badge entirely while the play button is hidden. |
