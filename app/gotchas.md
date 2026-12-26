# Gotchas

Short notes on non-obvious traps in SunnahApp that are easy to break by accident.

## Release obfuscation & reproducibility

GitHub/IzzyOnDroid builds use the default `release` build type (`assembleRelease`) and keep `-dontobfuscate` in `app/proguard-rules-reproducible.pro` for byte-for-byte reproducibility. Play Store builds use the `play` build type (`assemblePlay` / `bundlePlay`) with full R8 obfuscation. Upload `app/build/outputs/mapping/play/mapping.txt` to retrace Play crashes.

- **`kotlinx.serialization`:** R8 full mode can strip `@Serializable` / `@SerialName` and serializer metadata on `play`. Keep the annotation/signature/serializer rules in `app/proguard-rules.pro`. Prefer `@SerialName` on persisted JSON fields, sealed subclasses, and enum entries.
- **Enum names:** Room converters, `valueOf`, and serialized models rely on enum constant names. Keep enum fields in `app/proguard-rules.pro`.
- **R8 rebuild drift:** Removing `android.r8.threadPoolSize=1` or the deterministic R8 JVM flags in `gradle.properties` (`com.android.tools.r8.deterministicdebugging`, `-XX:hashCode=3`) breaks reproducible `release` rebuilds.
- **APK determinism flags:** Removing `vectorDrawables { generatedDensities() }`, `isCrunchPngs = false`, `dependenciesInfo { includeInApk = false; includeInBundle = false }`, or `vcsInfo.include = true` from `app/build.gradle.kts` breaks reproducible builds.
- **New build types & protobuf:** Any new build type must have its `generate<Variant>Proto` output wired in `tasks.withType<KotlinCompile>` in `app/build.gradle.kts` (see `generatePlayProto`). Do not point `sourceSets.named("main")` at a single variant's generated proto directory — it causes duplicate classes across variants.

## Compression & factory deliverables (`xz-5`)

- **Do not replace `v1` `.pb.gz` files with XZ bytes:** Released `v1.0.0` clients only understand gzip. Only `v2` (`inventory/v2/manifest.json` and `SunnahAppInventory/translations/v2/`) uses `.pb.xz`.
- **Keep `noCompress += "xz"`:** Removing `androidResources { noCompress += "xz" }` in `app/build.gradle.kts` causes AGP to re-compress `.xz` assets with DEFLATE (wasted build time and slightly larger APK).
- **Use deterministic `xz -5 -T1 -c` (4 MB dict):** Preset `-6`+ doubles decompression RAM (8 MB vs 4 MB) on low-end devices for minimal size gain. Always pass `-T1` so factory outputs match Python `lzma.compress(raw, preset=5)` byte-for-byte.
- **Factory `spawnSync("xz", ...)` `maxBuffer`:** Uncompressed translation streams (e.g., `bn` ~56 MB) exceed Node/Bun's default 1 MB `maxBuffer`. Keep the explicit `maxBuffer` in `to_deliverable_v2.ts`.
- **Run `bun sync_inventory_v2.ts --check-only`** after regenerating v2 deliverables so `SunnahAppInventory`, `SHA256SUMS`, and `inventory/v2/manifest.json` never drift out of sync.

## Testing

- **`BundledSQLiteDriver` fails on Linux JVM unit tests** (`UnsatisfiedLinkError`). Test Room SQL migrations with `python3 scripts/test_user_db_migration.py` against `app/schemas/.../UserDatabase/*.json`.
