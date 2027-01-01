# Ads Guide — Music Player

This document lists every screen in the app, which ad is shown there, and which screens stay clean.

Ads currently use **Google test IDs**. Replace them with your own IDs before Play Store upload.

---

## 1. Ad types used in this music app

| Ad type | What it looks like | Used for | Not used for |
|---|---|---|---|
| **App Open** | Full-screen ad when the app starts | After Splash | Mid-song, or while the user is using a screen |
| **Native (Small / Medium / Drawer)** | Looks like part of the screen (icon, title, image, button) | Intro, browse lists, drawer, Settings, cutter lists | Over player controls |
| **Banner (Adaptive)** | Thin strip | Helper is ready in `BannerAdManager` | Not placed next to the mini player or bottom tabs |
| **Interstitial** | Full-screen ad between screens | After cutter save, when leaving Equalizer, with a 3-minute gap | Every tap, every song change, first screen after splash, leaving Intro |
| **Rewarded** | User watches to unlock something | Not added — there is no optional premium unlock | Blocking basic play / pause / skip |

**Rules followed**

1. No ad on **Now Playing**, **Lyrics**, the mini player, the cutter editor, or dialogs.
2. No interstitial on song change or tab tap.
3. Interstitials wait at least **3 minutes**.
4. App Open and Interstitial are not shown one after another on the same launch. Leaving Intro does not show an interstitial.
5. While music is playing, browse screens use **Native**. Full-screen ads appear only after a finished task (cutter save, equalizer close).
6. Test with Google test IDs. Replace them before Play Store upload.
7. Show ads only after consent (UMP / GDPR) if you publish in the EEA, UK, Switzerland, or any other region whose AdMob message requires it.
8. Show a screen ad only when that screen has data. Empty, permission, and no-result states stay without an ad.

---

## 2. What is in this project

| File | Purpose |
|---|---|
| `app/src/main/res/values/ads.xml` | AdMob IDs |
| `app/src/main/AndroidManifest.xml` | AdMob App ID meta-data |
| `ads/AdsConfig.kt` | Timeouts, intro native size, 3-minute interstitial gap |
| `ads/ConsentManager.kt` | Gathers GDPR / regional consent with Google UMP |
| `ads/AdsManager.kt` | Starts the AdMob SDK after consent allows ads |
| `ads/AppOpenAdManager.kt` | Loads and shows App Open ads |
| `ads/NativeAdManager.kt` | Loads native ads |
| `ads/NativeAdSlot.kt` | Places a native ad in a layout |
| `ads/NativeAds.kt` | One-line helper to show a native ad |
| `ads/NativeAdSize.kt` | Small / Medium / Big / Drawer |
| `ads/BannerAdManager.kt` | Adaptive banner helper (not placed next to bottom controls) |
| `ads/InterstitialAdManager.kt` | Preloads and shows interstitials with a time gap |
| `layout/view_native_ad_small.xml` | Small native layout |
| `layout/view_native_ad_medium.xml` | Medium native layout |
| `layout/view_native_ad_big.xml` | Big native layout |
| `layout/view_native_ad_drawer.xml` | Stacked drawer native layout |

**Current IDs** (`ads.xml`) — Google test IDs:

- App ID: `ca-app-pub-3940256099942544~3347511713`
- App Open: `ca-app-pub-3940256099942544/9257395921`
- Native: `ca-app-pub-3940256099942544/2247696110`
- Banner: `ca-app-pub-3940256099942544/6300978111`
- Interstitial: `ca-app-pub-3940256099942544/1033173712`

When you have your own AdMob account, replace all of these.

To change the intro native size, edit `AdsConfig.INTRO_NATIVE_SIZE` (`SMALL`, `MEDIUM`, or `BIG`).

To turn ads off for testing: `AdsConfig.ENABLED = false`.

---

## 3. Screen-by-screen status

Status:

- **Done** = implemented and checked on the phone
- **Skipped** = left out on purpose because the placement is not safe
- **Do not** = no ad on that screen

### 3.1 Launch and onboarding

| Screen | File | Ad | Size / type | When | Status |
|---|---|---|---|---|---|
| Splash | `SplashActivity` | **GDPR / UMP**, then **App Open** | Consent form if required, then full-screen ad | Consent is gathered first. The form appears only in regions that require it. With internet off, splash waits and uses the saved choice when the update cannot run. App Open loads only when ads are allowed. If consent or the ad fails, go next. | **Done** |
| Language | `LanguageActivity` | **Native** | Big | Bottom of the language screen | **Done** |
| Permission | `PermissionActivity` | **Native** | Medium | Bottom of the first-run screen | **Done** |
| Theme | `ThemeSetupActivity` | **Native** | Medium | Bottom of the first-run screen | **Done** |
| Intro 1 | `IntroActivity` page 0 | **Native** | Medium | Bottom of the page | **Done** |
| Intro 2 | `IntroActivity` page 1 | **Native** | Medium | Bottom of the page | **Done** |
| Intro 3 | `IntroActivity` page 2 | **Native** | Medium | Bottom of the page | **Done** |
| Skip / Next on last intro | `IntroActivity.openHome()` | **None** | — | App Open already ran. An interstitial here would stack two full-screen ads. | **Skipped** |

App Open: `SplashActivity` waits for load → show → on close or fail → Language / Permission / Theme on first run, otherwise `IntroActivity` or `MainActivity`.

Intro Native: `IntroActivity` via `NativeAdSlot`. Each intro page loads its own ad.

---

### 3.2 Main tabs (inside `MainActivity`)

Native ads sit in the browse content. They do not cover Play / Next or the tab icons. A banner is **not** placed above the mini player or bottom tabs.

| Screen | File | Ad | Status |
|---|---|---|---|
| Home | `HomeFragment` | **Native Medium** after the action row, only when songs are listed | **Done** |
| Home search results | `HomeFragment` search | **None** while searching | **Done** |
| Songs | `SongsFragment` | **Native Small** under search, only when songs are listed | **Done** |
| Album list | `AlbumFragment` | **Native Medium** under search, only when albums are listed | **Done** |
| Playlist list | `PlaylistFragment` | **Native Small** under search, only when playlists are listed | **Done** |
| Artist list | `ArtistFragment` | **Native Medium** under search, only when artists are listed | **Done** |
| Radio (optional tab) | `RadioFragment` | **Native Medium** under the title | **Done** |
| Import (optional tab) | `ImportFragment` | **Native Small** under the import card | **Done** |
| Banner above bottom panel | `MainActivity` | **None** | **Skipped** — too close to mini player and tabs |

---

### 3.3 Detail screens

| Screen | File | Ad | Status |
|---|---|---|---|
| Album detail | `AlbumDetailScreen` | **Native Medium** between Play All and the song list, only when songs are listed | **Done** |
| Artist detail | `AlbumDetailScreen` (artist mode) | Same as Album detail | **Done** |
| Playlist detail | `PlaylistDetailScreen` | **Native Small** under the header, only when the playlist has songs | **Done** |
| Queue dialog | `PlayerDialogs.showQueue()` | **None** | **Do not** |
| Song options sheet | `SongDialogs` | **None** | **Do not** |
| Add to playlist dialog | `SongDialogs.showAddToPlaylist` | **None** | **Do not** |

---

### 3.4 Player screens — kept clean

| Screen | File | Ad | Status |
|---|---|---|---|
| Mini player | `view_mini_player.xml` | **None** | **Do not** |
| Now Playing (all themes) | `NowPlayingScreen` | **None** | **Do not** |
| Lyrics tab | `NowPlayingScreen` lyrics page | **None** | **Do not** |
| Sleep timer dialog | `PlayerDialogs.showTimer()` | **None** | **Do not** |
| Lyrics editor | `PlayerDialogs.showLyricsEditor` | **None** | **Do not** |
| Volume / seek | player controls | **None** | **Do not** |

Rewarded ads are not added. Basic play stays free.

---

### 3.5 Drawer and extras

| Screen | File | Ad | Status |
|---|---|---|---|
| Side drawer | `DrawerScreen` | **Native Drawer** under the logo, above Home | **Done** |
| Mp3 cutter menu | `CutterActivity` menu | **Native Medium** under Songs / Album / Playlist / Artist | **Done** |
| Cutter song / album / playlist / artist lists | `CutterActivity` lists | **Native Small** at the top, only when the list has items | **Done** |
| Cutter editor (waveform) | `CutterActivity` editor | **None** | **Do not** |
| Save File dialog | cutter save dialog | **None** | **Do not** |
| My Creation list | `CutterActivity` creations | **Native Small** at the top, only when clips are listed | **Done** |
| After Done → clip saved | after save succeeds | **Interstitial**, then My Creation | **Done** (wired; same manager as Equalizer) |
| Equalizer | `EqualizerActivity` | **None** on the screen. **Interstitial when leaving** | **Done** |
| Settings main | `SettingsActivity` MAIN | **Native Medium** fixed at the bottom, outside the scroll | **Done** |
| Look and feel | LOOK | **None** | **Do not** |
| Now playing settings | NOW_PLAYING | **None** | **Do not** |
| Audio | AUDIO | **None** | **Do not** |
| Personalize | PERSONALIZE | **None** | **Do not** |
| Settings dialogs | `SettingsDialogs` | **None** | **Do not** |
| Notification settings | system screen | **None** | **Do not** |
| Backup / About dialogs | Settings | **None** | **Do not** |
| No Internet dialog | `NoInternetDialog` | **None** | **Do not** |

---

## 4. First-release mix now in the app

1. **App Open** after Splash.
2. **Native Medium** on all 3 Intro pages.
3. **Native Medium** on Home, after the 4 action buttons. Hidden while searching.
4. **Native** on Songs, Album, Artist, Playlist, Radio, Import, album/artist/playlist detail, drawer, Settings main, cutter menu, cutter lists, My Creation.
5. **Interstitial** only at these moments:
   - after Mp3 cutter saves a clip
   - when closing Equalizer
   - at most once every 3 minutes
   - if the ad is not ready, the user continues at once
6. **No ads** on Now Playing, Lyrics, mini player, Cutter editor, or any dialog.
7. **No interstitial** when leaving Intro.
8. **No banner** sandwiched above the mini player or bottom tabs.

---

## 5. How the ads are wired

### 5.1 IDs in `ads.xml`

Keep App Open, Native, Banner, and Interstitial IDs in `ads.xml`, with matching functions in `AdsConfig.kt`.

### 5.2 Native

- Layouts: `view_native_ad_small.xml`, `view_native_ad_medium.xml`, `view_native_ad_big.xml`, `view_native_ad_drawer.xml`
- Show: `NativeAds.show(container, NativeAdSize.MEDIUM)`
- Always call `destroy()` when the screen is destroyed.

### 5.3 Adaptive Banner

`BannerAdManager` can load an adaptive banner. It is not placed above `bottom_panel`, because that strip sits next to Play / Next and the tab icons.

### 5.4 Interstitial

`InterstitialAdManager` preloads the ad. Show only after cutter save or when leaving Equalizer. If the ad is missing or the 3-minute gap has not passed, continue immediately.

### 5.5 Rewarded

Not used. Add it only for an extra optional feature. Keep normal Music / Ringtone save free.

---

## 6. Placement sketch (Home)

```
┌─────────────────────────────┐
│  Greeting / Search / Menu   │
│  Action buttons             │
│  ┌───────────────────────┐  │
│  │   NATIVE MEDIUM AD    │  │
│  └───────────────────────┘  │
│  Artists                    │
│  Albums                     │
│  All songs                  │
│                             │
│  ┌───────────────────────┐  │
│  │ Mini player           │  │  ← no ads
│  │ Home Songs Album ...  │  │  ← no ads
│  └───────────────────────┘  │
└─────────────────────────────┘
```

---

## 7. Checklist before Play Store

- [ ] Real AdMob App ID and unit IDs in `ads.xml` (not test IDs)
- [ ] `AndroidManifest.xml` still points to `@string/admob_app_id`
- [x] Consent form (UMP) on splash
- [ ] Publish a GDPR / privacy message in AdMob for the real app ID before release
- [ ] Privacy policy URL mentions AdMob
- [ ] Play Console Data safety: ads / device IDs
- [x] Test on a real phone: Splash → App Open → Intro native → Home
- [x] Confirm Now Playing has no ad and play controls work
- [x] Confirm ads do not cover the mini player
- [ ] `AdsConfig.ENABLED` left `true` for production

---

## 8. Quick answer

| When | Ad |
|---|---|
| App launch | App Open after Splash |
| First-run Intro | Native Medium on each page |
| Browsing Home / Album / Artist / Radio / Settings / Album detail / Cutter menu | Native Medium |
| Songs / Playlist / Import / Playlist detail / Cutter lists / My Creation | Native Small |
| Drawer | Native Drawer |
| Home search | No ad while searching |
| Empty / no-data / no-result lists | No ad until that screen has data |
| Leaving Equalizer or saving a cutter clip | Interstitial, with a 3-minute gap |
| Leaving Intro | No interstitial |
| Listening: Now Playing, Lyrics, Mini player | No ads |
| Dialogs, Cutter trim, No Internet | No ads |
| Banner above bottom tabs | Not placed |
