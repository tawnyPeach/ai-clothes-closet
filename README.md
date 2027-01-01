# AI Closet (v2.0)

An offline-first native Android wardrobe OS built with Kotlin, Jetpack Compose, Material 3, Room (v2 with automatic `1 → 2` migration), DataStore, Jetpack Glance, ML Kit Subject Segmentation, Open-Meteo weather/geocoding, and the Gemini Developer REST API (via Ktor + `kotlinx.serialization` so your locally stored API key works without a backend server). All wardrobe data, wear logs, feedback, and PNG cutouts stay privately on your phone.

## Features

### Closet (`ClosetScreen`)
- **Multi-Closet Sections & Capsules:** Switch between **Active Closet**, **Seasonal Box**, and **Wishlist**, with optional `capsuleTag`, `brand`, and `price` (live cost-per-wear) fields.
- **Frictionless Capture & Auto-Tagging (`+ Add Item`):** Take a photo (`TakePicture` via `FileProvider`) or pick multiple gallery images (`PickMultipleVisualMedia`). Uses `ImageDecoder` (API 28+, HEIC/EXIF/software `ARGB_8888`) with `BitmapFactory` fallback → ML Kit Subject Segmentation → Gemini Vision structured JSON tagging → sequential batch import with 4s delay and HTTP `429` exponential backoff.
- **Cutout Touch-Up Brush & Original Toggle:** Toggle any garment between its ML Kit cutout and saved original photo, refine edges with an interactive **Erase / Restore** finger brush canvas, or **Re-Tag with AI** anytime.
- **Search, Sort & Rediscovery:** Search by name, color, fabric, brand, or capsule; sort by *Newest*, *Most Worn*, *Least Worn*, or *Name A–Z*; filter by Category, Season, and Status; **Did Laundry** button resets all `IN_LAUNDRY` items; rediscovery nudge highlights unworn/forgotten pieces with 1-tap **Style It**.

### AI Stylist (`StylistScreen`)
- **Daily Outfits:** Weather-aware 3-outfit suggestions using only `CLEAN` and `WORN` active items, avoiding recently worn combinations, and adapting to your **Personal Style Memory** (notes + thumbs up/down feedback). Pin up to 3 **Anchor Pieces** (*"Style Around This"*).
- **Packing List Mode:** Search any destination via Open-Meteo Geocoding, pick trip duration (1–14 days) and vibe, and get a weather-informed minimal capsule with checkable items, day-by-day looks, and packing tips.
- **Flat-Lay Lookbook Canvas:** Bookmark AI outfits or build custom looks on a drag/pinch/rotate cutout board and save them to your Lookbook.
- **Morning Outfit Widget (Jetpack Glance):** Add the **Today's Outfit** home-screen widget to see weather + your top look with a 1-tap **Wear It** action.

### Insights & Gap Analyzer (`InsightsScreen`)
- **AI Wardrobe Gap Analyzer:** Audits your active wardrobe against local climate and style goals, producing a 0–100 **Versatility Score**, strengths, prioritized **Missing Essentials** (with real closet cutout thumbnails showing what pairs well + 1-tap **Add to Wishlist**), overrepresented areas to skip buying, and seasonal coverage notes — cached locally for offline viewing.
- **"Should I Buy This?" (Share Sheet + In-App):** Share any product image from Chrome/shopping apps directly to AI Closet (`ACTION_SEND`), or pick from gallery. Gemini checks for duplicates, lists matching owned pieces, estimates new outfits unlocked, gives a `BUY` / `CONSIDER` / `SKIP` verdict, and lets you save to Wishlist or Active Closet.
- **Wardrobe Stats & Wear Calendar:** Offline counts, category/season breakdowns, top colors, total wardrobe value & cost-per-wear, most-worn staples, rediscovery list, and a monthly outfit calendar.

### Settings (`SettingsScreen`)
- `GEMINI_API_KEY` stored locally in DataStore + **Test API Key** button.
- Model selector: `gemini-3.5-flash-lite` (default) or `gemini-3.8-flash`.
- **City Search** via Open-Meteo Geocoding alongside manual coordinates and presets (defaults to **Casablanca**: `33.5731`, `-7.5898`).
- **Personal Style Memory** notes, currency selector (`MAD`, `$`, `€`, `£`), and learned likes/dislikes management.
- **Backup & Restore (`.zip`):** Exports/restores Room DB + PNG cutouts (API key omitted) via Android's Storage Access Framework — works with both local storage and Google Drive.

## Architecture

```
app/src/main/java/com/aicloset/app/
├── data/
│   ├── ai/          # GeminiModels.kt, GeminiStylistService.kt (Gemini v1beta REST API via Ktor)
│   ├── local/       # Room v2 DB + MIGRATION_1_2, DAOs, SettingsDataStore, GarmentImageProcessor, ClosetBackupManager
│   ├── remote/      # OpenMeteoDto.kt, WeatherService.kt (Forecast + Multi-Day + Geocoding)
│   └── repository/  # ClosetRepository.kt
├── domain/
│   ├── model/       # Enums, UserSettings, WeatherSnapshot, OutfitSuggestion, Canvas/Widget/Brush models
│   └── usecase/     # ImportGarmentsUseCase, ClosetAnalyticsCalculator, StyleProfileBuilder
├── widget/          # MorningOutfitWidget, MorningOutfitWidgetReceiver (Jetpack Glance 1.1.1)
├── ui/
│   ├── closet/      # ClosetScreen, GarmentEditSheet, CutoutBrushDialog, ClosetViewModel
│   ├── stylist/     # StylistScreen, LookbookCanvasDialog, StylistViewModel
│   ├── insights/    # InsightsScreen, PurchaseCheckSheet, InsightsViewModel
│   ├── settings/    # SettingsScreen, SettingsViewModel
│   ├── navigation/  # 4-tab ClosetNavHost + ACTION_SEND Share Sheet host
│   └── theme/       # Material 3 light/dark theme tokens
├── AppContainer.kt
├── ClosetApplication.kt
└── MainActivity.kt
```

## Build, Upgrade & CI

### Upgrading from v1.0
Installing the v2.0 APK (`versionCode = 2`) over v1.0 keeps all existing garments and images intact via Room `MIGRATION_1_2`.

### GitHub Actions
Push to `main` or trigger **Build Debug APK** manually via `workflow_dispatch`, then download **`ai-closet-debug-apk`** from **Artifacts**.

### Local Build
```bash
./gradlew testDebugUnitTest assembleDebug
```
APK output: `app/build/outputs/apk/debug/app-debug.apk`.
