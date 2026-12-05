<p align="center"><img src="docs/wordmark.png" width="420" alt="CAP0"></p>

**CAP0** is a native Android digital-twin wardrobe: a Filament-rendered 3D fitting room, a two-angle garment scanner,
a Myntra/Ajio/Zara/H&M/Uniqlo wishlist simulator, a Gemini-powered stylist and a lookbook vault with a real wash cycle.

## Install on your phone

1. Open **[Releases](../../releases/latest)** on your phone and download `CAP0-vX.Y.Z.apk`.
2. Open it and allow *Install unknown apps* for your browser/files app when Android asks.
3. Updates install over the previous version (same signing key), so your closet is kept.

Every push to `main` is also built by GitHub Actions and smoke-tested on an emulator.

## What's inside

| Tab | What it does |
| --- | --- |
| `01 // STUDIO` | Full-bleed Filament PBR viewport (transparent over the Compose cyclorama), orbit / pinch / double-tap, eased `FRONT · BACK · 3/4 HERO · ACC ZOOM` flights, 360° turntable, body calibration (height, build, shoulders, finish), fit & drape (`TUCKED`, `OVERSIZED/REGULAR/SLIM`, `ZIPPED`, `CUFFED`), accessory snap-sockets, draggable wardrobe drawer with `MY CLOSET / WISHLIST / ALL MIX`, `READY TO WEAR` filter, swipe-to-wash / swipe-to-retire, layer stack + live cart total and `SAVE THIS FIT`. |
| `02 // SCANNER` | CameraX viewfinder with silhouette guides, `STEP 1 FRONT → STEP 2 BACK` (single angle for accessories), gallery import, ML Kit Subject Segmentation (offline) with a laser-sweep, Palette swatches and a live 3D UV-alignment preview with pinch/drag. |
| `03 // WISHLIST` | Paste or **share** a product link (or screenshot) from the Myntra app → OkHttp + Jsoup parse (Myntra pdpData → JSON-LD → OpenGraph → URL slug), background strip, UV mapping. *Closet Synergy Score*, try-on, mark purchased. |
| `04 // OUTSMART` | Gemini (Google AI Android SDK, JSON output; REST fallback) or the offline colour-harmony / silhouette engine. Excludes anything `IN WASH` or `RETIRED`. Editorial critique cards → load in 3D or save to vault. |
| `05 // VAULT` | Laundry basket with auto-wash wear counters, `WASH COMPLETE`, saved fits with status badges (`READY`, `IN WASH`, `WISHLIST ₹`, `ITEM RETIRED`, `REMOVED PIECE`), `LOAD IN 3D STUDIO`, `LOG TODAY'S FIT`, share, declutter candidates (90+ days), batch retire / delete with undo. |

### Gemini key (optional)

Paste a key from [Google AI Studio](https://aistudio.google.com/apikey) in **OUTSMART → ⚙**. It is stored only on the device.
Alternatively add a `GEMINI_API_KEY` repository secret and it is baked into CI builds. Without a key the offline engine runs.

## Stack

Kotlin 2.3 · Jetpack Compose (custom design system on Material 3) · Google Filament 1.71 + gltfio (PBR, IBL, soft shadows, SSAO, MSAA) ·
CameraX · ML Kit Subject Segmentation · Palette · OkHttp + Jsoup · Room · DataStore · Coroutines/StateFlow · Gemini Android SDK · Haze (backdrop blur) · Coil.

Themes (Settings → Theme): **Mono Gallery** (black / white / grey), **Liquid Glass** (frosted panels, lilac accent) and **Atelier** (warm bone, serif type, walnut mannequin). Each theme restyles the UI, the dock, the 3D lighting and the mannequin finish.

Fonts: Inter Tight, Space Grotesk, Instrument Serif, Plus Jakarta Sans, JetBrains Mono (SIL OFL, see `licenses/`).

## Project layout

```
app/src/main/java/com/cap0/studio
├── data/        Room schema (garments, saved fits, wear log), DataStore settings, repository, image store
├── domain/      colour math, offline stylist + closet synergy, saved-fit resolver
├── render/      Filament renderer, rig (body morphs), orbit camera, procedural studio IBL, Compose host
├── vision/      decoding, ML Kit segmentation + fallback, palette, UV atlas compositor
├── scraper/     storefront link importer
├── ai/          Gemini stylist
└── ui/          theme, components, Studio / Scanner / Wishlist / Outsmart / Vault
tools/
├── gen_avatar.py       procedural mannequin + garment shells → assets/models/cap0_avatar.glb + AvatarSpec.kt
└── vectorize_logo.py   brand artwork → vector drawables
```

The release keystore in `keystore/` exists so sideloaded updates keep installing over each other; replace it via the
`CAP0_KEYSTORE_*` environment variables if you ever publish publicly.

## Shipping a new version

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` and push to `main` (CI builds + runs the emulator smoke test).
2. On GitHub: **Releases → Draft a new release**, create tag `vX.Y.Z`, then **Publish**.
   The workflow builds the signed APK and attaches it to that release automatically (about 5 minutes).
