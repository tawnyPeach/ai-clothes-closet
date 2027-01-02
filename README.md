# MyWardrobe (v3.0.0) — Offline-First Native Android Wardrobe & Stylist

A complete, offline-first native Android wardrobe and AI stylist app built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room v3 (KSP)**, **WorkManager**, **Jetpack Glance Widgets**, **DataStore**, **ML Kit Subject Segmentation**, **Open-Meteo Weather & Geocoding**, and the **Gemini Developer REST API** (BYOK — no backend server required).

All photos, transparent cutouts, wardrobe history, wear logs, and API settings stay strictly local on your device.

## What's New in v3.0.0 (Editorial Redesign, Rebrand & Glassy Widget)
- **Editorial Wardrobe UI/UX:** Faithful implementation of the calm luxury editorial design system featuring warm alabaster (`#F8F7F4`) and charcoal dark (`#141413`) surfaces, bundled **Playfair Display** serif headings & **Albert Sans** body typography, crisp `1dp` hairline cards, underline sub-tabs, floating pill bottom navigation, `3:4` studio garment cards with status dots, and clean Filter/Sort modal sheet.
- **Rebranded to MyWardrobe & Modern Monogram Logo:** Updated app name, notifications, share-card branding (`MYWARDROBE` editorial PNG flat-lays), and new minimalist architectural hanger + geometric `M/W` adaptive icon (with Android 13+ monochrome themed layer). Keeps `applicationId = "com.aicloset.app"` unchanged for seamless zero-data-loss upgrades.
- **Glassy Morning Outfit Widget:** Rebuilt Jetpack Glance widget with translucent frosted-glass light/dark surfaces, subtle luminous borders, editorial serif outfit titles, weather pill, equal-width studio garment tiles, and custom full-pill **Wear Today** / **Stylist →** buttons.
- **Redesigned Garment Detail, Stylist & Insights:** Hero studio canvas with floating `Cutout | Original` pill & brush icon, circular color-swatch dots with ink selection ring, 2×2 editorial outfit collage cards, typographic 3-column Insights Overview stats, muted sage Wardrobe Score bar, and crisp Wear Calendar dots.

## What's New in v2.1.2 (Background Import Reliability Fix)
- **Foreground Service (`dataSync`) + Expedited Work:** Promotes `BatchImportWorker` to a proper `dataSync` foreground service so Android won't stall or kill multi-photo imports when you switch apps or lock your phone.
- **Per-Item Checkpointing & Safe Resume:** Saves progress after each garment so OS preemption resumes cleanly from remaining photos instead of failing with a missing queue file; uses a separate completion notification ID and plain-text manifest.
- **Direct `file://` Decoding & Smart Work Observation:** Decodes staged files directly via `File`/`FileInputStream`, uses `REPLACE` when idle, tracks the exact enqueued work ID, handles `BLOCKED` state, and adds a 1-tap **Notify** opt-in button on Android 13+.

## What's New in v2.1.1 (True-Color Accuracy Fix)
- **Zero Pixel Color Editing:** Completely removed the v2.1.0 gray-world white-balance and dark-garment exposure boost so your original and Gemini/Nano Banana studio photos keep **100% untouched colors** (Studio Grey Cards is purely a UI display backdrop).
- **Neutral-Grey Dual-Image + Pixel Telemetry Tagging (`temperature = 0.0`):** Sends each unmodified cutout flattened onto a neutral `#C8CCD0` mid-grey JPEG plus the unmodified original photo for lighting context, along with on-device interior-pixel RGB/undertone measurements and a nuanced fashion color prompt (distinguishing *Taupe, Greige, Warm Grey, Slate, Charcoal, Cream, Beige, Camel, Navy, Olive, Sage, Burgundy*, etc.).
- **Bulk Re-Tag AI & Original Color Restore:** Long-press any cards in Closet and tap **Re-Tag** to restore exact RGB pixels from `originalImagePath` (fixing any previously washed-out v2.1.0 cutouts) and re-tag colors sequentially with Gemini.
- **1-Tap Fashion Color Swatches:** Pick nuanced shades right inside `GarmentEditSheet` — updates both `primaryColor` and the matching color word in the item's title.

## What's New in v2.1
- **Lifetime Wear Count (Bug Fix):** Added `totalWearCount` via zero-data-loss Room `MIGRATION_2_3`. Tapping **Did Laundry** resets `wearCount` (since wash) without wiping **Cost-Per-Wear**, **Most Worn**, or **Needs Rotation** stats.
- **Free On-Device Studio Look:** Neutral studio grey garment stages (`#ECEEF0` light / `#242629` dark) with soft contact shadows (zero color distortion on cutouts).
- **Aligned Cutout Touch-Up (Bug Fix):** Cutout and original photo are cropped with the exact same foreground bounding box (`36px` margin). `CutoutBrushDialog` locks to the cutout aspect ratio with a transparency checkerboard and includes a **Re-align** button for older v1/v2 garments.
- **Offline Manual Add, Attach/Replace Photo & Copy Studio Prompt:** Add items 100% offline with zero API key needed, attach or replace photos (e.g., turning Gap Analyzer wishlist items into real pieces), or copy a tailored e-commerce studio prompt in 1 tap.
- **Background-Safe Batch Imports (`WorkManager`):** Multi-photo gallery imports and multi-image shares (`ACTION_SEND_MULTIPLE`) are staged safely on disk and processed sequentially with notifications and a Cancel button.
- **Multi-Select Bulk Actions:** Long-press any card in Closet to bulk move between Active / Seasonal Box / Wishlist, mark Clean or Laundry, or delete.
- **Wear Calendar Logging & Planning:** Single-item **Log Wear** now records on the Calendar. Add past/today outfits or **Plan Ahead** future looks from Saved Looks or Active items, mark planned looks worn, and delete entries with confirmation.
- **Hardened Backup & Restore:** Restore now requires a confirmation dialog, extracts & validates `backup.json` in a temp cache directory before touching live files or Room DB, and cleans up orphaned old PNGs.
- **Smarter Adaptive Morning Widget:** Day/night colors, up to 3 garment thumbnails, plus optional daily `WorkManager` auto-refresh and morning notification that automatically promotes today's planned Calendar look.
- **Flat-Lay Lookbook Previews & PNG Share:** Saved collage cards render live miniature flat-lays; share crisp **1080×1350** studio-grey outfit cards via the Android share sheet.
- **Quality-of-Life:** **Light / Dark / System** theme toggle, **Use GPS** current-location lookup (`LocationManager` + `Geocoder`), geocoding fallback for spellings like `"Marrakech"`, and an **R8-minified Release APK** built alongside the Debug APK.

*(Zero data loss: upgrades seamlessly over v1.0/v2.0 installs with `MIGRATION_1_2` and `MIGRATION_2_3`.)*

## CI / Installing the APK
GitHub Actions runs on every push to `main` and builds two artifacts:
1. **`ai-closet-debug-apk`** (`app-debug.apk`) — primary upgrade APK compatible with earlier debug installs.
2. **`ai-closet-release-r8-apk`** (`app-release.apk`) — R8-minified & resource-shrunk release build signed with the debug key for fast, compact installs.

Download the artifact from the Actions tab, unzip, and install on your Android phone (Android 8.0 / API 26+).

## Local Build & Tests
```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

## Architecture
- `data/local/`: Room v3 DB (`ClosetDatabase`, `GarmentEntity`, `OutfitHistoryEntities`), `SettingsDataStore`, `GarmentImageProcessor`, `OutfitShareRenderer`, `ClosetBackupManager`, `DeviceLocationHelper`
- `data/remote/`: Open-Meteo current/multi-day weather + fallback Geocoding (`WeatherService`)
- `data/ai/`: Direct Ktor REST Gemini client (`GeminiStylistService`) with exponential backoff on HTTP `429`
- `data/worker/`: `BatchImportWorker`, `MorningWidgetRefreshWorker`
- `domain/`: Enums, models, `ClosetAnalyticsCalculator`, `StyleProfileBuilder`, `ImportGarmentsUseCase`
- `widget/`: Jetpack Glance `MorningOutfitWidget` & `MorningOutfitWidgetReceiver`
- `ui/`: Compose Material 3 screens (`Closet`, `Stylist`, `Insights`, `Settings`), `StudioGarmentStage`, `ManualAddGarmentSheet`, `CutoutBrushDialog`, `LookbookCanvasDialog`, `PurchaseCheckSheet`
