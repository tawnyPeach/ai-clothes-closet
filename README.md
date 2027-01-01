# AI Closet

An offline-first native Android wardrobe app built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, ML Kit Subject Segmentation, Open-Meteo weather, and the Gemini Developer REST API (called directly via Ktor + `kotlinx.serialization` so your locally stored API key works without a backend server). All wardrobe data and transparent PNG garment cutouts stay locally on your phone.

## Features

- **Frictionless Capture & Auto-Tagging (`+ Add Item`)**
  - Take a photo (`TakePicture` via `FileProvider`) or pick multiple photos from the gallery (`PickMultipleVisualMedia`).
  - On-device pipeline per image: EXIF rotation fix → resize to max `1024px` → ML Kit Subject Segmentation cutout (with automatic fallback to the original photo if segmentation fails) → save PNGs under `filesDir/garments/` → Gemini Vision structured JSON tagging → insert into Room.
  - Sequential batch import with a **4-second delay** between calls and **exponential backoff retry on HTTP `429`** to stay within Gemini free-tier rate limits.
- **Visual Closet Grid (`ClosetScreen`)**
  - 2-column `LazyVerticalGrid` displaying transparent PNG cutouts on subtle tonal cards with semantic status badges (`Clean`, `Worn`, `In Laundry`).
  - Horizontal filter chips for **Category**, **Season**, and **Status**.
  - Top bar **Did Laundry** button resets all `IN_LAUNDRY` items to `CLEAN` and zeroes `wearCount`.
  - Tap any item to open a bottom sheet to edit tags/colors, toggle laundry status, log a wear, or delete the item and its local files.
- **Weather-Aware AI Stylist (`StylistScreen`)**
  - Optional occasion/vibe input + quick presets.
  - Fetches live temperature and precipitation probability from **Open-Meteo** (free, no API key).
  - Queries Room for **only `CLEAN` and `WORN` items**, then asks Gemini for **3 complete outfits** (`outfitName`, `itemIds`, and 2-sentence `reasoning`).
  - Side-by-side garment cutout thumbnails with a 1-tap **Wear This Outfit Today** button that increments `wearCount` and automatically moves items to `IN_LAUNDRY` when `wearCount >= maxWearsBeforeWash`.
- **Settings (`SettingsScreen`)**
  - Paste and save your `GEMINI_API_KEY` locally in Jetpack DataStore (no keys hardcoded in GitHub).
  - Switch between `gemini-3.5-flash-lite` (default) and `gemini-3.8-flash`.
  - Configure default city and coordinates for Open-Meteo (defaults to **Casablanca**: `33.5731`, `-7.5898`).

## Architecture

```
app/src/main/java/com/aicloset/app/
├── data/
│   ├── ai/          # GeminiModels.kt, GeminiStylistService.kt (Gemini v1beta REST API via Ktor)
│   ├── local/       # Room DB, GarmentEntity, GarmentDao, SettingsDataStore, GarmentImageProcessor
│   ├── remote/      # OpenMeteoDto.kt, WeatherService.kt (Ktor + kotlinx.serialization)
│   └── repository/  # ClosetRepository.kt
├── domain/
│   ├── model/       # Enums, UserSettings, WeatherSnapshot, OutfitSuggestion
│   └── usecase/     # ImportGarmentsUseCase.kt
├── ui/
│   ├── closet/      # ClosetScreen, GarmentEditSheet, ClosetViewModel
│   ├── stylist/     # StylistScreen, StylistViewModel
│   ├── settings/    # SettingsScreen, SettingsViewModel
│   ├── navigation/  # ClosetNavHost (Bottom Navigation: Closet | Stylist | Settings)
│   └── theme/       # Material 3 light/dark theme tokens
├── AppContainer.kt
├── ClosetApplication.kt
└── MainActivity.kt
```

## Build & Install

### Option 1: GitHub Actions (No local Android Studio required)
1. Push this project to a GitHub repository on the `main` branch.
2. Open the **Actions** tab and select the latest **Build Debug APK** run (or trigger it manually via `workflow_dispatch`).
3. Download the **`ai-closet-debug-apk`** artifact, unzip `app-debug.apk`, and install it on your Android phone (API 26+).

### Option 2: Build locally
Requires JDK 17+ and the Android SDK (API 35).

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The APK is output to `app/build/outputs/apk/debug/app-debug.apk`.

## First-Run Setup
1. Open the app and go to **Settings**.
2. Paste your Google AI Studio `GEMINI_API_KEY` and tap **Save Settings**.
3. Return to **Closet**, tap **+ Add Item**, and import your first garments.
