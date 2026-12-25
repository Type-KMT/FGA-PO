# Local Reorderable 3.1.0 patch

The Maven artifact previously used by the app is replaced, not supplemented. The Android application compiles the nine common Kotlin sources directly from its normal main source set for every variant. No binary, extra download, runtime service, app permission or additional library is introduced. Keep the existing version-catalog coordinate as the upstream reference and exit path. The app already provides the Compose UI/foundation, animation/runtime and coroutine APIs used by these sources. Do not load the Maven binary at the same time.

Source: [Calvin-LL/Reorderable v3.1.0, exact revision](https://github.com/Calvin-LL/Reorderable/tree/66de5751227c440bcdbd63acc94999231ed67487/reorderable/src/commonMain/kotlin/sh/calvin/reorderable). The upstream Android build has no Android-specific Kotlin/resources or nonempty consumer rules. Keep the original class and package names and copyright headers. Its Apache-2.0 [license](../app/src/main/assets/licenses/Reorderable-3.1.0.txt) ships in the APK. The project-wide MIT license does not replace it. Upstream has no separate NOTICE at this revision.

The gesture fix changes `ReorderableLazyCollection.kt`. A partially visible item's start callback can suspend in corrective scrolling. If the finger lifts in this interval, starting can otherwise finish *after* the drag has already stopped and leave the old item active. Track the per-handle start job (state, item key), cancel it on a new start and before ordinary stop cleanup. The fix doesn't change scroll distances, thresholds, layout, ordering or card choice. It applies to the shared collection drag handle. It does not establish that every report of a visual jump has the same cause.

Android Lint detected two `UnrememberedMutableState` errors in the vendored `ReorderableLazyList.kt`. Both derived orientation values are now remembered with their owning state as the key. A change of list state replaces the derived value, and a change of orientation within that state still updates the value. No lint suppression or input/scroll changes are involved. SHA-256 of this annotated file: `e6b99dce3cc60741974f3440c957c8677f2f85f10b5baca1e0b6687dcd5e3abd`.

## Provenance and removal

Official Git **blob IDs** below are for raw bytes (run `git hash-object FILE`); seven untouched Kotlin files and the license are byte-for-byte original. To reconstruct the changed file, apply the behavioral diff relative to the pinned upstream file, then add the FGA-PO change notice at the top. SHA-256 of the reviewed behavioral payload *before* this notice is `ac37fd0258e29ba60f18728032d7d0892a9fa1b3734ace22d6fa9649bc1b6f8f`; final annotated file is `a0c77be9d43032048be2bd985bea69fb2056424dc3ce6af8fa6190bb79a5c1fd`.

| File | Official Git blob |
|---|---|
| `DragGestureDetector.kt` | `b43ed7374660ea9268aba17755915e0b3a3c3bf5` |
| `ReorderableLazyCollection.kt` | `74b16daa54365662695be365c3386b77272ca3e5` |
| `ReorderableLazyGrid.kt` | `734062146d38dd1609baee8ebe9578cdcd02f771` |
| `ReorderableLazyList.kt` | `b88d51cffb051b2a23081031e9ffa4e60d0e33c4` |
| `ReorderableLazyStaggeredGrid.kt` | `310fb9d00221607e323c552a9e72820645fa4771` |
| `ReorderableList.kt` | `4e8ab8b2a3c27ccf70cddef5013a1a998ac247d0` |
| `Scroller.kt` | `ef61e724f6420d72fa665bbc50821131d311205b` |
| `draggable.kt` | `8ef42af6529370c334c34796fb547593df34c0c8` |
| `util.kt` | `6aa367627883b9c10f77d236f22f86bd95d4a362` |
| `LICENSE` | `261eeb9e9f8b2b4b0d119366dda99c6fd7d35c64` |

To update, first review the upstream release and its license/source inventory; do not silently replace the bundled source via an isolated catalog bump. When upstream fixes the early release race, test the official artifact alone: reinstate the catalog dependency, remove the local Kotlin directory and its exact Spotless exclusion, then retire this note and packaged license only after confirming the replacement's attribution arrangements. Keep all unrelated formatting, lint and security gates unchanged.

Verification for this patch: check an ordinary central drop, a first partially clipped item released during correction followed by dragging a different item, holding the clipped item until correction completes, and disposal/re-entry. Run the FGA app's compile, regression, release classpath, Spotless and lint checks and inspect the unsigned APK, including this license. Check a real Android card-priority row separately: save/restore the order, retry a second drag and watch for visual jumping. A desktop Compose fixture is evidence for the library's race, not Android-device confirmation.
