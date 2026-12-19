# Resource & Translation Delivery (v2 Architecture)

This document explains how SunnahApp distributes, updates, and imports translations and bundled hadith corpora while keeping **v1.0.0** working indefinitely.

---

## Quick Cheat Sheet

### "I changed X — what do I do?"
| Change | Bump | Command / Action |
|---|---|---|
| Fixed typos / updated text in a translation | `CONTENT_VERSIONS.<lang>` in `to_deliverable.ts` | Run `bun run deliverable` (if v1.0.0 needs it), then `bun run deliverable:v2 --write-manifest=...`. |
| Added a new optional section (e.g. `topics`) | `PACK_SECTIONS.<lang>.<name>` in `to_deliverable_v2.ts` | Add chunk `oneof` field (`15+`), regenerate bindings, handle in `BundleStreamImporter.kt`, run `bun run deliverable:v2`. |
| Added a brand-new language | Add entry to `TRANSLATION_META` in `to_deliverable_v2.ts` | Run `bun run deliverable:v2 --write-manifest=...`. No app update needed for v1.1+. |
| Updated bundled APK hadiths | `PREBUILT_HADITHS_VERSION` in `HadithHelper.kt` | Run `bun run deliverable`, then `bun run deliverable:v2 --mode=corpus`. |
| Rolled back a bad translation | Nothing | Point `url`, `size_bytes`, `sha256`, `version` in `inventory/v2/manifest.json` back to the previous `.pb.gz`. |
| Breaking `blocks_json` JSON change | `BLOCKS_VERSION` + `ResourceFormats.SUPPORTED_BLOCKS_VERSION` + `min_app_version` | Older apps abort **before** deleting DB rows (`APP_UPDATE_REQUIRED`). |
| Breaking protobuf layout change | `schema` (`STREAM_SCHEMA_VERSION`) + `min_app_version` | Create `v3` proto, register in `ResourceFormats`, publish under `translations/v3/`. |
| New container/framing format | `format` (`ResourceFormats`) + `min_app_version` | Wire importer branch in `TranslationDownloadWorker.kt`. |

### Why each version guard exists
- **`version` / `content_version`**: Monotonic release counter for a pack's content (drives `ur.v{N}.pb.gz` and update prompts).
- **`sections`**: Optional per-feature counters (empty `{}` for normal updates). Only use for new sections added after launch.
- **`format`**: Container/framing (`"pb_stream_v2"` = gzipped length-delimited protobuf stream).
- **`schema`**: Data layout inside that container (`2` = current `BundleEnvelope`). Additive fields/chunks do **not** bump `schema`.
- **`blocks_version`**: JSON structure version inside `hadith_contents.blocks_json` (which protobuf cannot validate). Checked before deleting existing DB rows.
- **`min_app_version` / `max_app_version`**: Android `versionCode` gate checked before downloading so users never waste bandwidth.
- **`PREBUILT_HADITHS_VERSION`**: Triggers re-import of bundled APK corpora on next launch.

### Copy-paste commands
```bash
cd /mnt/faisal/projects/HadithApp/HadithAppFactory/factory-scripts

# 1. Regenerate TS protobuf bindings (only after editing .proto)
bun run proto:deliverable

# 2. Build v2 streaming translations directly from INTERMEDIATE_ROOT + auto-update manifest.json
bun run deliverable:v2 -- \
  --output-dir=/mnt/faisal/projects/HadithApp/SunnahAppInventory/translations/v2 \
  --write-manifest=/mnt/faisal/ANDROID_PROJECTS/OSS/SunnahApp/inventory/v2/manifest.json

# 3. Build bundled APK corpora directly from INTERMEDIATE_ROOT
bun run deliverable:v2 -- \
  --mode=corpus \
  --output-dir=/mnt/faisal/ANDROID_PROJECTS/OSS/SunnahApp/app/src/main/assets/prebuilt-hadiths

# Or build both into sunnahapp_deliverable/out/v2/
bun run deliverable:v2 -- --mode=all
```

---

## 1. Architecture Overview

The delivery system is split into two isolated tracks:

| Track | App Versions | Manifest | Wire Format | Bundle Path |
|---|---|---|---|---|
| **v1 (frozen legacy)** | `1.0.0` (fallback for v1.1+) | `inventory/versions/resources_versions.json` | Single `sunnahapp.deliverable.v1.CorpusBundle` | `translations/{lang}.pb.gz` |
| **v2 (current)** | `1.1+` | `inventory/v2/manifest.json` | Length-delimited `sunnahapp.deliverable.v2.BundleEnvelope` stream | `translations/v2/{lang}.v{N}.pb.gz` |

```mermaid
flowchart LR
    subgraph Inventory["SunnahAppInventory"]
        V1M["inventory/versions/resources_versions.json"]
        V1B["translations/{lang}.pb.gz"]
        V2M["inventory/v2/manifest.json"]
        V2B["translations/v2/{lang}.v{N}.pb.gz"]
    end

    subgraph Apps["Clients"]
        OLD["App v1.0.0"]
        NEW["App v1.1+"]
    end

    OLD --> V1M
    OLD --> V1B
    NEW --> V2M
    NEW --> V2B
    NEW -. "fallback if v2 unreachable" .-> V1M
```

### Why v2 exists
- **Zero breakage for v1.0.0**: v1 files and `resources_versions.json` stay untouched.
- **Flat, low RAM on constrained phones**: `BundleStreamImporter` reads one small batch (`50` hadith content rows or `400` metadata rows) at a time via `parseDelimitedFrom` instead of loading the entire protobuf into memory.
- **Single download & atomic commit**: all translation tables (and future lightweight sections like `topics`) stay in one gzipped stream imported inside a single Room `withWriteTransaction`.
- **Smaller downloads**: streaming batches gzip ~8% smaller than the legacy monolithic v1 bundle.
- **Server-driven control plane**: new languages, URLs, rollbacks, `min_app_version` gates, checksums, and per-section update prompts are all controlled from `inventory/v2/manifest.json`.

---

## 2. Bundled Hadiths (Migrated to v2 Streaming)

Bundled hadiths (`app/src/main/assets/prebuilt-hadiths/{collection}/corpus.pb.gz`) now use the **exact same `sunnahapp.deliverable.v2.BundleEnvelope` streaming format** and are imported by [DatabaseHelper.kt](file:///mnt/faisal/ANDROID_PROJECTS/OSS/SunnahApp/app/src/main/java/com/alfaazplus/sunnah/helpers/DatabaseHelper.kt) via `importCorpusStream`.

- `deliverable/v1/deliverable.proto` and `CorpusBundleImporter.kt` have been **removed** from the Android app.
- The `v1` proto and `translations/{lang}.pb.gz` remain in `HadithAppFactory` and `SunnahAppInventory` so already-installed **v1.0.0** apps continue working untouched.
- Base corpus assets stream directly from `AssetManager` one batch at a time inside one Room write transaction (parent tables emitted before child tables: `collections → books → chapters → hadiths → dependents`).
- Asset re-imports are still triggered by bumping `HadithHelper.PREBUILT_HADITHS_VERSION`.

---

## 3. Repository Map

### `SunnahApp` (Android app)
| File | Responsibility |
|---|---|
| `app/src/main/proto/sunnahapp/deliverable/v1/deliverable.proto` | Frozen v1 schema (used by prebuilt assets & legacy fallback). |
| `app/src/main/proto/sunnahapp/deliverable/v2/deliverable.proto` | Streaming v2 `BundleEnvelope` schema. |
| `inventory/v2/manifest.json` | Canonical v2 manifest copied/published to `SunnahAppInventory`. |
| `inventory/versions/resources_versions.json` | Frozen v1 manifest for app `1.0.0`. |
| `app/src/main/java/.../api/models/ResourceManifest.kt` | `ResourceFormats`, `ResourceManifest`, `ResourcePack`, `InstalledPackState`. |
| `app/src/main/java/.../helpers/BundleStreamImporter.kt` | Streaming v2 importer, `blocks_version` check, typed `BundleErrorCode`. |
| `app/src/main/java/.../helpers/CorpusBundleImporter.kt` | v1 importer (prebuilt assets + v1 fallback). |
| `app/src/main/java/.../ui/utils/reader/TranslationVersionStore.kt` | Dual-key persistence (legacy `Int` + v2 JSON `InstalledPackState`). |
| `app/src/main/java/.../ui/utils/app/ResourceUpdateManager.kt` | Fetches/caches v2 manifest with automatic fallback to v1. |
| `app/src/main/java/.../ui/utils/reader/TranslationManager.kt` | `isUpdateAvailable` (checks `version` + `sections`), `requiresAppUpdate`. |
| `app/src/main/java/.../ui/utils/reader/TranslationUtils.kt` | Manifest-driven `getAvailableTranslations()` with built-in `en` + offline fallback. |
| `app/src/main/java/.../ui/utils/workers/TranslationDownloadWorker.kt` | Pre-download compatibility/storage gate, SHA-256 verification, format dispatch, atomic import. |

### `HadithAppFactory/factory-scripts`
| File | Responsibility |
|---|---|
| `sunnahapp_deliverable/sunnahapp/deliverable/v2/deliverable.proto` | Exact mirror of Android's v2 proto. |
| `sunnahapp_deliverable/gen/deliverable/sunnahapp/deliverable/v2/deliverable_pb.ts` | Generated TS bindings (`bun run proto:deliverable`). |
| `sunnahapp_deliverable/to_deliverable.ts` | Builds v1 base corpora and v1 translation bundles. |
| `sunnahapp_deliverable/to_deliverable_v2.ts` | Converts translation bundles to verified v2 streaming `.pb.gz` files and emits manifest JSON (`bun run deliverable:v2`). |

### `SunnahAppInventory`
| Path | Responsibility |
|---|---|
| `translations/{lang}.pb.gz` | Frozen v1 translation bundles (do not break for v1.0.0). |
| `translations/v2/{lang}.v{N}.pb.gz` | Immutable, versioned v2 streaming bundles. |

---

## 4. Common Workflows (How-To)

### A. Publish a translation content update (e.g. typo fix in Urdu)
1. Bump `CONTENT_VERSIONS.ur` in `to_deliverable.ts` and rebuild the v1 bundle (if you still want v1.0.0 users to receive the fix).
2. Run the single v2 command to build the new immutable file (`ur.v2.pb.gz`), verify it round-trip, and update `inventory/v2/manifest.json` automatically:
   ```bash
   cd /mnt/faisal/projects/HadithApp/HadithAppFactory/factory-scripts
   bun run deliverable:v2 -- \
     --input-dir=/mnt/faisal/projects/HadithApp/SunnahAppInventory/translations \
     --output-dir=/mnt/faisal/projects/HadithApp/SunnahAppInventory/translations/v2 \
     --write-manifest=/mnt/faisal/ANDROID_PROJECTS/OSS/SunnahApp/inventory/v2/manifest.json
   ```
3. *(Optional, only if v1.0.0 should also update)* Bump `translations.ur` in `inventory/versions/resources_versions.json` AND ensure `translations/ur.pb.gz` has the matching `content_version`.

> **Tip:** `sections` is intentionally empty (`{}`) for normal core updates — `version` alone handles them. Only add entries to `PACK_SECTIONS` in `to_deliverable_v2.ts` when shipping a new optional feature section (e.g. `{ ur: { topics: 1 } }`).

---

### B. Add a new resource section inside translations (e.g. Topics)
Because `BundleEnvelope` uses a `oneof` and `manifest.json` tracks `sections`:

1. **Proto**: Add a new message + `oneof` field number (`8+`) in `deliverable/v2/deliverable.proto` in **both** `SunnahApp` and `HadithAppFactory`. Never reuse or rename existing numbers.
   *(Note: `topic_translations = 7` is already reserved in v2!)*
2. **Regenerate bindings**:
   - Factory: `bun run proto:deliverable`
   - Android: `./gradlew :app:generateDebugProto`
3. **Factory**: Emit the new batch frames in `to_deliverable_v2.ts` and bump `sections.<name>` (e.g. `"topics": 1`) in both `BundleHeader.sections` and `manifest.json`.
4. **Android (new app version)**:
   - Handle the new `BundleEnvelope.ChunkCase` in `BundleStreamImporter.kt`.
   - Ensure `HadithImportDao.deleteTranslationData(lang)` also clears the new language-scoped table.
   - Check foreign keys (for example, `TopicTranslationEntity.topicId` references `TopicEntity.id`).
5. **Rollout**:
   - Older v1.1 apps safely skip the unknown/unwired chunk.
   - If you bump `sections.topics` **without** bumping `version` or `resources_versions.json`, v1.0.0 users are **never** prompted to download unused data, while v1.1+ users see one clean update prompt.

---

### C. Add a brand-new language (e.g. Indonesian `id`) — no app update needed
1. Generate `translations/v2/id.v1.pb.gz` (and optionally `translations/id.pb.gz` if you want it available to v1.0.0).
2. Add the new pack object to `inventory/v2/manifest.json`:
   ```json
   {
     "id": "id",
     "type": "translation",
     "label": "Indonesian",
     "native_label": "Bahasa Indonesia",
     "rtl": false,
     "is_coming_soon": false,
     "format": "pb_stream_v2",
     "schema": 2,
     "min_app_version": 1,
     "deprecated": false,
     "version": 1,
     "url": "translations/v2/id.v1.pb.gz",
     "size_bytes": 1234567,
     "sha256": "...",
     "sections": { "core": 1 }
   }
   ```
3. Publish the file and manifest. v1.1+ apps automatically list, download, verify, and import it.

*(Built-in English `en` is always prepended locally by `TranslationUtils.getAvailableTranslations()` and does not need to be in the manifest.)*

---

### D. Ship a breaking schema change or `blocks_json` change
1. **Never overwrite** existing `translations/v2/{lang}.v{N}.pb.gz` files.
2. For an **incompatible `blocks_json` change**: increment `blocks_version` in `BundleHeader` (and `ResourceFormats.SUPPORTED_BLOCKS_VERSION` in Android). Older builds reject it before deleting any DB rows (`BundleErrorCode.APP_UPDATE_REQUIRED`).
3. For a **breaking wire-format change**:
   - Create `sunnahapp/deliverable/v3/deliverable.proto`.
   - Add the new format/schema constants to `ResourceFormats` and wire a branch in `TranslationDownloadWorker`.
   - Publish new files under `translations/v3/...`.
   - Set `"min_app_version"` in `manifest.json` to the new app's `versionCode` (check `app/build.gradle.kts`). Older apps see **"Update app to download"** instead of wasting mobile data.

---

### E. Roll back a bad translation release instantly
Because URLs are immutable (`ur.v2.pb.gz`, `ur.v1.pb.gz`):
1. Edit `inventory/v2/manifest.json` to point `url`, `size_bytes`, `sha256`, `version`, and `sections` back to the previous known-good file.
2. Push the manifest. No file re-uploads or cache purges required.

---

### F. Update bundled prebuilt hadiths
1. Regenerate v1 `out/<collection>/corpus.pb.gz` with `bun run deliverable`.
2. Convert to verified v2 streaming assets directly into the Android app:
   ```bash
   cd /mnt/faisal/projects/HadithApp/HadithAppFactory/factory-scripts
   bun run deliverable:v2 -- \
     --mode=corpus \
     --input-dir=/mnt/faisal/projects/HadithApp/HadithAppFactory/factory-scripts/sunnahapp_deliverable/out \
     --output-dir=/mnt/faisal/ANDROID_PROJECTS/OSS/SunnahApp/app/src/main/assets/prebuilt-hadiths
   ```
3. Bump `HadithHelper.PREBUILT_HADITHS_VERSION` in the Android app so existing installs re-import on next launch.

---

### G. Add a large optional resource (e.g., tafsir, audio, long commentary)
Keep the single translation `.pb.gz` lean for low-end devices. For multi-MB optional downloads:
- Add a new `type` (e.g. `"tafsir"`) to `ResourcePackTypes` and list it as a separate entry in `inventory/v2/manifest.json`.
- Reuse the exact same `url`, `fallback_url`, `size_bytes`, `sha256`, `min_app_version`, and compatibility-gating model.

---

## 5. Manifest & Wire Reference

### `inventory/v2/manifest.json` fields
| Field | Required | Meaning |
|---|---|---|
| `manifest_version` | Yes | Manifest envelope version (currently `2`). |
| `id` | Yes | Unique pack/language code (`"ur"`, `"bn"`, `"fr"`, ...). |
| `type` | Yes | Pack category (currently `"translation"`). |
| `label` / `native_label` | Yes | Display names (`native_label` shown in UI when non-blank). |
| `rtl` | No | Whether the language is right-to-left (default `false`). |
| `is_coming_soon` | No | Renders badge and disables selection/download. |
| `format` | Yes | `"pb_stream_v2"` or `"pb_v1"`. Gated before download. |
| `schema` | Yes | `2` (stream) or `1` (legacy). Gated before download. |
| `min_app_version` | Yes | Minimum Android `versionCode` required. |
| `max_app_version` | No | Optional upper bound for retiring a legacy pack. |
| `deprecated` | No | If `true`, hidden from the active translation list and blocked from download. |
| `version` | Yes | Monotonic pack version integer. |
| `url` | Yes | Absolute URL (`https://...` or `ghraw://AlfaazPlus/SunnahAppInventory/master/...`). |
| `fallback_url` | No | Secondary URL tried if `url` fails. |
| `size_bytes` | Recommended | Used for accurate progress bars and 2× free-space pre-check. |
| `sha256` | Recommended | Lowercase hex SHA-256 verified before touching the database. |
| `sections` | Recommended | Map of section name → version (e.g. `{ "core": 1, "topics": 1 }`). |

### Stream framing (`pb_stream_v2`)
- Compression: gzip (detected automatically via magic bytes `0x1f 0x8b`).
- Record framing: standard protobuf length-delimited (`writeDelimitedTo` / `parseDelimitedFrom` — base-128 varint32 byte length followed by serialized `BundleEnvelope`).
- Ordering:
  1. Envelope #1 **must** be `BundleHeader` (validated before deleting existing DB rows).
  2. Remaining envelopes may be any batch type in any order; unknown chunk tags are skipped safely.

### Typed worker failure codes (`BundleErrorCode`)
- `app_update_required` — `min_app_version` or `blocks_version` is newer than this app build.
- `unsupported_format` — `pack.format` is not in `ResourceFormats.SUPPORTED_TRANSLATION_FORMATS`.
- `unsupported_schema` — `pack.schema` or `header.schema_version` is not supported.
- `checksum_mismatch` — downloaded file's SHA-256 did not match `manifest.json`.
- `insufficient_storage` — free space `< size_bytes * 2`.
- `corrupt_bundle` — missing header, empty stream, or malformed protobuf.
- `network_error` — HTTP/I/O failure.

---

## 6. Golden Compatibility Rules

1. **Never overwrite** a published `translations/v2/{lang}.v{N}.pb.gz` — always emit a new filename.
2. **Never break or remove** `translations/{lang}.pb.gz` or `inventory/versions/resources_versions.json` while v1.0.0 users exist.
3. **Never bump `v1.CorpusBundle.schema_version`** — v1.0.0 throws and fails all downloads if `schema_version != 1`.
4. **Never reuse proto field numbers** — mark removed fields/names with `reserved`.
5. **Always update `sha256` and `size_bytes`** together when updating `url` in `manifest.json`.
6. **Always persist local state only after Room commits** (already enforced in `TranslationDownloadWorker`).
7. **Always test changes against the Android build**:
   - `./gradlew :app:compileDebugKotlin`
   - `sha256sum translations/v2/*.pb.gz` matches `inventory/v2/manifest.json`.

---

## 7. Quick Verification Commands

```bash
# Regenerate v2 TS bindings in factory
cd /mnt/faisal/projects/HadithApp/HadithAppFactory/factory-scripts
bun run proto:deliverable

# Convert & verify v2 streaming bundles
bun run deliverable:v2 -- \
  --input-dir=/mnt/faisal/projects/HadithApp/SunnahAppInventory/translations \
  --output-dir=/mnt/faisal/projects/HadithApp/SunnahAppInventory/translations/v2

# Verify checksums match manifest.json
sha256sum /mnt/faisal/projects/HadithApp/SunnahAppInventory/translations/v2/*.pb.gz

# Verify Android compilation
cd /mnt/faisal/ANDROID_PROJECTS/OSS/SunnahApp
./gradlew :app:compileDebugKotlin --console=plain
```
