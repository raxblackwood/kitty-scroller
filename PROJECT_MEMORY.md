---

summary: "Anti-doomscrolling Android app dropping an animated kitten curtain over Instagram Reels and YouTube Shorts."

workspace: "E:\CODES\anti scroller"

stack: "Kotlin, Android AccessibilityService, WindowManager Overlay, Firebase (Auth, Firestore, FCM, Functions)"

type: project-hub

---



# ClawBack



> [!ABSTRACT] Quick Summary (Token-Saving Preview)

> **Scope**: Anti-doomscrolling Android app dropping an animated kitten curtain over Instagram Reels and YouTube Shorts.

> **Stack**: Kotlin, Android AccessibilityService, WindowManager Overlay

> **Contains**: Milestones, current focus, technical scope, invariants, and backlog.

> **Skip if**: Your task is unrelated to **ClawBack** .



- **Status**: #project #active

- **Vault Location**: [[02 Projects/ClawBack/|ClawBack]]

- **Sub-Documents**: [[ClawBack - Architecture|Architecture]] | [[ClawBack - Decisions|Decisions]] | [[ClawBack - Identity|Project Identity]]



---

- **Project ID**: $uuid

- **Workspace**: $ws

- **Status**: Active



## 1. Executive Summary



Anti-doomscrolling Android app dropping an animated kitten curtain over Instagram Reels and YouTube Shorts.



## 2. Technical Scope & Stack



- **Stack**: Kotlin, Android AccessibilityService, WindowManager Overlay, Custom Canvas View

- **Directory**: $ws

- **Release AAB Output**: `E:\CODES\anti scroller\dist\<appName>-v<versionName>-release.aab` (for example `Clawse-v1.0.91-release.aab`; `bundleRelease` copies and renames it there automatically)



## 3. Milestones & Current Focus
- Guardian Change PIN entry point (2026-12-21, branch `fm/clawse-v3-theme`, uncommitted; assembleDebug + unit tests pass; NOT tested on two phones, no device connected):
  - Gap: once a PIN was set, the Guardian sheet (`pearl_sheet_guardian.xml`) only offered Unlock / Lock now, so `showSetPinDialog()`'s change path and its push to paired children (`GuardianLinkManager.syncGuardianPinToChild`) were unreachable.
  - Added `btnSheetChangePin` (visible when PIN set + unlocked + not a linked child phone) in `PearlMainController.bindGuardianSheet`, calling `host.showSetPinDialog()` (asks current PIN, then new PIN, then syncs the salted hash to every paired child; child imports it in `listenToChildLink`).
  - Known gap left: no Remove PIN UI, and `mergeGuardianMeta` never clears `_guardianPinHash`, so a removed guardian PIN would not clear on the child.
- 15 s 3D Ad Blockout `clawse-ad/` (2026-12-21, branch `fm/clawse-v3-theme`, uncommitted):
  - v2 flow (user feedback): light off-white background, very fast reels -> ASCII `:(` typed then rotated 90 degrees -> "Meet [logo] Clawse." -> one more swipe cut off by the teal kitty curtain -> phone falls flat while the camera swings overhead on an underdamped spring (orbit capped at 1.15 rad so the overshoot never passes straight-down and flips the view) -> new teal logo (`play_store_assets/clawse_icon_512.png`) flies out from behind the lens with fov 100 -> 30 snap -> wordmark, tagline, teal Play button.
  - New standalone Remotion 4.0.547 + three.js project (`@remotion/three`, `@react-three/fiber`), separate from `app-promo/`. Composition `ClawseAd`, 1080x1920, 30 fps, 450 frames.
  - 3D phone (extruded rounded-rect body, rounded screen plane) whose screen is a 2D canvas redrawn every frame as an emissive `CanvasTexture` in `src/Phone.tsx`: accelerating reel swipes (`src/timeline.ts`) with speed blur and a running 11:47 PM clock, curtain drop with the ginger loaf cat, then an old-TV switch-off.
  - Overlays in `src/ClawseAd.tsx`: "just one more reel." plus a piling "and one more." stack, "Then Clawse shows up.", end card (icon, wordmark, "Put the scroll to sleep.", "Free on Google Play").
  - Reel stills are procedural Pompeian-fresco paintings (`scripts/make_paintings.py` -> `public/paintings/p0..p7.png`), no third-party art.
  - Gotcha: screen images must be loaded outside `<ThreeCanvas>` (delayRender in the DOM tree) and the canvas mounted only once loaded, otherwise the first GL frame renders a blank screen.
  - Output `clawse-ad/out/clawse-ad.mp4`. Re-render: `npx remotion render ClawseAd out/clawse-ad.mp4 --gl=angle` from `clawse-ad/`. No audio yet.
- Play Store Listing Assets Refresh (2026-12-21, branch `fm/clawse-v3-theme`, uncommitted):
  - `play_store_assets/clawse_icon_512.png`: 512x512 RGBA icon from the new teal pixel-cat logo (`new logo.png`), first snapped to 3 flat colors (teal `#14A1A4`, gray `#6E6F73`, white) to remove AI-generation noise, then Lanczos-downscaled.
  - `play_store_assets/clawse_feature_graphic_1024x500.png`: new feature graphic in the Soft Clay palette (`clay_bg`, `clay_ink`, `clay_cyan_accent`, mint chip) with Figtree, a clay phone showing the curtain and the real ginger hanging sprite, and plain copy "One more reel? Not tonight." Source: `play_store_assets/source/feature_graphic.html`, rendered with headless Edge (`msedge --headless=new --window-size=1024,500 --screenshot=...`).
  - Old `icon_512.png` and `feature_graphic_1024x500.png` kept untouched.
- 20 s Vertical Brag Promo (2026-12-18, branch `fm/clawse-v3-theme`, uncommitted):
  - Remotion composition `Brag` (`app-promo/src/Brag.tsx`, registered in `Root.tsx`, 1080x1920, 600 frames): hook "Just one more reel." with a 2:14 AM clock, curtain drop synced to the music drop, show-over loaf, Reels/Shorts-only scope, six real breed sprites, end card.
  - Music synthesized by `app-promo/scripts/make_brag_audio.py` (120 BPM, cuts on beats, muffled intro opening on the curtain drop); sprites and icon copied to `app-promo/public/brag/`.
  - Deliverables in `brag-output/` (`brag.mp4` with poster baked as frame 0, `brag.jpg`, `share-copy.txt`, `brag-plan.md`). Re-render: `npx remotion render Brag ../brag-output/brag.mp4` from `app-promo/`.
- Guardian Guarding Toggle, Kid Controls Mode, Salted PIN Sync, & Dual Widget (2026-12-18, branch `fm/clawse-v3-theme`, uncommitted; 71/71 unit tests across 13 suites pass; debug APK assembled):
  - Added the `Guarding` ON/OFF pill toggle (`pillGuardianGuardToggle` / `toggleGuardianGuard`) directly below the child reel count on `layerGuardianHome` (`activity_main_pearl.xml`, `PearlMainController.kt`, `PearlSoftClayStyler.kt`), keeping live scroll counting and telemetry intact while suppressing limit alerts when paused (`ScrollDataManager.checkAndDispatchLimitAlert`).
  - Separated Kid Controls from personal Settings when swiping up on Guardian Home (`refreshKidControlTiles` hides the settings gear and personal Modes/Skins/Strict tiles, showing only Child `Daily limit`, `Apps watched`, `Downtime`, and `Child phone`).
  - Restricted child `Apps watched` (`appsWatchedForChild` in `PearlMainController.kt`) to single global-limit ON/OFF toggles (forcing `MODE_REELS` and removing per-app rule dialogs).
  - Synced the guardian's salted SHA-256 PIN (`_guardianPinHash` and `_guardianPinSalt` inside `appLimits` JSON via `ScrollDataManager.mergeGuardianMeta`, `GuardianLinkManager.syncGuardianPinToChild`, and `GuardianLinkManager.listenToChildLink`) and authenticated `listenToChildLink` before attaching snapshot listeners (`ERR-120`).
  - Upgraded `ClawseWidgetProvider` and all 3 widget layouts (`widget_clawse*.xml`) to show dual side-by-side `You` and `Kid` counters/progress bars when `isParentalSubscribed` is true and a cached paired child matches `guardianModeLinkCodes`.
- Unboxed Swipe Cue, Resilient Guardian Edge Tray, Fast Opposite-Edge Morph, & Shield-Circle Permissions Reveal (2026-12-18, branch `fm/clawse-v3-theme`, uncommitted; 69/69 unit tests across 13 suites pass; installed on `000693485000641` and verified live via screenshots with 0 crashes):
  - Removed `bg_clay_swipe_pill.xml` and updated `PearlSoftClayStyler.kt` plus `PearlMainController.kt` so the unboxed `swipe up` and `swipe down` cues float smoothly in a single synchronized rhythm.
  - Fixed `GuardianLinkManager.listenToGuardianLinks` to authenticate via `ensureSignedIn()` before attaching snapshot listeners and stopped wiping link state on transient errors, backed by a cached paired-child summary in `ScrollDataManager.kt` and `MainActivity.kt` (`ERR-120`).
  - Updated `GuardianEdgeMorphLayout.kt` to slide the opposite-side tray in smoothly during the final 38% of a `540ms` forward morph (`GuardianEdgeMorphMath.incomingTrayScale`), allow instant back-touch in the final 18%, release vertical swipes near the tray, and reset idle state via `resetIdleIfNeeded()` on resume/dismiss.
  - Updated `PearlMainController.kt` (`openSheet`/`closeSheet` for `SheetType.PERMISSIONS`) to expand the dimmed scrim circularly from `badgeHeaderStatus` while scaling the Permissions card out of and back into that exact top-right shield circle.
- Clean Guardian Home Shield Toggle, Full-Screen Horizontal Morph Swipe, Direct Remove Button, & Dialog Blur (2026-12-18, branch `fm/clawse-v3-theme`, uncommitted; 67/67 unit tests across 13 suites pass; installed on `000693485000641` and verified live E2E via screenshots across shield toggle, middle-screen horizontal morph swipes, and blurred Guardian sheet):
  - Removed the big Guardian Home capsule/button (`cardGuardianCapsule`, `btnGuardianHolidayToggle`, and the 4 `bg_guardian_*` drawables), aligned `layerGuardianHome` (`activity_main_pearl.xml`, `PearlSoftClayStyler.kt`) with `layerHome`'s clean `108sp` count + subtitle, and wired the top-right `badgeGuardianHeaderStatus` shield icon in `PearlMainController.kt` to toggle child Holiday Pass (green shield ON <-> red alert shield OFF).
  - Updated `GuardianEdgeMorphLayout.kt` so horizontal swipes starting anywhere on `layerHome` or `layerGuardianHome` (handled in both `onInterceptTouchEvent` and `onTouchEvent` for empty background) trigger the liquid morph, and slowed/deepened the animation (`760ms` `PathInterpolator(0.32f, 0f, 0.18f, 1f)`, `0.78f` bulb radius, `44dp` fillet, `28f` API 31+ blur, and `240ms` opposite-tray pop-in).
  - Added a direct `Remove` pill (`btnSheetChildUnlink`) on `cardSheetGuardianChild` (`pearl_sheet_guardian.xml`) wired to `MainActivity.confirmUnlinkChildPhone`, blurred `pearlContentBackdrop` behind `SheetType.GUARDIAN`, and applied `applyGlassBlur(..., transparentWindow = false)` across all Guardian/pairing `AlertDialog`s while preserving card backgrounds.
- Guardian Edge Tray Touch, System Gesture Exclusion, & Swipe-Up Fix (2026-12-18, branch `fm/clawse-v3-theme`, uncommitted; 67/67 unit tests across 13 suites pass; installed on `000693485000641` and verified live E2E via screenshots across Guardian -> Me -> Guardian and Home -> Modes):
  - Fixed `GuardianEdgeMorphLayout` (`onTouchEvent` now handles `ACTION_DOWN -> true`, reset `tracking` on non-hit `ACTION_DOWN` and `ACTION_CANCEL`, added `cancelled` guard in `animateMorphTo`, widened tray hit bounds to `72dp x 208dp`, and added quick-flick support).
  - Registered `ViewCompat.setSystemGestureExclusionRects` on the active side-edge tray bounds (`<= 188dp` tall) so inward drags from the right or left edge override Android's system Back gesture on gesture-navigation phones, and logged `ERR-119`.
  - Increased `PearlMainController.setSwipeCueActive` chevron ripple wave travel from `1.5dp` to `3.2dp` (`0.20..1.0` alpha) for clear visibility on both Home and Guardian Home.
- Home Shield Status Badge & On-Device Promo Premium Unlock (2026-12-18, branch `fm/clawse-v3-theme`, uncommitted; 67/67 unit tests across 13 suites pass; debug APK built, installed on `000693485000641`, and verified live via screenshot):
  - Replaced the top-right `Active` / `Setup` text pill on Home (`layerHome` and `layerGuardianHome` in `activity_main_pearl.xml`) with a `34dp` circular shield icon badge (`ic_pearl_shield` on `bg_clay_pill_mint` / `bg_pearl_pill_ok` when permissions are granted, `ic_pearl_shield_alert` on `bg_clay_pill_bad` / `bg_calm_status_bad` in red when permissions are missing, plus amber on Guardian Home during Holiday Pass), updated in `PearlMainController` and `PearlSoftClayStyler`.
  - Added a `BuildConfig.DEBUG`-only `debug_promo_key` intent hook in `MainActivity.kt` (`handleDebugPromoIntent` / `onNewIntent`), minted a genuine Ed25519 promo key for device `H8K1AC82` via `tools/promo_keygen.py`, and redeemed it on `000693485000641` (`promoRedeemResult=true unlocked=true`).
- Guardian Mode Side-Edge Liquid Morph, Holiday Pass Toggle, and Pairing Role-Lock Fix (2026-12-18, branch `fm/clawse-v3-theme`, uncommitted; 67/67 unit tests across 13 suites pass; debug APK built and installed on `000693485000641` and launched with zero `AndroidRuntime:E` crashes):
  - Created `GuardianEdgeMorphLayout` (`app/src/main/java/com/antiscroller/kitty/ui/pearl/GuardianEdgeMorphLayout.kt`) with `GuardianEdgeMorphMath` so paired Guardians see `layerGuardianHome` by default with a GPay-style concave black edge tray on the right peeking personal stats (`Me` cat loaf + count/cap), expanding via drag or tap into a clipped liquid-balloon portal to `layerHome` where the tray flips to the left edge to return.
  - Added clean Option 1 Tactile Vertical Capsule on `layerGuardianHome` (`activity_main_pearl.xml`, styled by `PearlSoftClayStyler`) showing child's cat, today's reel count/cap, week bar, and a single `Allow` / `Lock` Holiday Pass button without extra duration chips or menu tweaks.
  - Synced Holiday Pass inside `appLimits` JSON (`_holidayPass` via `ScrollDataManager.parseGuardianHolidayPass` / `withGuardianHolidayPass` and `GuardianLinkManager.setChildReelsAllowed`) so live `firestore.rules` allow instant child suspension in `ScrollDataManager.getDropPercentage` and `MainActivity.showChildAppRuleDialog` preserves `_holidayPass`.
  - Fixed the unclaimed pairing role-lock bug across `PearlMainController.bindGuardianSheet` and `MainActivity` (`showPairChildPhoneDialog`, `cancelPendingGuardianInvite`): unpaired CTAs open `showGuardianRoleChooserDialog()`, reopening reuses existing unexpired pending codes, and unclaimed Guardian state exposes `Cancel & switch role` (plus `Change role` in the code dialog and a `BuildConfig.DEBUG`-only `Preview Guardian Home (Debug)` toggle for single-phone testing).
- Play Store Release Resource-Shrinker Crash Fix (`v1.0.91`, `versionCode = 91`, 2026-12-18, branch `fm/clawse-v3-theme`, uncommitted; 65/65 unit tests across 12 suites pass; `Clawse-v1.0.91-release.aab` built `15,041,948` bytes; verified `resources.txt` keeps all 10 active `*_calm` layouts; on-device `v1.0.91` install skipped to preserve Play Store app data):
  - Diagnosed Play Store `v1.0.90` on device `000693485000641` where scrolling failed to pull the curtain.
  - `dumpsys accessibility` showed `KittyAccessibilityService` stuck in `Crashed services`, and `logcat` captured `InflateException` (`ClassNotFoundException: android.view.x`) inflating `dialog_paywall_calm` in `PaywallBottomSheetDialog.onCreateView`.
  - Release builds enable `isShrinkResources = true`, which stripped dynamically resolved (`Resources.getIdentifier`) `*_calm` layouts and drawables into `<x/>` stubs, crashing the process and killing `KittyAccessibilityService`.
  - Replaced both `getIdentifier` helpers (`calmTwin` and `calmSkin`) in `app/src/main/java/com/antiscroller/kitty/ui/ThemeLayouts.kt` with static `R.*` `when` mappings (zero `getIdentifier` calls left in `app/src/main`), bumped `app/build.gradle.kts` to `versionCode = 91` / `versionName = "1.0.91"`, and logged `ERR-117`.
- Soft Clay Polish: Toggle Contrast, Grouped White Apps Watched, and Swipe Nudge Animation (2026-12-18, branch `fm/clawse-v3-theme`, uncommitted; builds, 65/65 unit tests pass, signed `app-release.aab` built `15,021,823` bytes; verified live via on-device screenshots on phone `000693485000641`):
  - Updated `PearlToggleView.onClaySurface` to use a recessed `#DCE4EE` slate track with a `1dp` `#C9D4E2` hairline when OFF and Clawse Cyan (`#2E9FA2`) with a shadowed white thumb when ON, fixing white-on-white contrast in Permissions and Apps Watched.
  - Rebuilt `Apps watched` in `PearlMainController.bindAppsWatchedPage` as grouped pure `#FFFFFF` white sheets (`WATCHING` / `PAUSED`) over `#E8EEF4` porcelain with `1dp` `#EDF1F6` hairline dividers and `#EBF0F6` / `#F4F7FA` badge squircles (`bg_clay_white_group`, `bg_clay_app_badge_on/off`).
  - Updated swipe up/down cues to Option 1 Double-Chevron Ripple Pill (`bg_clay_swipe_pill.xml` white pill with `#DCE4EE` border and two stacked `#2E9FA2` chevrons driven by a continuous `1.8s` `ValueAnimator` staggered wave in `PearlMainController.setSwipeCueActive`).
  - Rebuilt 65/65 unit tests passing and signed `app-release.aab` (`15,021,764` bytes); on-device install/screenshot skipped because `000693485000641` was disconnected.
- Theme-aware Home-Screen Widget (2026-12-18, branch `fm/clawse-v3-theme`, uncommitted; builds, 65/65 unit tests pass, installed on `000693485000641`; live launcher visual verification skipped while device screen is asleep/locked):
  - Redesigned `ClawseWidgetProvider` (`widget_clawse.xml`, `widget_clawse_pearl_light.xml`, `widget_clawse_pearl_dark.xml`) with pastel cat medallion boxes matching all 9 cat breeds in Soft Clay (`catTileBgRes`), explicit Pearl Light/Dark styling, compact `28sp` count + `/ cap`, rounded `#2E9FA2` progress bar (`bg_widget_progress*.xml`), and status pill badge (`Ginger` / `Downtime` / `Limit`).
  - Wired `ScrollDataManager.setUiTheme` to invoke `notifyWidget()` immediately when switching themes in-app and added `UiThemeResolveTest` coverage for `resolveWidgetTheme` and `catTileBgRes`.
- Page-2 swipe gestures, minimal Home weekly chart, and release AAB build (2026-12-17, branch `fm/clawse-v3-theme`, uncommitted; builds, 63/63 unit tests pass, `app-release.aab` built `15,000,758` bytes; on-device install/screenshot skipped because `000693485000641` was disconnected):
  - Updated `PearlMainController.onDispatchTouchEvent` on Page 2 (`Modes`) so swiping up opens `Skins`, and swiping horizontally in either direction (`abs(dx) > threshold`) opens and closes the `Settings` popover.
  - Simplified Soft Clay's Home `This week` chart (`PearlSoftClayStyler` and `PearlWeekBarView.softClayMode`) by removing the surrounding `bg_clay_card` box and full-height recessed limit wells so only clean minimal daily bars (`#2E9FA2` for today, `#D5DDE7` for other days) render directly on the porcelain canvas.
- Soft Clay White theme implementation, Figtree typography, and expanded Themes menu (2026-12-17, branch `fm/clawse-v3-theme`, uncommitted; builds, all 63 unit tests across 12 suites pass; verified via screenshots across Soft Clay, Pearl Light, and Pearl Dark on phone `000693485000641`):
  - Bundled static `Figtree` font weights (`figtree_regular.ttf` 400, `figtree_medium.ttf` 500, `figtree_semibold.ttf` 600) with `res/font/figtree.xml` and `Theme.AntiScrollerKitty.SoftClay` (`MODE_NIGHT_NO`, Light-only default for unset theme preferences).
  - Added porcelain (`#F1F4F8` / `#F8FAFD`) and 3-layer pastel clay drawables (`bg_clay_*.xml`) for Mint (`#D5EFE2`), Clawse Cyan (`#CBE8EB` / `#2E9FA2`), Peach (`#F7E3D7`), Butter (`#F5EED2`), Lavender (`#E5E4F8`), and recessed wells (`#E5EBF1`) via `PearlSoftClayStyler`.
  - Updated Home with the Clawse brand icon lockup, active cat loaf companion pill (`Ginger on duty`) above the centered count, and recessed 7-day well bars in `PearlWeekBarView.softClayMode`.
  - Updated Skins with pastel clay stages (`createClayStageDrawable`), recessed curtain framing (`skinCurtainFrame`), clean title-case Figtree breed titles, and pastel 3x3 tiles in the `All skins` drawer (`createClaySkinTileDrawable`).
  - Kept the floating Settings popover (`cardSettingsPopover`) strictly monochrome with crisp 16dp vector icons and a live theme readout (`Soft Clay`, `Pearl Light`, `Pearl Dark`, `Auto`).
  - Expanded `pearl_page_theme.xml` and `PearlMainController.bindThemePage` to 4 selectable themes (`Soft Clay`, `Pearl Light`, `Pearl Dark`, `Match phone`), keeping Pearl v1 intact (`backup/ui-pearl-v1` at `8f54317`) and leaving `GPayEdgeTrayView.kt` and its accessibility icons untouched.
- Soft Clay White theme prototype in Lavish + Pearl v1 backup (2026-12-17, branch `fm/clawse-v3-theme`, commit `8f54317`, backup branch `backup/ui-pearl-v1`):
  - Committed the complete Pearl v1 UI and pushed backup pointer `backup/ui-pearl-v1` (commit `8f54317`) so Pearl Light and Pearl Dark are preserved intact alongside `backup/ui-v3-calm`.
  - Built an interactive Lavish Editor prototype (`e:\CODES\anti scroller\.lavish\clawse-clay-theme.html`, URL `http://hoehunter-2.internal.threecolonist.com:4387/session/75b3289d18caf604`) with all 21 real pixel cat assets (`assets/*.png`) inspired by the user's tactile pastel clay reference image.
  - Designed Soft Clay White (`#F2F5F8` porcelain canvas, `#D7EFE2` mint, `#CBE9EC` / `#2E9FA2` Clawse cyan, `#F7E3D7` peach, `#F5EED2` butter, `#E5E4F8` lavender), pastel floating pill Settings menu, toy-box Skins frame matching pixel cats, live Soft Clay / Pearl Light / Pearl Dark comparison switcher, and expanded 6-option Themes picker; awaiting user review before Android implementation.
- Pearl UI Skins normalization, camera wheel, gestures, blur, and GPay resume flow (2026-12-17, branch `fm/clawse-v3-theme`, uncommitted; builds, all unit tests pass; verified on phone `000693485000641` in Dark mode):
  - Normalized all 9 cat sprites in `KittyCurtainView.previewMode` (`previewNormalizedCatSize`, unit tested) with identical `28dp` curtain drop, `7dp` pole thickness, and `136dp` visible cat height across all breeds (plus fixed Casper's `310px` sprite pole ratio and fixed 2-line tagline height so typography never shifts the curtain).
  - Replaced both the bottom Skins tick ruler and page dot row with `PearlCameraWheelView` (iPhone camera-inspired curved arc wheel with depth-tapered stops and glowing `#2E9FA2` focal ring), paired with rubber-band swipe follow, directional glide-fade transitions, and blended card glow (`380ms` quintic ease-out).
  - Added `Modes` swipe-right -> open Settings popover (swipe-left -> close), `Skins` swipe-down -> return to `Modes`, and `All skins` drawer swipe-down -> close.
  - Wrapped Pearl layers 0..4 in `pearlContentBackdrop` and applied `RenderEffect.createBlurEffect(28f, 28f)` behind the `Permissions` pop-up on Android 12+, plus two-way toggle support so users can turn Accessibility and Display over apps OFF (gated by Guardian PIN and Strict Mode).
  - Added `KittyAccessibilityService.disableFromApp()`, auto-cancellation of payment reminder notifications in `onServiceConnected()`, direct Accessibility Settings deep-link extras (`:settings:fragment_args_key`), and a persistent `"Turn back on"` notification action after pausing in Google Pay.
- Pearl UI follow-up adjustments (2026-12-17, branch `fm/clawse-v3-theme`, uncompressed working tree; builds, all unit tests pass; verified via on-device screenshots on `000693485000641`):
  - Centered the hero reel count and subtitle horizontally in `layerHome` and removed the home-page banner ad slot and inline `Edit reel limit` CTA button.
  - Reversed the Home <-> Modes gesture so swiping up opens `Modes` from the bottom (hint shifted to `^ swipe up` at the bottom of Home and `v swipe down` at the top of Modes).
  - Moved the AdMob banner (`layoutAdContainer`) to the centered bottom of the `Modes` page (`layerModes`).
  - Replaced the inline horizontal reel-limit editor with a dedicated `Reel limit` Settings sub-page (`pearl_page_reel_limit.xml`) featuring `PearlCircularLimitView` (360-degree draggable arc ring from 5 to max 250 with `-`/`+` fine steppers and tap-to-type numeric prompt).
  - Updated `pearl_teal_*` tokens in day and night palettes from green-teal (`#2BB5A0`) to the exact Clawse logo cyan (`#2E9FA2`), coloring Guardian highlights and the circular reel-limit arc.
  - Fixed the `How it works` bottom dot indicator by using static views updated via `post` outside `ViewPager2` layout passes.
- Curtain preview consistency (2026-12-17, branch `fm/clawse-v3-theme`, pushed; builds, 57 unit tests pass; NOT seen on the phone: the notification shade was open, so skins were not compared on screen):
  - Cause: `KittyCurtainView` lowers its pole by `progress * (height + catHeightPx)` and sizes the cat from pixel clamps and per-breed aspect, so Sticker Pop (250dp view, drop 0.42) and Clawse (200dp, drop 0.5) showed different valance lengths and cat sizes, and each breed differed again. The drawer was a third combination.
  - Fix: `previewMode` on the view. The pole is fixed at 26dp (with the 0.42 to 0.48 tap bounce still moving it a little) and every breed is fitted without distortion into a 96 x 150dp box (`previewCatSize`, unit tested). The purr arcs are not drawn. The home hero and the cat drawer turn it on; every skin uses the 0.42 drop. The live overlay curtain is unchanged.
  - 8-Bit Arcade's home screen uses an awning view, not this curtain, so it was not touched.
- Settings sheet regrouped (2026-12-17, branch `fm/clawse-v3-theme`, commit 5d3e8e2, pushed; builds, 54 unit tests pass; seen on the phone in Clawse Light: the sheet and the light Permissions pop-up; dark version of the sheet NOT re-seen):
  - `sheet_main_menu_calm.xml` is rewritten with the same 19 ids. Order: Apps watched as the one filled ink card (`bg_calm_card_ink`; it was the daily limit until the owner asked for that to look normal), then Limits (Reels per day, Downtime, Hide short-form buttons), Preferences (Cat purr sounds toggle, Theme), More (Permissions, Add home widget, How it works).
  - The purr preview chips (`btnTestNormalPurr`, `btnTestAngryPurr`, `btnTestEndSound`) stay in a hidden container so the click handlers still bind. Rows that open something show a chevron. The Permissions value is a green "All set" or amber "n to fix" pill set in `showMainMenuSheet`.
- Status colours and less text (2026-12-17, branch `fm/clawse-v3-theme`, commit c3c4055, pushed; builds, 54 unit tests pass; seen on the phone in dark mode: the new Permissions pop-up and the home screen; Settings row, chart and light mode NOT seen):
  - New semantic colours `calm_ok_*`, `calm_warn_*`, `calm_bad_*` (bg, ink, dot) in `values` and `values-night`, with pill drawables `bg_calm_status_ok/warn/bad`. They are used only where they mean something: granted, needs action, error.
  - Permissions pop-up is rewritten to the essentials: title, two rows (Display over apps, Accessibility) with a green Granted pill with a check or an amber Enable pill, a green "All set" button only when both are granted, and "Later" only when not. Home banner is amber and short; Active dot is green and the setup dot amber; equipped cat badge is green; streak flame is amber; Settings shows "All set" green and "n to fix" amber; the progress chart uses green, amber and rose.
  - Explainer paragraphs and repeated per-row subtitles were removed or shortened in the theme picker, Target apps, guardian role, setup, app rule, change limit, promo, history and cat drawer pop-ups. Paywall billing and legal text is untouched.
  - Every `adb install -r` of this debug build switches Clawse's accessibility service off, so the Permissions pop-up returns after each install until it is re-enabled.
- Clawse pop-up shape fix (2026-12-17, branch `fm/clawse-v3-theme`, commit f485100, pushed; builds, 54 unit tests pass; the fixed permission pop-up was seen on the phone with all four corners round, the padding balance was NOT re-photographed because the owner was in Android's accessibility prompt):
  - Every Clawse pop-up had square bottom corners: `bg_calm_dialog_paper` was the top-only sheet shape. It now rounds all corners; `sheet_main_menu_calm` and `sheet_cat_drawer_calm` use the new top-only `bg_calm_sheet_paper`.
  - Seven pop-ups that end in a plain text button had 9 to 15dp too much space below the last line (centred text in a 38 to 48dp button); their bottom padding is trimmed. Paywall is a bottom sheet and was left alone.
  - The setup dialog's Granted pill uses `bg_calm_btn_pill_mint` (neutral). `calmSkin()` in `ui/ThemeLayouts.kt` gives the friction screen the same colour mapping as `MainActivity.skin()`.
- Four themes: Clawse Light and Clawse Dark (2026-12-17, branch `fm/clawse-v3-theme`, commit f29e693, pushed; builds, 54 unit tests pass; Clawse Light checked on the phone: home screen and the permission pop-up; Clawse Dark was checked earlier; Light settings sheet, cat drawer and other pop-ups NOT seen in light):
  - The Theme menu now has Clawse Light, Clawse Dark, Sticker Pop and 8-Bit Arcade. Stored values are `calm_light`, `calm_dark`, `light`, `dark`.
  - An unset choice, or the old `calm` value, follows the phone's dark mode (`ScrollDataManager.resolveUiTheme`, unit tested), so default installs look as before.
  - Both Clawse themes use the same calm layouts and `calm_*` colours. Each pins its own day or night resources with `AppCompatDelegate.setDefaultNightMode` from `applyThemeNightMode()`, called in `attachBaseContext` of `MainActivity` and `BreathingFrictionActivity`. Clawse Light also sets `Theme.AntiScrollerKitty.CalmLight` (Material3 Light parent) so unstyled widgets are dark on paper.
  - Calling `applyThemeNightMode` in `onCreate` was too late: the first light run mixed night colours (dark hero card, dark pop-up with an unreadable button) with day colours.
  - The test phone was left on Clawse Light via a prefs edit (`key_ui_theme_mode`) for the check; the permission banner shows because the reinstall reset permissions.
- Clawse theme rework to the approved design (2026-12-17, branch `fm/clawse-v3-theme`, commit ab7c517, pushed; builds, 50 unit tests pass; checked on the phone in dark mode: home screen, settings sheet, theme picker and Target Apps pop-up; light mode, the cat drawer, paywall and permission pop-ups NOT seen):
  - The first Clawse build was only a recolor of the Sticker Pop layout, with the hero streak, progress and speech bubble overlapping. It is replaced by a new `activity_main_calm.xml`: compact hero (curtain view 200dp with the preview drop at 0.5 on calm, count on the left, cat on the right), progress bar and streak chip on their own row, one swipeable row of box-art cat tiles with the check or lock badge and an ink outline on the previewed tile, "Unlock breeds" and "All cats" in the header, one equip button, then Protection (Strict mode, Guardian alerts, Guardian PIN).
  - Every dialog, sheet and the friction screen now has a `_calm` twin generated from its `_light` layout (same ids), chosen by `themedLayout()` in `ui/ThemeLayouts.kt`. Clawse has its own dialog style `ThemeOverlay.Clawse.Dialog.Calm`, sentence-case labels, icon-only Limits buttons, neutral switches, and neutral progress chart and badges (`DailyBarChartView.isCalm`).
  - Curtain view geometry: the pole drops `progress * (height + catHeightPx)` and the cat height is in pixels, so a short view needs a higher preview drop to show the valance, and low-density phones show a thinner valance.
  - Still Sticker Pop under calm: the home-screen widget. Not seen on the phone: light mode.
- Clawse monochrome theme (2026-12-17, branch `fm/clawse-v3-theme`, pushed, commit bf9c42b on top of the e1f1c00 snapshot of the working tree; builds and all 52 unit tests pass; NOT seen on a device, the phone's USB debugging was unauthorized and there is no emulator):
  - New UI theme `calm` ("Clawse"), the default for installs with no saved choice (`ScrollDataManager.UI_THEME_CALM`).
  - Sticker Pop (`light`) and 8-Bit Arcade (`dark`) are unchanged and selectable in the Theme menu, which now has three rows.
  - Calm is the light layout set with a neutral skin. `activity_main_calm.xml`, `sheet_main_menu_calm.xml` and `sheet_cat_drawer_calm.xml` keep every view id and type of their `_light` originals and are bound through the light binding classes (`ActivityMainLightBinding.bind(...)`). `CalmLayoutParityTest` guards the id parity.
  - Colours are `calm_*` (ink on paper, cat art is the only colour) with night values in `values-night/colors.xml`, so it follows the phone's dark mode. `skin()` in `MainActivity` swaps a Sticker Pop colour or drawable for its `calm_*` twin where code sets them.
  - Home: ink permissions banner (still only when permissions are missing), "Reels today" label, flame-icon streak, Protection ordered Strict mode, Guardian alerts, Guardian PIN. The header three-dot and the menu glyphs are line icons (`ic_calm_*`). Switches use neutral tints.
  - Emoji removed from in-app UI strings and `_light` dialogs. Kept on purpose: the original home layout's own emoji, the streak flame on the original themes, the breathing-friction screen art, two glyph tiles in the guardian role dialog, push notification titles.
  - Superseded: this first version was only a recolor; see the rework entry above it. Only the home-screen widget still looks like Sticker Pop.
- Guardian controls + card compaction + menu audio (2026-12-17, v1.0.90 versionCode 90, uncommitted, builds, 49 unit tests pass; checked on the phone with the `com.clawse.guardian` test install: link dialog text, hints and font, menu Audio group (toggle works) in both themes, unpaired "Show code" card in both themes. NOT seen: the paired card (needs a child phone), the dark-theme card spacing fix):
  - White text in the child's "Enter Guardian Code" dialog: programmatic EditText/TextView were built with the activity context (`Theme.Material3.Dark`), so text was white on Sticker Pop paper. `showConfigureGuardianEndpointDialog`, `showPairChildPhoneDialog` and `showPromptDialog` (PIN) now build views from `themedDialog().context` and colour labels with `colorOnSurface` / `colorOnSurfaceVariant`.
  - Guardian can now set the child's daily limit and reset today's reels. Limit reuses `showChangeLimitDialog(onSave)` -> `pushChildAppLimits(dailyLimit)`. Reset writes `resetRequestedAt` (server time, new rule clause; child can't write it); the child's `listenToChildLink` applies it once (`lastGuardianResetAt` pref) and only if requested today, via the new shared `ScrollDataManager.resetToday()`, then syncs telemetry. A pushed limit also syncs telemetry right away. Needs `npm run deploy:rules` before reset works in production; rules test added but not run (no JDK 21 found this time).
  - Connected guardian card (both themes, one theme-agnostic `updateGuardianViews` via findViewById): header shows child name + status line, one "n of N reels today" line with thin bar ("Limit reached" pill only when reached), one row Set limit / Reset today / Manage. Manage chooser = Downtime, per-app rules, Link another phone, Unlink. Unpaired guardian shows "Show code" in the header. Removed `tvChildDeviceName`, `tvChildStatusDot`, `btnUnlinkChildPhone`, nested surveillance box.
  - Device Owner card removed (Strict Mode replaces it); Device Admin request kept (Strict, PIN, service). Cat purr card moved into the menu sheet as an "Audio" group: switch row + Preview 50% / 75% / Limit chips (the old "Test End" button had never been wired).
  - Also fixed on the way: every themed dialog was ~10% grey because M3 tints raised surfaces with `colorPrimary` (ink / amber); `elevationOverlayEnabled=false` in both dialog overlays. Link dialog copy now names the real buttons. Light menu purr switch is `SwitchMaterial` like Hide short-form. Dark theme: `containerTopGuardian` gets 8dp bottom padding in Guardian Mode so the card no longer touches the hero card.



- v1.0.89 (2026-12-17, versionCode 89): release AAB/APK in `dist/Clawse-v1.0.89-release.*`, same upload key as 1.0.88. Adds the global reel limit (Manage App Limits card, ADR-035) and the 5-reel floor fix on top of 1.0.88. Guardian live sync was fixed server-side by the rules deploy, no app change needed. Not installed on the phone (it has the Play build). Supersedes 1.0.88 for upload.

- Guardian live sync + global reel limit (2026-12-17, uncommitted):
  - Root cause of "guardian count frozen at link time": the live Firestore ruleset dated 2026-11-07 predates 2b38eaf. The app writes `childDailyLimit` in telemetry, the live child-update rule rejects it (PERMISSION_DENIED, swallowed by `Log.w`), so only the claim write and the bare 15-min heartbeat landed. Guardian `downtimes` pushes were rejected too. Proven in the emulator: `RULES_FILE=<live rules> npm run test:rules` fails 2 of 9, repo rules pass 9 of 9. Fix is `npm run deploy:rules` in `firebase-dev/` (needs JDK 21: `~/.jdks/jdk-21.0.13.1+2`). Deployed 2026-12-17 07:42 UTC (ruleset 531c91d2); live rules now byte-identical to the repo and pass 9 of 9.
  - Reel limit is now global only: `AppRule.reelLimit` removed (old JSON keys ignored), the reels branch of `getDropPercentage` uses `maxDailyScrolls` via `globalReelFraction`. Per-app dialog hides the number in Reels mode ("Counts toward your daily limit · N reels"); Time mode keeps per-app minutes. Manage App Limits (`dialog_target_apps*.xml`) leads with a global limit card (`tvGlobalReelLimit`, `btnChangeGlobalReelLimit` -> `showChangeLimitDialog`) and a "Per-app settings" label; rows refresh on window focus. `maxDailyScrolls` floor 10 -> 5 to match the change-limit dialog. Verified on the phone in both themes with the side-by-side test install.

- v1.0.88 (2026-12-16, versionCode 88): release AAB/APK in `dist/Clawse-v1.0.88-release.*`. Adds the Strict lock popup, pixel-cat Reels cover, consistent cat loaves, the Reels cover lag fix and the Reddit / X whole-feed toggle on top of 1.0.87. Not installed on the phone (it has the Play build). Supersedes 1.0.87 for upload.
- Reddit / X whole-feed toggle verified on the phone (2026-12-16): Reddit and X are Compose feeds that report `scrollDeltaY = -1` and an estimated `scrollY` that re-bases by 1000-2400px either way, so `handleViewScrolled` derives the delta from `scrollY`: a step counts only if it is under 40% of the screen and continues a forward run (`lastFeedScrollKey` / `lastFeedScrollY` / `lastFeedDirection`). Measured: 5 swipes down = +3 reels in each app, 5 swipes up = 0, curtain drops over the Reddit feed. Chrome on reddit.com reports real deltas and counted 1 reel + 1449px from 3 swipes.

- Reddit / X whole-feed toggle (2026-12-16, uncommitted, builds and unit tests pass, NOT yet tested on the phone): new switches `switchTargetRedditWholeFeed` / `switchTargetXWholeFeed` under those rows in `dialog_target_apps*.xml` (off by default; turning off is Guardian-guarded). Pref `whole_feed_<pkg>` via `ScrollDataManager.isWholeFeedEnabled` / `setWholeFeedEnabled`. When on, every tall vertical non-comment scroll in the app counts as a continuous feed (pixel deltas, like Instagram home), and the curtain is allowed anywhere in the app. Browsers: `ShortForm.feedSite(url)` maps reddit.com / x.com / twitter.com to the app, and `browserFeedPkg` lets those pages count scrolls (only while Browsers is watched). Open risk: Reddit / X / Chrome may report no scroll delta, in which case feed scrolls won't register.

- Reels cover lag fix (2026-12-16, uncommitted, verified on the phone with a side-by-side test build): the cover over the Reels tab came back 1.4-3.9s late after an app switch, Recents or a DM. Causes found by timing logs: (1) each `checkShortFormButtonHider` run took 0.6-1.2s, almost all in the generic `hasBottomTextInput` 400-node walk (one IPC per node), now removed from the cover check (keyboard check and `isNodeOnTop` already cover composers and sheets; Snapchat keeps it in `isSnapchatChatOrSubScreen`); (2) a check that hit a transition hid the cover and nothing re-checked on a still screen, now `maskRetriesLeft` re-checks every 200ms for up to 2.4s after any trigger while the watched app is in front (`placeShortFormMask` returns whether it showed); (3) the check trusted the cached `currentForegroundPackage`, which can be stale, now it reads the live front window first. Measured after: app switch ~0.4s, Recents ~0.65s from tap, DM back ~0.6s. Also fixed a stuck black cover: Instagram DMs are a secure screen that captures as solid black, so `captureMaskColor` now drops an all-black capture and samples again later.

- Strict lock popup + Reels cat + loaf art fix (2026-12-16, after v1.0.87, uncommitted, not yet checked on the phone): after the Strict Mode bounce, `BreathingFrictionActivity` opens with `EXTRA_STRICT_LOCK` ("Locked until 5:50 AM", no countdown, no way through) instead of a toast; new ids `tvFrictionEmoji/Title/Subtitle/Body` and `layoutCountdown` in both layouts. The Reels-hiding mask (`KittyOverlayManager.showReelsMask`) is now an ImageView showing the equipped cat's sleeping pixel loaf via `ClawseWidgetProvider.loafRes`, unsmoothed, padded 1/6 of the box height. Loaf art made consistent: Toni and Cypher `_loaf` were portraits and their `_pixel_loaf` files were swapped (removed; now `kitty_toni_loaf`/`kitty_cypher_loaf`), and Casper got a new sleeping loaf recoloured from Ginger. All nine loaves are 258x216, so the cat shelf, drawer, widget, curtain, paywall and Reels mask all match.

- v1.0.87 (2026-12-16, versionCode 87): release AAB/APK in `dist/Clawse-v1.0.87-release.*` with the settings menu redesign plus everything in 1.0.86; APK installed on the phone. Supersedes 1.0.86 for upload.

- Settings menu redesign (2026-12-16, after v1.0.86, uncommitted): `sheet_main_menu*.xml` regenerated for both themes. Daily limit leads as a tappable card (`menuItemChangeLimit`, `tvMenuLimitValue`); rows grouped "Limits" (Apps watched `tvMenuAppsValue` "n of 8", Downtime `tvMenuDowntimeValue` Off/range/"n set", Hide short-form switch) and "App" (Theme, Permissions `tvMenuPermissionsValue` "All set"/"n to fix" in `sticker_warn_text`/`pixel_dark_warn_text`, Add home widget, How it works). Sheet scrolls; dark rows use Space Grotesk sentence case, Tiny5 only for title and number. Verified on the phone in both themes; divider end-inset fix built and installed but not re-screenshotted.

- v1.0.86 (2026-12-16, versionCode 86): Strict Mode window moved from 12:00-12:10 AM to 5:50-6:00 AM (`ScrollDataManager.isUninstallWindowOpen`, all copy, test updated). Release AAB and APK in `dist/Clawse-v1.0.86-release.*`; APK installed on the Nothing phone.

- Strict Mode and Device Admin lockdown (2026-12-16, uncommitted on `feat/themed-premium-promo-keys`): New "Strict Mode" card in Protection (both themes) lets the user lock Clawse so uninstall, force stop, admin removal and accessibility-off only work 12:00 to 12:10 AM (`ScrollDataManager.isStrictModeEnabled`, `isUninstallWindowOpen`). Outside the window the bounce shows a toast instead of the 60s breathing unlock. Guardian PIN still wins when set.
  - Device Admin is requested in-app again (`ACTION_ADD_DEVICE_ADMIN`; the request had been lost since an early refactor, so Play users never had admin). Required when turning on Strict Mode or setting a Guardian PIN. With admin active, Android refuses uninstall from any launcher (Nothing, Samsung, Xiaomi own popups), which the accessibility check alone missed.
  - Fixed: the Device admin deactivate page for Clawse was never blocked. "Deactivate this device admin app" substring-matched the setup exemption "activate this device admin app", and the Deactivate button is added after the first window event. Now detected by `com.android.settings:id/admin_name` == "Clawse Protection" while admin is active (Mindful's approach).
  - Google Pay India blocks UPI ("Payments blocked for safety") while an unverified accessibility service is on (likely Play Integrity app-access-risk; only `isAccessibilityTool` verified apps are exempt, which Clawse cannot claim). When that screen shows, Clawse posts a notification offering to pause itself (`disableSelf()`), then an ongoing reminder linking to Accessibility settings. Never hides from the check.
  - Fixed: `resetSessionAndCounters` unregistered its own receiver, so a second reset (and the new pause action) was dropped; receiver now unregistered in `onDestroy`.
  - Verified on Nothing phone (Android 17) with the `-PappId=com.clawse.guardian` test install: Strict toggle dialog, admin grant, uninstall dialog bounced in ~0.15 s, admin deactivate page bounced with the Strict toast. Not verified on device: the in-window allow path (unit-tested only) and the Google Pay pause flow (no blocked payment to reproduce).
  - First setup now offers Strict Mode once (`isStrictModeOffered`), right after the permission dialog's Done when accessibility is on; "Not now" never asks again.
  - Phone: both old copies removed (user deactivated admin by hand; `dpm remove-active-admin` refuses non-test admins), release v1.0.85 sideloaded. Sideloaded, so Google Pay's block may now apply.
  - Fonts applied app-wide (2026-12-16): light layouts and light dialog theme use `@font/nunito` (family: 600 as normal, 800 as bold); dark layouts use `@font/space_grotesk` (500/700) for body and `@font/pixelify_sans_bold` for pixel titles; chart uses Nunito. Bricolage and Silkscreen removed. Pixelify Sans by design draws capital C like O and 5 like 8 ("Test 50%" reads "80%"), confirmed on Google's specimen page; replaced by `@font/tiny5` (single weight) for all dark pixel titles at the user's pick; Pixelify files removed.
  - Narrow-screen fixes, verified at 360dp and 320dp via `wm density` on the Nothing phone: light hero speech bubble was fixed 210dp beside an end-aligned streak pill (overlap) and now uses `toStartOf` the pill; dark hero bubble was fixed 168dp (clipped off-card) and now takes the row's remaining weight; Protection card trailing buttons and switches get `marginStart=10dp` (Device Owner text touched its button).
  - Earlier proposal (superseded): light A Nunito / B Fredoka / C Plus Jakarta Sans vs current Bricolage Grotesque; dark D Pixelify Sans / E Pixelify + Space Grotesk / F VT323 vs current Silkscreen.

- v1.0.77 (2026-12-02): Premium sheet, theme picker and redeem dialog drawn in both app themes; offline Ed25519 promo keys; banner ad retry; dark Device Owner panel fix. Verified on device A142 (side-by-side `-PappId=com.clawse.guardian` test install) in both themes, including a real promo redeem.

  - Paywall cat row uses the uniform pixel `_loaf` icons in rows of 4 (Toni and Cypher loaves generated by `tools/make_pixel_loaves.py`). Copy never counts or names cats, so new breeds need no copy change. Layout pair generated by `tools/gen_paywall_layouts.py` (edit the script, not the XML).

  - Also fixed on device: invisible Guardian Alerts bell icon (white on cream), Guardian card spacing/padding, "View all 9 cats" to "View all cats", theme picker tiles use the Ginger loaf, redeem error shown as text, Device ID in a legible font.

  - Play-installed builds are signed by Google, so ANDROID_ID (and the promo Device ID) differs from locally signed builds: mint keys from the ID shown in the Play Store install.

  - `dialog_paywall.xml` / `dialog_paywall_light.xml` are a generated pair with identical ids, bound by one `DialogPaywallBinding.bind()`. Copy now lists all 7 premium cats (Toni and Cypher were missing) with a sticker row.

  - Theme picker is a custom `dialog_theme_picker(_light).xml` with live theme tiles, replacing the stock Material radio dialog.

  - Promo keys: `PromoKey.kt` (BouncyCastle Ed25519 verify, public key only), `ScrollDataManager.redeemPromoKey`, minted with `tools/promo_keygen.py <DeviceID>`. Private key at `keystore/promo_ed25519_private.pem` (git-ignored, must be backed up). Unit test `PromoKeyTest` cross-checks a Python-minted key.

  - Banner ads: `onAdFailedToLoad` now retries with 15s to 120s backoff (previously one-shot, so a no-fill left the slot empty all session).

  - Dark Device Owner button moved to its own full-width row (Silkscreen label squeezed the text column to one letter per line).

- Project onboarded to persistent AI memory system.

- Initial identity marker generated and mapped.

- v1.0.20: Fixed Instagram Story/Gallery scroll leaks and eliminated app-resume curtain jitter.

  - Implemented strict Instagram target whitelist (Home Feed and Reels exclusively).

  - Filtered out all Story creation, Gallery media pickers, Camera, Drafts, and Filters.

  - Strengthened Direct Message (DM) and Explore/Profile rejection up to 10 ancestor levels.

  - Added 800ms resume grace period to discard layout restoration scrolls upon switching back to the app.

  - Fixed WindowManager overlay attachment to render statically at current drop level without re-animating downward on app resume.

- v1.0.21: Soothing UI redesign (Apple Design Principles), first-time walkthrough slider, permission floater notification, and YouTube-to-Home overlay fix.

  - Resolved YouTube-to-Home overlay persistence bug by adding dedicated launcher package detection and overriding Picture-in-Picture window ambiguity.

  - Designed and implemented interactive 3-slide onboarding walkthrough (`ViewPager2` carousel with dynamic pill dots) for first-time users.

  - Added prominent floating notification card on the home screen when Accessibility or Overlay permissions are missing, allowing 1-tap activation.

  - Refined dashboard typography and surfaces according to Apple Design Principles, removing shouting all-caps text, aggressive disclaimers, and clutter.

- v1.0.22: Replaced app launcher icon background with deep sapphire indigo blue.

  - Updated `@color/ic_launcher_background` to `#1E3A8A` in `colors.xml`.

  - Re-rendered all legacy adaptive and round launcher mipmaps and drawable assets with the new soothing blue background.

  - Clean uninstalled and reinstalled v1.0.22 on physical device via ADB.

- v1.0.23: Finalized black and gray icon design, companion preview mode toggle, and seamless wooden rod architecture.

  - Updated app icon to solid black background (`#000000`) with neutral gray kitty interior (`#808080`) and crisp white boundary/facial features (`#FFFFFF`).

  - Unified Kitty Companion avatar preview to display the descending cat by default for all skins (Ginger, Tabby, Saturn, Rolex).

  - Implemented interactive tap toggle to switch between curtain coming down and closed curtain modes with per-breed sleeping loaf artwork.

  - Removed baked-in wooden horizontal bar completely from all companion sprite assets across all 4 breeds (Rolex, Saturn, Ginger, Tabby).

  - Isolated paws and hands to hang directly over the continuous screen-wide wooden pole drawn in the background by `KittyCurtainView.drawExtendedStick`.

  - Updated stick ratios and early draw clipping in `KittyCurtainView.kt` to eliminate all seams, gaps, notches, and animation jitter.

  - Removed redundant developer "Preview Stretch" slider from the Kitty Companion card, streamlining the card UI.

  - Integrated the new Knight Cat companion breed "Salmon" (⚔️) with a 16-frame animation loop, matching loaf icon, and custom midnight navy / ice crystal palette.

  - Generated release APK and AAB bundle (versionCode 24) and installed to physical device via ADB.

- v1.0.24: Integrated new 8-frame Salmon animation, added new Katrina companion breed, and unified 8-frame animation engine.

  - Extracted new 8-frame Salmon animation loop from Row 0 of `Cats/salmon and katrina.png` and anchored paw at X=65, Y=22.

  - Removed previous 16-frame Salmon assets and pruned old frame drawables.

  - Implemented new cat companion breed Katrina (🌸) from Row 1 of `Cats/salmon and katrina.png` with 8-frame pull-up animation loop.

  - Centered Katrina's dual paws symmetrically at X=140, Y=22 resting seamlessly on top of the continuous wooden pole.

  - Generated custom pixel-art loaf icon `kitty_katrina_loaf.png` featuring cream fur, soft sakura blossom pink inner ears, coral ribbon, golden bells, and sapphire eyes.

  - Added Katrina to `ScrollDataManager.kt`, `MainActivity.kt`, `activity_main.xml`, `KittyCurtainView.kt`, `dialog_paywall.xml`, and `BillingManager.kt`.

  - Unified cartoon sprite animator across all animated breeds (Saturn, Rolex, Salmon, Katrina) to an 8-frame loop at 120ms per frame (960ms duration).

  - Bumped release version to 1.0.24 (versionCode 25).

  - Built production release APK and AAB bundle in `dist/`.

- v1.0.25: Replaced fast sprite-switching with calm ambient body sway and tail-wagging animation for Rolex, Salmon, and Katrina.

  - Removed rapid 8-frame sprite looping from Rolex, Salmon, and Katrina to eliminate fast, jarring animation flicker.

  - Implemented organic 2D mesh deformation (`drawBitmapMesh`) keeping paws 100% stationary and anchored to the wooden pole while the cat body gently sways with the breeze.

  - Integrated harmonic tail-wagging displacement at the bottom-right curled tail region driven by the 850ms tail animator.

  - Preserved Saturn's athletic pull-up sprite animation at a smooth, deliberate 180ms per frame pace (1440ms loop).

  - Reduced release APK download footprint from 7.9 MB to 4.98 MB by shedding redundant multi-frame flipbook drawables.

  - Bumped release version to 1.0.25 (versionCode 26).

  - Compiled release APK/AAB and installed directly to connected physical device via ADB.

- v1.0.26: Fixed bottom tail truncation on Salmon and Katrina by expanding canvas to 280x510.

  - Sliced and re-exported Salmon and Katrina to a full 280x510 canvas (leaving 23px and 18px of transparent bottom padding).

  - Preserved the full natural tapered tails for both breeds without any clipped or flat-cut rows.

  - Updated stick ratios (30f/510f and 47f/510f) and aspect ratio (0.549) in `KittyCurtainView.kt` so the continuous wooden rod aligns with millimeter accuracy.

  - Bumped release version to 1.0.26 (versionCode 27).

  - Compiled release APK/AAB and installed directly to connected physical device via ADB.

- v1.0.27: Fixed Settings App Info access, removed test overlay button, and prioritized Guardian in paywall.

  - Narrowed anti-tamper interception in Android Settings to only fire on actual confirmation dialogs rather than blocking regular viewing of App Info.

  - Removed premature `GLOBAL_ACTION_HOME` from anti-tamper interception that previously killed the cooling-off activity after 1 millisecond.

  - Removed "Test Floating Overlay (5s)" developer button from the main screen and cleaned up its listeners.

  - Prioritized Guardian Parental Control card on top of the paywall bottom sheet whenever triggered from the Guardian section.

  - Documented complete Guardian testing procedure using free, zero-login ntfy.sh topics and simulated tamper events.

  - Bumped release version to 1.0.27 (versionCode 28).

  - Built production release APK and AAB bundle in `dist/`.

- v1.0.28: Silenced local alert notifications, added dynamic Security onboarding slide, and bumped release.

  - Removed intrusive local status-bar notifications completely from `GuardianAlertManager.kt`.

  - Guardian alerts are now dispatched silently in the background strictly to the remote endpoint.

  - Added dedicated "Security & Anti-Tamper" slide to the first-time onboarding walkthrough carousel.

  - Replaced hardcoded XML dot indicators with dynamic programmatic dots adapting to any number of onboarding slides.

  - Bumped release version to 1.0.28 (versionCode 29).

  - Built production release APK and installed directly to connected physical device via ADB.

- v1.0.29: Resolved ViewPager2 initial half-width slide rendering bug in onboarding modal.

  - Explicitly initialized dialog view minimum width to full display bounds (`displayWidth * 0.92f`).

  - Added `setOnShowListener` configuring window width explicitly and triggering layout refresh on ViewPager2 adapter.

  - Enforced `ViewGroup.LayoutParams.MATCH_PARENT` on item slide view holders in `OnboardingAdapter`.

  - Applied the same structured layout sizing to the initial setup limit dialog.

  - Bumped release version to 1.0.29 (versionCode 30).

  - Clean uninstalled and reinstalled fresh on connected physical device via ADB.

- v1.0.30: Added bottom Ad banner placeholder and updated onboarding privacy copy.

  - Added structured bottom Ad container (`layoutAdContainer`) below Device Owner settings in `activity_main.xml`.

  - Updated onboarding Slide 4 to "Private & Secure" without the "zero ads" restriction.

  - Bumped release version to 1.0.30 (versionCode 31).

  - Installed updated release APK directly to connected physical device via ADB.

- v1.0.31 Firebase Guardian Push Alerts (2026-10-27 to 2026-10-28): Two-phone parental alerts over Firebase, replacing ntfy as the default channel.

  - Firebase project `clawse-app` on the free Spark plan, owned by the Google account raxblackwoodbackup@gmail.com (separate from the Play Console account, which is fine).

  - Firebase BoM 34.10.0, because newer BoMs ship Kotlin 2.3+ metadata that the project's Kotlin 2.1 compiler can't read.

  - `app/google-services.json` is gitignored because GitHub Pages publishes the repo root.

  - Both phones sign in with Firebase Anonymous Auth (no accounts). The guardian phone creates an 8-character pairing code (15-minute window); the child enters it under Guardian Alerts > Configure Alert.

  - Push relay is a free Cloudflare Worker (`worker/`), not Cloud Functions: the Blaze upgrade needed a ₹1,000 UPI prepayment in India, so Firebase stays on the free Spark plan (see ADR-006).

  - The child app POSTs alerts to `${GUARDIAN_RELAY_URL}/alert` with its Firebase ID token. The Worker checks `link.childUid == uid` and sends FCM HTTP v1 to the guardian. A "Phone linked" push is sent right after pairing. ntfy/webhook kept as optional advanced backup.

  - Missed check-in: child heartbeat (15-min WorkManager) writes `lastHeartbeat` to Firestore. A Worker cron (every 30 min) warns the guardian after 6h of silence, sends "back online", and deletes unused codes after 24h.

  - New: `GuardianLinkManager.kt`, `GuardianMessagingService.kt`, Guardian Phone card in `activity_main.xml`, `worker/`, `firestore.rules`, `firestore.indexes.json`, `firebase-dev/` (Firebase CLI plus rules tests).

  - Privacy policy (`privacy.html`, `Docs/PRIVACY_POLICY.md`) and Play listing copy updated to disclose the optional Firebase and Cloudflare relay; `Docs/PRIVACY_POLICY.html` now redirects to `privacy.html`.

  - Deployed 2026-10-28:

    - Firestore rules and indexes are live.

    - Worker `clawback-guardian` is live at https://clawback-guardian.clawback-guardian-worker.workers.dev, on Cloudflare account raxblackwoodbackup@gmail.com, with cron `*/30 * * * *`.

    - The `FIREBASE_SERVICE_ACCOUNT` secret is set. The key file lives outside the repo, in `C:\Users\raman\Documents\clawse-keys\`.

    - `GUARDIAN_RELAY_URL` is set in `app/build.gradle.kts`. Debug and release APKs rebuilt.

  - Verified 2026-10-28 on a physical phone (A142, Android 16), using one phone as both guardian and child:

    - Pairing code created, code claimed, and the "Phone linked" push arrived.

    - "Send Test Ping" push arrived.

    - The guardian card shows the last check-in time.

    - The 15:30 Worker cron sweep ran cleanly (indexes and service account OK).

  - UI polish from the test:

    - Pairing code is shown large, monospaced and tap-to-copy in a rounded box.

    - The guardian card refreshes after a claim.

    - The button reads "Link Another" once a phone is linked, so it no longer wraps.

    - The claim toast reads "Linked to the guardian's phone".

  - Pending:

    - Two-device test of missed check-in (needs child mode, which is behind the parental subscription).

    - Rules tests (need JDK 21).

    - Play data safety form update, then upload `dist/Clawse-v1.0.31-release.aab`.

  - Merged into main (fast-forward to `53a7844`) and pushed 2026-10-28. The updated privacy policy is live at https://raxblackwood.github.io/kitty-scroller/privacy.html.

  - Bumped release version to 1.0.31 (versionCode 32).

  - Built the release APK and AAB into `dist/` and installed the APK on the physical device via ADB.

- Protection section redesign (2026-10-28, commit `cc63701` on `feat/guardian-push-alerts`, part of v1.0.31; `dist/` APK and AAB rebuilt): Grouped the four security cards under one "Protection" section (see ADR-007).

  - Order: PIN Security, Guardian Alerts, Device Owner Mode, Guardian Phone.

  - The section has a 20sp "Protection" header and a one-line description. Cards inside it are 12dp apart.

  - Emoji headers are replaced by 36dp teal-tinted icon tiles with 24dp outline vector icons (`ic_sec_lock`, `ic_sec_bell`, `ic_sec_shield`, `ic_sec_phone`, 1.75 stroke) and 16sp `text_primary` titles.

  - Badges are rounded chips in title case (`bg_security_badge`, text `secondary_light` #4DB6AC for WCAG AA).

  - Paired buttons have a uniform 12dp gap, kept on the second button so a lone button fills the width.

  - The Guardian Phone status uses a green or red dot span instead of emoji.

  - Verified on the physical device.

- Guardian card merge (2026-10-28, commit `c0aeea2` on `feat/guardian-push-alerts`, part of v1.0.31): Guardian Alerts (child side) and Guardian Phone (parent side) were one feature split across two cards, which confused first-time users. They are now merged into a single Guardian Alerts card (see ADR-008).

  - The section is now three cards: PIN Security, Guardian Alerts, Device Owner Mode.

  - The card has two labelled halves split by a divider: "Protect this phone" (Premium) and "Get alerts on this phone" (Free).

  - Button labels:

    - Child side: "Enter Code" / "Change Code" and "Send Test".

    - Parent side: "Show Pairing Code" / "Link Another" and "Unlink".

  - Both sides use the colored status-dot line.

  - The child dialog is now "Enter Guardian Code". Fields: pairing code, a name for this phone, then the optional advanced webhook. Labels align with the dialog text.

  - The pairing dialog is now titled "Pairing Code" and refers to "Enter Code" on the other phone.

  - `ic_sec_phone` is no longer used by the layout and is kept for possible reuse.

- v1.0.32: Fixed startup permission prompt flow and added Daily Progress History modal.

  - Resolved missing permission setup dialog on initial launch by ensuring `checkAndPromptPermissions()` fires after onboarding and boundary lock-in.

  - Sized `dialog_permission_setup` with explicit window bounds and minimum width matching other glass dialogs.

  - Implemented persistent daily focus history in `ScrollDataManager` (`getDailyHistory`, `recordHistoryEntry`, `KEY_DAILY_HISTORY`).

  - Automatically records previous day counts upon midnight reset and upserts live daily scroll stats.

  - Created `ProgressHistoryBottomSheetDialog` displaying past 14 days breakdown, daily averages, budget adherence metrics, and per-day progress bars.

  - Added "📊 Progress" button in the "Today's Focus" header card in `activity_main.xml`.

  - Bumped release version to 1.0.32 (versionCode 33).

  - Built release APK and AAB bundle in `dist/`.

- v1.0.33: Native Android Digital Wellbeing style Vertical Bar Chart for Daily Progress.

  - Built custom hardware-accelerated `DailyBarChartView` featuring vertical animated columns, horizontal dashed limit baseline, and interactive day tap inspection.

  - Refactored `ProgressHistoryBottomSheetDialog` to replace list rows with the 7-day weekly vertical column chart.

  - Added dynamic Selected Day detail card showing exact reel counts, remaining budget, and status chips.

  - Bumped release version to 1.0.33 (versionCode 34).

  - Stream-installed release APK to connected phone via ADB and compiled release AAB bundle in `dist/`.

- v1.0.34: Themed Progress Button Highlight & Production Release Bundle.

  - Designed custom rounded vector icon `ic_chart_progress.xml` featuring ascending capsule bars.

  - Upgraded "Today's Focus" dashboard button to a prominent highlighted chip with 15% orange tint background and 1.2dp solid border.

  - Updated progress dialog header row with security icon tile matching the app-wide design system.

  - Bumped release version to 1.0.34 (versionCode 35).

  - Built production release APK and App Bundle (`dist/Clawse-v1.0.34-release.aab`).

  - Stream-installed release APK directly to connected physical device via ADB.

- v1.0.35: Dual Theme Architecture - Default "Sticker Pop" Light Theme & "Midnight OLED" Dark Theme.

  - Implemented the user-selected neobrutalist/pastel "Sticker Pop" design direction from Claude prototype as the default Light Theme.

  - Preserved the existing OLED glassmorphism aesthetic as the Dark Theme ("Midnight OLED").

  - Extracted color palette: Pastel Lilac background (`#EFE9FF`), plum dark ink borders (`#1A1325`), sky blue hero card (`#8EC5FF`), rod/accent yellow (`#FFD43B`), pink card (`#FF9AC9`), mint card (`#5FD9A6`), and paper white cards (`#FFFCF5`).

  - Integrated custom Bricolage Grotesque typography (`app/src/main/res/font/bricolage_grotesque.ttf`).

  - Generated white sticker-outlined cat avatar assets using morphological PIL dilation in `drawable-nodpi/` for Ginger, Tabby, Saturn, Rolex, Salmon, and Katrina.

  - Authored 20+ neobrutalist layer-list XML drawables with 3dp ink borders and hard bottom offset shadows (`bg_sticker_hero.xml`, `bg_sticker_rod.xml`, `bg_sticker_speech.xml`, `bg_sticker_progress_track.xml`, `bg_sticker_progress_fill.xml`, etc.).

  - Created dedicated layout `activity_main_light.xml` with hero card, hanging cat animation, speech bubble, custom progress bar, chart button, 3x2 cat selection grid, and 3 protection cards.

  - Added theme selection option to the main three-dot sheet menu (`sheet_main_menu.xml`) with instant activity recreation.

  - Synchronized theme preferences via `ScrollDataManager.getUiTheme()` and `setUiTheme()`.

  - Stream-installed debug build directly to connected physical device via ADB after clean uninstall.

- v1.0.36: Complete Dialogs & Progress Sheet Theming + Normalized Cat Sprite Alignment.

  - Normalized all 6 cat stickers (Ginger, Tabby, Saturn, Rolex, Salmon, Katrina) onto an identical 420x800 coordinate canvas with paws aligned tightly at top.

  - Adjusted hero hanging cat (`ivHeroCat`) in `activity_main_light.xml` to 120x228dp with `-6dp` top margin so paws physically hook over the wooden rod across all breeds without shrinking.

  - Created bespoke Sticker Pop layouts for all startup and modal flows:

    - `dialog_onboarding_light.xml` and `item_onboarding_slide_light.xml` (paper white card, 3dp ink border, 6dp shadow, Bricolage Grotesque typography, sticker dot pills, yellow CTA).

    - `dialog_initial_setup_light.xml` (boundary lock-in dialog with clean neobrutalist inputs and switches).

    - `dialog_permission_setup_light.xml` (step-by-step accessibility and overlay permission setup in Sticker Pop design).

    - `dialog_change_limit_light.xml` (daily limit editor modal in matching design).

    - `dialog_progress_history_light.xml` (past 7 days vertical bar chart sheet with paper summary bento, neobrutalist cards, and dark plum CTA).

  - Upgraded `DailyBarChartView.kt` with dynamic `isLightMode` awareness: lilac slot capsules, mint/yellow/pink bars, dark ink limit dashed lines, and Bricolage Grotesque values.

  - Upgraded `ProgressHistoryBottomSheetDialog.kt` to dynamically select the Light/Dark sheet layout and clear modal background clipping.

  - Stream-installed debug build directly to connected phone via ADB.

- v1.0.37: Scope Expansion to Snapchat Spotlight & Facebook Reels + Instagram Refresh Loophole Fix.

  - Expanded Clawse anti-doomscrolling protection to Snapchat Spotlight (`com.snapchat.android`) and Facebook Reels (`com.facebook.katana`, `com.facebook.lite`).

  - Implemented strict negative filtering for Snapchat to reject Camera viewfinder, chat messaging, friends feed, snap map, and memories up to 10 ancestor levels.

  - Implemented strict negative filtering for Facebook to reject Messenger, Marketplace, groups discussion comments, and user profiles.

  - Added positive view matching for Snapchat (`spotlight`, `opera_view_pager`, `snap_player`, `discover_feed`) and Facebook (`fb_shorts`, `short_form_video`, `reel_viewer`, `reels_tab`, `reel_feed`).

  - Resolved Snapchat detection bug: extracted bare resource entry name (`substringAfter(":id/")`) to prevent "chat" keyword from matching package prefix `com.snapchat.android`.

  - Added `isSnapchatSpotlightActive()` and `isFacebookReelsActive()` fallbacks querying active bottom tab state in `rootInActiveWindow`.

  - Resolved Instagram refresh loophole: detected pull-to-refresh downward gesture (`deltaY < -20`) at index 0 in Reels, added `TYPE_WINDOW_CONTENT_CHANGED` listener with child node text inspection for refresh announcements ("A new reel is loaded", "new release loaded"), and added Reels bottom tab click detection.

  - Upgraded `isViewPagerScroll` to support `RecyclerView` and increased traversal depth for discrete snap pagination.

  - Added Snapchat and Facebook monitoring toggles with 24-hour anti-impulse cooling-off dialogs to both Sticker Pop Light and Midnight OLED Dark themes.

  - Added Snapchat and Facebook switches to initial setup boundary lock-in dialogs.

  - Built debug APK ready for device installation.
- v1.0.38: ViewPager Settle Bounce Filtering & Instagram Reels Refresh Enforcement.
  - Eliminated upward scroll curtain drops caused by ViewPager/RecyclerView snap settle animations.
  - Swiping up (`deltaY < -10`) previously generated an opposite rebound event (`deltaY > 0`) 100-250ms later that falsely advanced the curtain.
  - Implemented `lastUpwardScrollTs` timestamp and a 1200ms upward scroll cooldown period (`UPWARD_SCROLL_COOLDOWN_MS`).
  - Discarded any positive scroll delta arriving within the cooldown period as an uncalculated settle rebound.
  - Added index regression validation (`fromIndex <= lastIndex`) to prevent upward navigation from advancing the reel counter.
- v1.0.39: Elimination of Accessibility Main-Thread Scroll Lag & Tab Navigation False Positives.
  - Completely eradicated main-thread UI lag during scrolls by removing all synchronous `rootInActiveWindow` IPC queries from event dispatch loops.
  - Replaced heavy tree-crawling in `checkInstagramReelRefreshEvent` with lightweight `checkInstagramRefreshAnnouncement` scoped strictly to `TYPE_ANNOUNCEMENT` and `TYPE_NOTIFICATION_STATE_CHANGED`.
  - Removed false curtain drop on Home-to-Reels navigation by eliminating `triggerInstagramReelRefresh` from `handleViewClicked`.
  - Clicking the Reels navigation tab now strictly updates the index marker to 0 without dropping the curtain.
  - Refined Reels pull-to-refresh: strictly requires `(lastInstagramIndex == 0 || fromIndex == 0) && isReels` or explicit refresh containers (`refresh`, `swipe`), preventing normal backward scroll navigation from triggering refreshes.
  - Allowed `refresh` and `swipe` container view IDs in `isInstagramTargetScroll`.
  - Stream-installed debug build to device via ADB and reset daily scroll count and accumulated pixels to zero.
- v1.0.35 Release Bundle (versionCode 36): Production Release App Bundle for Google Play Console.
  - Bumped release `versionCode` to 36 and `versionName` to "1.0.35" in `app/build.gradle.kts`.
  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.35-release.aab`) and release APK (`dist/Clawse-v1.0.35-release.apk`).
  - Bundled the Dual Theme architecture (Sticker Pop Light and Midnight OLED Dark), Snapchat Spotlight and Facebook Reels protection, ViewPager settle bounce suppression, and zero-lag accessibility architecture into production.
- v1.0.35 Update: Strict Snapchat Curtain Scoping to Spotlight Reels Exclusively.
  - Restricted the curtain overlay in Snapchat to show exclusively when viewing Spotlight (Snapchat Reels).
  - Kept camera viewfinder, chats, friends messages, snap map, and stories completely free of the curtain overlay.
  - In `handleWindowStateChanged`, checks `isSnapchatSpotlightActive()` and immediately hides the overlay if user is on camera or other screens upon switching to Snapchat.
  - In `handleViewClicked`, immediately hides the overlay when tapping Camera, Chat, Map, or Stories tabs, and only shows when tapping Spotlight.
  - In `handleViewScrolled`, detects horizontal tab swipes across main tabs to hide or show the overlay based on whether Spotlight is active, and immediately hides overlay if scrolling on non-spotlight screens.
  - Re-compiled signed release Android App Bundle (`dist/Clawse-v1.0.35-release.aab`) and release APK (`dist/Clawse-v1.0.35-release.apk`).
- v1.0.35 Update 2: Elimination of Friend Snap Viewing False Triggers in Snapchat.
  - Resolved personal snaps received in chat triggering the curtain drop when opened.
  - Root cause: Snapchat uses its internal `opera_viewer` and `snap_player` multimedia engine for all snaps, which previously matched generic keywords in `spotlightKeywords` and `isSnapchatSpotlightActive`.
  - Removed `opera`, `story_viewer`, `snap_player`, and `playback_view` from `spotlightKeywords` and `isViewPagerScroll`.
  - Restricted Spotlight detection exclusively to explicit `spotlight` identifiers and selected `ngs_spotlight_icon_container` navigation tab.
  - Added explicit rejection for direct snaps, snap previews, and friend stories.
  - Re-compiled signed release Android App Bundle (`dist/Clawse-v1.0.35-release.aab`) and release APK (`dist/Clawse-v1.0.35-release.apk`).



- v1.0.36 Release Bundle (versionCode 37): Production Release App Bundle for Google Play Console.
  - Bumped release `versionCode` to 37 and `versionName` to "1.0.36" in `app/build.gradle.kts`.
  - Bundled strict Snapchat Spotlight scoping (friend snaps, stories, and chats completely excluded).
  - Bundled zero-lag accessibility loop and settle rebound filtering.
  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.36-release.aab`) and release APK (`dist/Clawse-v1.0.36-release.apk`).
- v1.0.36 Update: Fix Instagram Home Feed Scroll Rate & Unblock Settings Uninstall Pop-up.
  - Resolved Instagram Home Feed dropping the curtain too fast.
  - Root cause: `cls.contains("recycler")` in `isViewPagerScroll` falsely treated Instagram Home Feed `RecyclerView` as a full-screen discrete ViewPager, adding full screen height units (~2000px) on every post instead of finger scroll delta.
  - Removed generic `recycler` from `isViewPagerScroll`.
  - Strictly differentiated continuous scrolling on Instagram Home Feed (`pixelsToAdd = deltaY.toFloat()`) from discrete pagination on Instagram Reels (`screenHeight * diff * 0.85f`).
  - Resolved screen freeze and missing pop-up when tapping "Uninstall" in Android Settings.
  - Root cause: `checkAndApplyUninstallProtection` ran unconditionally when Guardian Lock was not enabled, immediately clicking `Cancel` and sending `GLOBAL_ACTION_BACK` which killed the system uninstallation dialog and froze Settings.
  - Gated anti-tamper interception strictly behind `isGuardianLockEnabled`.
  - Users without Guardian Lock can now uninstall cleanly via the standard Android confirmation dialog.
  - Re-compiled signed release Android App Bundle (`dist/Clawse-v1.0.36-release.aab`) and release APK (`dist/Clawse-v1.0.36-release.apk`).
  - Stream-installed updated release APK to connected phone via ADB.
- v1.0.37 Release Bundle (versionCode 38): Production Release App Bundle for Google Play Console.
  - Bumped release `versionCode` to 38 and `versionName` to "1.0.37" in `app/build.gradle.kts`.
  - Bundles Instagram Home Feed continuous scroll rate normalization.
  - Bundles Settings uninstallation confirmation pop-up unblocking (anti-tamper strictly gated to Guardian Lock).
  - Bundles pure Snapchat Spotlight scoping (excluding friend snaps, chats, and stories).
  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.37-release.aab`) and release APK (`dist/Clawse-v1.0.37-release.apk`).

- v1.0.38 Release Bundle (versionCode 39): 8-Bit Arcade (Retro Pixel) Theme & Casper Breed Integration.
  - Implemented third app theme: "8-Bit Arcade (Retro Pixel)" alongside "Sticker Pop (Light)" and "Midnight OLED (Dark)".
  - Built custom `PixelAwningView` rendering a striped honey-gold awning canopy with semicircular scalloped hem and a dynamic peeking cat companion.
  - Built custom `SegmentedProgressBar` drawing an 18-tick chunky retro tally bar for daily reel limit tracking.
  - Integrated open-source Google Silkscreen pixel typography (`silkscreen_bold.ttf`, `silkscreen_regular.ttf`) for headings, badges, and big pixel counters.
  - Added the 7th companion cat breed: "Casper" (ghostly pixel cat), extracted and normalized from `Cats/casper.png`.
  - Processed transparent animation loop frames `kitty_casper_0.png` through `kitty_casper_11.png` for curtain sway, loaf icon `kitty_casper_loaf.png`, and sticker asset `kitty_casper_sticker.png`.
  - Integrated Casper across all 3 themes in `activity_main_pixel.xml`, `activity_main_light.xml`, and `activity_main.xml`.
  - Added theme selection options in `showThemeSelectionDialog()` and `showMainMenuSheet()`.
  - Bumped release `versionCode` to 39 and `versionName` to "1.0.38" in `app/build.gradle.kts`.
  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.38-release.aab`) and release APK (`dist/Clawse-v1.0.38-release.apk`).

- v1.0.38 Update: App Info Anti-Tamper & 60-Second Cognitive Friction Timer.
  - Closed the force stop and data-clearing bypass loophole by enforcing anti-tamper directly upon opening App Info or Storage settings for Clawse.
  - When a user without a Guardian PIN opens Clawse settings in Android Settings, the 60-second cooling-off period (`BreathingFrictionActivity`) launches immediately to break impulsive dopamine cravings.
  - Prevented bypassing the friction screen via gesture or button back navigation by intercepting back presses to safely return to the home screen.
  - When the 60-second timer completes, users can tap "Proceed to Settings (5m Access)" which grants 5 minutes of unrestricted maintenance mode.
  - During active maintenance mode, users can freely modify permissions, clear storage, force stop, or uninstall without friction.
  - If Guardian Lock is active with a PIN, opening Clawse settings routes directly to `GuardianUnlockActivity` for PIN verification.
  - Initial setup permission flows (Accessibility and Overlay granting) are explicitly whitelisted so first-time onboarding is never blocked.
  - Built and installed the updated build directly to the connected phone via ADB.


- v1.0.39 Release Bundle (versionCode 40): 8-Bit Arcade Official Dark Theme & Interactive Cat Preview.

  - Transformed the 8-Bit Arcade theme into the official Dark theme of Clawse, sunsetting the legacy OLED theme.

  - Clawse now presents two canonical app themes: "Sticker Pop (Light)" (default) and "8-Bit Arcade (Dark)".

  - Built a rich dark arcade color palette: deep background (`#12111A`), card surfaces (`#1C1A27`), stroke boundaries (`#37334D`), honey-gold awning stripes (`#F2B723`), and Silkscreen pixel typography.

  - Resolved hero card cat visibility by separating the canopy awning (`PixelAwningView` 64dp) and companion preview (`ImageView` `ivHeroCatPreview` 86x86dp with gentle idle rotation sway) into an overlapping layout, eliminating canvas stripe clipping.

  - Resolved cat card click behavior: tapping any cat card in the 3x2 grid or Casper row now immediately previews the cat on the hero card and updates speech bubble quotes without popping open paywall modals prematurely.

  - Added dynamic action button (`btnEquipOrUnlock`) supporting "✓ [Breed] on duty", "Equip [Breed]", and "✨ Unlock [Breed]" states (paywall is triggered only when tapping the explicit unlock button).

  - Repointed modal glass blur hardware GPU effect to target the active layout root (`bDark.root` or `bLight.root`) rather than unattached legacy bindings.

  - Bumped release `versionCode` to 40 and `versionName` to "1.0.39" in `app/build.gradle.kts`.

  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.39-release.aab`) and release APK (`dist/Clawse-v1.0.39-release.apk`).

  - Stream-installed updated debug APK to connected phone (`000693485000641`) via ADB.

- v1.0.40 Release Bundle (versionCode 41): Restored Clean 8-Bit Dark Design, Hanging Cat Companion & Retro Dialogs.
  - Reverted deviations from the reference design to restore clean 3x2 cat grid and Casper row without bottom equip button or card badge clutter.
  - Implemented direct tap-to-equip for unlocked cats and tap-to-preview for locked cats (tapping a previewed locked cat or "Unlock breeds" triggers cosmetic paywall).
  - Fixed hero card companion preview to display the hanging cat sticker (`kitty_{breed}_sticker`) peeking from the awning canopy rather than the sleeping loaf icon shown after curtain drop.
  - Redesigned all 5 dark mode dialogs (`dialog_initial_setup`, `dialog_permission_setup`, `dialog_onboarding`, `dialog_change_limit`, and `dialog_progress_history`) with Silkscreen headings, retro input boxes (`#12111A`), and honey-gold action buttons (`#F2B723`).
  - Bumped release `versionCode` to 41 and `versionName` to "1.0.40" in `app/build.gradle.kts`.
  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.40-release.aab`) and release APK (`dist/Clawse-v1.0.40-release.apk`).
  - Stream-installed updated debug APK to connected phone (`000693485000641`) via ADB.

- v1.0.41 Release Bundle (versionCode 42): Play Store Blue Launcher Icon & Natural Pendulum Curtain Cat Swing.
  - Upgraded app launcher icon across all Android densities (`mdpi`, `hdpi`, `xhdpi`, `xxhdpi`, `xxxhdpi`, `anydpi-v26`, `drawable-nodpi`) and Play Store 512x512 asset from `Cats/playstore_icon7.png`.
  - Replaced legacy black launcher background with brand teal/blue (`#2E9FA2`), centering the Clawse pixel cat in the 66% adaptive icon safe zone.
  - Replaced curtain overlay tail-wagging mesh deformation with smooth pendulum swinging anchored at the paws on the wooden pole (`stickTop` pivot).
  - Synchronized curtain swing physics with the hero companion card (1800ms period, +/-3.2 degree arc, `AccelerateDecelerateInterpolator`).
  - Added view lifecycle management in `KittyCurtainView` (`onAttachedToWindow`, `onDetachedFromWindow`) to pause and resume animators without memory leaks.
  - Bumped release `versionCode` to 42 and `versionName` to "1.0.41" in `app/build.gradle.kts`.
  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.41-release.aab`) and release APK (`dist/Clawse-v1.0.41-release.apk`).
  - Stream-installed updated debug APK to connected phone (`000693485000641`) via ADB.

- v1.0.42 Release Bundle (versionCode 43): 8-Bit Dark Protection Panels Parity & Bottom Card Cleanup.
  - Aligned the 8-Bit Arcade Dark theme with Sticker Pop Light by restoring all 3 core protection panels under the "PROTECTION" header.
  - Panel 1: PIN Security & Daily Limit (`cardPinSecurity`) with PIN status, Set/Unlock PIN actions, collapsible protected settings (`llGuardianProtectedSettings`), daily reel cap numeric input (`etCustomLimit`), and per-app monitored switches.
  - Panel 2: Guardian Alerts (`cardGuardianProtection`) with bell icon, partner ping summary, and endpoint link configuration button (`btnConfigGuardianEndpoint`).
  - Panel 3: Device Owner Protection (`cardDeviceOwner`) with shield icon, ADB tamper status, and setup command clipboard copy button (`btnDeviceOwnerAdb`).
  - Removed unwanted standalone "Uninstall Now" card (`btnSelfDestructUninstall`) from the bottom of `activity_main_pixel.xml`.
  - Bumped release `versionCode` to 43 and `versionName` to "1.0.42" in `app/build.gradle.kts`.
  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.42-release.aab`) and release APK (`dist/Clawse-v1.0.42-release.apk`).
  - Stream-installed updated debug APK to connected phone (`000693485000641`) via ADB.

- v1.0.43 Release Bundle (versionCode 44): Strict Settings Timer Reset on Dismiss & Backgrounding Prevention.
  - Resolved the friction timer background bypass loophole in `BreathingFrictionActivity`.
  - Closing the popup via Back button, "Keep My Focus" button, outside card tap, Home gesture, or app switcher now immediately terminates the timer and finishes the activity.
  - Any subsequent attempt to open Clawse settings starts fresh with the full 60-second cooling-off countdown.
  - Replaced `FLAG_ACTIVITY_SINGLE_TOP` with `FLAG_ACTIVITY_CLEAR_TASK` in `KittyAccessibilityService` for clean task recreation.
  - Bumped release `versionCode` to 44 and `versionName` to "1.0.43" in `app/build.gradle.kts`.
  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.43-release.aab`) and release APK (`dist/Clawse-v1.0.43-release.apk`).
  - Stream-installed updated debug APK to connected phone (`000693485000641`) via ADB.
- v1.0.44 Release Bundle (versionCode 45): Staged Cat Purr & Growl Audio Feedback with Settings Toggle.
  - Implemented authentic acoustic cat audio feedback in two distinct stages as the curtain descends.
  - Stage 1 (50% drop / halfway down): Gentle soothing cat purr (3.5s 44.1kHz stereo PCM WAV `cat_purr_normal.wav`).
  - Stage 2 (75% drop): Agitated angry cat purr / low guttural growl and hiss (3.0s 44.1kHz stereo PCM WAV `cat_purr_angry.wav`).
  - Built `CatPurrSoundManager.kt` using Android `SoundPool` with `USAGE_ASSISTANCE_SONIFICATION` for zero-lag in-memory sound effect playback.
  - Connected `KittyOverlayManager.showOrUpdateOverlay` to trigger stage sounds when crossing 50% and 75% thresholds.
  - Added debounce logic: stages reset if curtain retracts below 40% or when daily scrolls reset, and audio immediately halts on overlay dismissal.
  - Added "CAT PURR AUDIO" configuration card (`cardPurrSound`) with enable/disable switch (`switchPurrSound`) and preview test buttons (`btnTestNormalPurr`, `btnTestAngryPurr`) to both 8-Bit Arcade Dark (`activity_main_pixel.xml`) and Sticker Pop Light (`activity_main_light.xml`) themes.
  - Stored user audio preference in `ScrollDataManager.isPurrSoundEnabled` (default `true`).
  - Bumped release `versionCode` to 45 and `versionName` to "1.0.44" in `app/build.gradle.kts`.
  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.44-release.aab`) and release APK (`dist/Clawse-v1.0.44-release.apk`).
- Unreleased fix: Profile reels over-dropped the curtain.
  - Opening a reel from a profile grid jumps the pager index; `KittyAccessibilityService` charged up to 3 reels (`coerceAtMost(3)`) for that one jump.
  - Discrete pagers now charge exactly one reel (`screenHeight * 0.85f`) per forward page advance.
  - Not yet built or device-tested. Open: add a minimal visual cue to the curtain drop (scope to confirm with user).
- Unreleased: Curtain drop cue and device install.
  - `KittyCurtainView` draws a faint 3-step shadow under the stick only while the drop animator runs (`dropShadowPaint`).
  - Debug APK installed on phone `000693485000641`; the old release-signed `com.clawse.app` was uninstalled first (signature mismatch, local data wiped).
  - Accessibility service, overlay, and notification permissions re-enabled via ADB.
  - Handshake responses answered in `Schema/Handshake/Handshake - ClawBack Device Check.md`.
- Unreleased: Debug builds now signed with the release key (`app/build.gradle.kts` `debug { signingConfig = release }`), so `adb install -r` keeps PIN and data. Debug APK cert SHA-256 matches `keystore/release.jks`.
- v1.0.45 (versionCode 46): Smooth curtain on hard flings, bounded history writes, release log stripping.
  - Root cause (reproduced on device): Instagram coalesces a hard fling into a few ~2500px scroll events 40-500ms apart, and each event restarted a 320ms ease-out that stopped dead, so the curtain moved in a staircase. Rendering itself was clean (0 janky frames, no slow UI thread).
  - `KittyCurtainView` now follows the target with a critically damped spring (`TimeAnimator` + `springStep`, omega 12 rad/s) that retargets without losing velocity and snaps instead of overshooting.
  - Sway and Saturn sprite animators only invalidate while the hanging cat is visible (`isSwinging()`); a fully locked or hidden curtain no longer redraws the full-screen overlay every frame (540 frames per 5s down to 3).
  - `ScrollDataManager.recordHistoryEntry` prunes entries older than 60 days, since the whole JSON is rewritten every 500ms while scrolling.
  - `proguard-rules.pro` strips `Log.v/d/i` from release (the service logged every scroll event).
  - New `CurtainSpringTest` replays a captured hard-fling event pattern: monotonic, no overshoot, no stall between bursts, converges.
  - Built `dist/Clawse-v1.0.45-release.aab` and `.apk` (release key). The phone runs the same APK re-signed with the machine debug key, because the 19:34 install is debug-key signed and the active device admin blocks uninstall.
  - Not device-verified visually: E2E flings hit today's limit (curtain fully locked), so motion is proven by the unit test only.
  - The build currently on the phone is still debug-key signed. The next install needs one more uninstall, then updates are in-place.
  - Antigravity re-enabled accessibility, overlay and notifications via ADB. The PIN must be set in the app. Awaiting on-device confirmation of the profile-reels fix and the drop shadow cue.
- v1.0.46 (versionCode 47): Full-app recheck, curtain moved to its own render thread, 9 gap fixes.
  - Root cause of the remaining hard-fling stall (measured with logs on device): the service main thread is saturated by accessibility events during a fling, and the overlay drew on that same thread, so updates landed 600-800ms late. `KittyOverlayManager` now owns a `ClawseOverlay` `HandlerThread`; all overlay view work runs there and the service calls it directly (no main-thread hop), keeping show/hide ordering.
  - Already-attached overlays always spring to new targets; same-package window changes used to snap the curtain mid-fling.
  - `KittyCurtainView` no longer starts infinite animators in its constructor (the never-attached preview inflated by `MainActivity` leaked them forever).
  - `DailyResetWorker` calls the date-based `checkAndPerformMidnightReset()` instead of `resetDailyCount()`; the 15 min flex window could fire before midnight and wipe the day.
  - `BillingManager.queryActivePurchases` mirrors Play both ways, so refunds and lapsed subscriptions revoke access.
  - `verifyPin` locks out for 60s after 5 wrong tries (all PIN entry points), with the remaining time shown.
  - Settings tamper checks are coalesced to one trailing check per 150ms, immediate on window changes (verified: App Info still opens the 60s friction screen).
  - Android 8 crash fixed: `scrollDeltaX/Y` are API 28+, now guarded (pagers still count via `fromIndex`).
  - Lint errors 5 to 0: removed redundant `onBackPressed` override, unused malformed string, `compileSdk` 36. `MainActivity` clears its handler on destroy.
  - E2E on phone (clean uninstall + reinstall, permissions and device admin re-granted via adb): two hard flings now drop the curtain in one continuous motion (138 to 399px over ~600ms, no stalls), 1 janky frame of 1279.
  - Built `dist/Clawse-v1.0.46-release.aab/.apk`; phone runs the release-key APK with today's count reset to 0.
- v1.0.47 Release Bundle (versionCode 48): Guardian Alerts role chooser.
  - Root cause: both roles (guardian phone generates a code; protected phone enters it) are implemented in `GuardianLinkManager.kt`, and the code-generating dialog (`showPairChildPhoneDialog`) and its trigger button (`btnPairChildPhone`) only exist in the legacy, never-shown `activity_main.xml`/`ActivityMainBinding` (inflated but never passed to `setContentView`). The two live themes (`activity_main_light.xml`, `activity_main_pixel.xml`) kept only the "enter code" side of the Guardian Alerts card, so two installs showed the identical "Link" -> "Enter Guardian Code" dialog with nothing able to produce a code.
  - Fix: `btnConfigGuardianEndpoint`'s click listener (wired separately for light and dark themes) now opens `showGuardianRoleChooserDialog()` first when no child-link exists yet, asking "Which phone is this?" with "This is the Guardian's phone" (reuses the already-working `showPairChildPhoneDialog`) vs "This is the phone to protect" (existing enter-code dialog). Already-linked phones skip straight to the existing edit flow.
  - Updated the "Enter Guardian Code" dialog's instructions to describe the chooser instead of the nonexistent "Show Pairing Code" button.
  - Bumped release `versionCode` to 48 and `versionName` to "1.0.47" in `app/build.gradle.kts`.
  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.47-release.aab`) and release APK (`dist/Clawse-v1.0.47-release.apk`); cert SHA-256 matches `keystore/release.jks`.
  - Debug build (same release key) clean-installed on phone `000693485000641` to verify compilation; the old app had a mismatched signature so it was uninstalled first, wiping local PIN/settings/guardian-link data on-device.
  - Not yet visually device-verified (the role chooser dialog itself wasn't tapped through on-device). Still missing: a persistent "manage my linked phones" view in the live themes (list/unlink paired devices) — the guardian side can generate and pair codes but has no on-screen status list afterward.
- v1.0.51 Release Bundle (versionCode 52): Guardian Top Container Transplant & Light Theme Badge Styling:
  - Fixed Guardian card dynamic relocation: added dedicated top container (`containerTopGuardian`) above `cardHeroFocus` and bottom protection container (`containerBottomGuardian`) in `activity_main_light.xml` and `activity_main_pixel.xml`.
  - Updated `adjustGuardianCardPosition(isGuardianMode)` in `MainActivity.kt` to transplant `cardGuardianProtection` between `containerBottomGuardian` and `containerTopGuardian`.
  - This eliminated cross-parent sibling index failures and pins the Guardian surveillance dashboard directly to the very top on Guardian devices.
  - Refined Sticker Pop theme contrast and badge styling on Light theme: eliminated neon green text clash on the pink card background by using `statusLine()` SpannableString (coloring only the bullet while keeping text in high-contrast `@color/sticker_ink`).
  - Swapped out dark mode badge `@drawable/bg_security_badge` on light mode in favor of authentic Sticker Pop pill `@drawable/bg_sticker_active_pill` with dark ink text for "Within Budget", and newly created `@drawable/bg_sticker_badge_limit_reached` (soft coral red with 2dp ink border) for "Limit Reached".
  - Bumped release `versionCode` to 52 and `versionName` to "1.0.51" in `app/build.gradle.kts`.
  - Compiled signed production Android App Bundle (`dist/Clawse-v1.0.51-release.aab`, 11.05 MB) for Google Play Store upload.
  - Compiled signed release APKs (`dist/Clawse-v1.0.51-release.apk` and `dist/ClawseGuardian-v1.0.51-release.apk`).
  - Installed both updated builds onto physical device `000693485000641` via ADB and verified on-screen top positioning.
- v1.0.50 Release Bundle (versionCode 51): Authentic 50% Cat Vocalization & Audio Volume Reduction.
  - Replaced muffled low-frequency purr at 50% curtain drop with an authentic, crystal-clear British Shorthair feline vocalization (`app/src/main/res/raw/cat_purr_normal.wav`, 1217 Hz, 44.1kHz 16-bit PCM stereo) so the warning sounds unmistakably like a cat through phone speakers.
  - Reduced default sound volume by 25%: lowered SoundPool playback stream multipliers in `CatPurrSoundManager.kt` from 0.90f/0.95f to 0.65f/0.70f, and scaled `cat_purr_angry.wav` audio samples by 25% (0.75x factor).
  - Updated audio preview buttons in Light and Pixel theme settings to "Test 50% Meow" and "Test 75% Growl".
  - Bumped release `versionCode` to 51 and `versionName` to "1.0.50" in `app/build.gradle.kts`.
  - Compiled signed production Android App Bundle (`dist/Clawse-v1.0.50-release.aab`, 11.05 MB) and release APKs (`dist/Clawse-v1.0.50-release.apk` and `dist/ClawseGuardian-v1.0.50-release.apk`).
  - Executed full clean install on connected phone `000693485000641`: wiped older packages (`com.clawse.app` and `com.clawse.guardian`), installed fresh v1.0.50 APKs, granted notifications, overlay permissions, and accessibility service hooks.
- v1.0.49 Release Bundle (versionCode 50): Dynamic Guardian Tab Top Positioning & Play Store Release Bundle.
  - Implemented dynamic card repositioning `adjustGuardianCardPosition(isGuardianMode)` in `MainActivity.kt`: when Guardian Mode is activated (`guardianModeLinkCodes.isNotEmpty()`), the Guardian surveillance card (`cardGuardianProtection`) is automatically moved to the very top of the layout (immediately before `cardHeroFocus`), placing child surveillance front-and-center while retaining local focus features below.
  - When Guardian Mode is not active (e.g. child mode or unlinked solo user), `cardGuardianProtection` rests in its default position immediately above `cardDeviceOwner`.
  - Bumped release `versionCode` to 50 and `versionName` to "1.0.49" in `app/build.gradle.kts`.
  - Compiled signed production Android App Bundle (`dist/Clawse-v1.0.49-release.aab`, 11.48 MB) using release keystore for Google Play Store upload.
  - Compiled signed release APKs `dist/Clawse-v1.0.49-release.apk` (standard child/solo) and `dist/ClawseGuardian-v1.0.49-release.apk` (guardian companion).
- v1.0.48 Bug Fix: Guardian Role Chooser & Action Listener Restoration
  - Root cause of missing role choice: `btnConfigGuardianEndpoint` in both `setupLightThemeListeners` and `setupPixelThemeListeners` was calling `showConfigureGuardianEndpointDialog()` directly rather than `showGuardianRoleChooserDialog()`. This forced both apps into the "Enter Code" screen with neither device able to generate a pairing code.
  - Rewired `btnConfigGuardianEndpoint` across all themes to `showGuardianRoleChooserDialog()`.
  - Removed target bypass in `showGuardianRoleChooserDialog()` so users can always choose or change roles explicitly ("This is the Guardian's phone" vs "This is the phone to protect").
  - Wired all missing Guardian surveillance action listeners across Light and Dark themes: `btnGuardianPairAnother` (`showPairChildPhoneDialog`), `btnUnlinkChildPhone` (`showUnlinkChildPhoneDialog`), `btnSendTestGuardianAlert` (`sendTestGuardianAlert`), and `btnUnlinkGuardianChild` (`showUnlinkFromGuardianDialog`).
  - Rebuilt and re-installed both `dist/Clawse-v1.0.48-release.apk` and `dist/ClawseGuardian-v1.0.48-release.apk` onto the connected phone.
- v1.0.48 Dual App Companion Setup: Dedicated "Clawse Guardian" package for side-by-side home screen and app drawer operation.
  - Due to Nothing OS restricting cloned apps (User 999) to OEM-whitelisted messaging apps and Android 15 Private Space hiding User 10 behind biometric lock containers, configured dynamic build parameters `-PappId=com.clawse.guardian` and `-PappName="Clawse Guardian"`.
  - Added `com.clawse.guardian` client registration directly to `app/google-services.json` so both apps seamlessly communicate with Firebase Firestore, Auth, and Cloudflare Worker push relay.
  - Successfully compiled `dist/ClawseGuardian-v1.0.48-release.apk` and installed it onto the device via ADB.
  - Both "Clawse" (child/protected mode) and "Clawse Guardian" (guardian surveillance mode) now sit side-by-side in the main user profile app drawer.
  - Resolved missing notification delivery root cause: notification channel `guardian_alerts` was only created inside the pair dialog, causing cold/background FCM pushes on Android 8+ to be dropped by the OS, and `dataManager.isChildModeEnabled` was never set on claiming a code, causing `GuardianAlertManager` to drop all tamper alerts.
  - Enforced notification channel creation on application startup in `MainActivity.onCreate()` and prompt `POST_NOTIFICATIONS` runtime permission whenever Guardian or Child protection is active.
  - Added new high-priority alert type `LIMIT_REACHED` in `GuardianAlertManager`, `GuardianMessagingService`, and Cloudflare Worker relay (`worker/src/index.js`), delivering an instant FCM push when the child hits their daily limit.
  - Deployed updated Cloudflare Worker relay to `https://clawback-guardian.clawback-guardian-worker.workers.dev`.
  - Updated `firestore.rules` allowing child devices to record `todayScrollCount`, `dailyLimit`, and `lastScrollTime` in `links/{code}`, and deployed rules to Firebase (`clawse-app`).
  - Implemented live child telemetry sync in `ScrollDataManager.kt` (debounced every 10s during active scrolling, forced immediately upon hitting the budget).
  - Built real-time Firestore snapshot listener in `GuardianLinkManager.listenToGuardianLinks` driving live UI updates on the guardian device without polling.
  - Redesigned Guardian Alerts section in both `activity_main_light.xml` (Sticker Pop) and `activity_main_pixel.xml` (Midnight OLED):
    - When acting as Guardian: displays dedicated "Guardian Mode" surveillance dashboard with child device name, live connection status dot, today's reel count (`45 / 100 reels today`), visual progress bar, budget status badge, "Link Another" button, and "Unlink" button.
    - When acting as Protected Child: displays "Protected Phone" card with guardian link code, protection status dot, "Send Test Alert" button, and "Unlink" button.
    - Preserved complete optionality: guardian phone continues to run its own local anti-doomscrolling focus limits and curtain while maintaining child surveillance in the Guardian section.
  - Bumped release `versionCode` to 49 and `versionName` to "1.0.48" in `app/build.gradle.kts`.
  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.48-release.aab`) and release APK (`dist/Clawse-v1.0.48-release.apk`).
  - Clean-installed and launched release APK directly on connected physical device via ADB.
- v1.0.52: Snapchat Spotlight scroll preservation, YouTube Shorts detection & Homepage toggle, and Home transition overlay fix.
  - Snapchat Spotlight Scroll Fix:
    - Root cause: `isSnapchatSpotlightScroll` previously rejected scrolls that lacked "spotlight" in their view ID, and called `overlayManager.hideOverlay()`.
    - This dismissed the curtain mid-scroll and left it hidden when switching back to Instagram.
    - Removed `overlayManager.hideOverlay()` call from `handleViewScrolled` so scroll events never kill the curtain.
    - Stripped `"story"` and `"opera"` from Snapchat `rejectKeywords` (Snapchat executes Spotlight inside its Opera multimedia engine).
    - Added fallback to `isSnapchatSpotlightActive()` during vertical scrolls.
  - YouTube Shorts Detection & Scroll Fix:
    - Root cause: `isYouTubeShortsScroll` previously rejected views containing `elements_recycler_view`, `pane_fragment`, or `player_view`, which are standard host components in modern YouTube Shorts.
    - Created robust `isYouTubeShortsActive()` inspector detecting Shorts containers, selected pivot tab, remix and dislike controls.
    - Expanded `isViewPagerScroll` depth to 10 and added `ScrollDataManager.PKG_YOUTUBE` to discrete page snap fallback so discrete swipes always advance the curtain down.
  - YouTube-to-Home Persistence Fix:
    - Root cause: Android 11+ package visibility restrictions blocked resolving the system launcher via `packageManager.resolveActivity` without `<queries>`.
    - Additionally, YouTube entering Picture-in-Picture (PiP) left an active window on screen, preventing dismissal.
    - Added `<queries>` intent filter in `AndroidManifest.xml` for `CATEGORY_HOME`.
    - Added `getActiveForegroundPackage()` inspecting the interactive window stack and skipping `isInPictureInPictureMode` windows.
    - Routed `AccessibilityEvent.TYPE_WINDOWS_CHANGED` alongside `TYPE_WINDOW_STATE_CHANGED` to instantly detect transitions back to Home launcher or non-monitored apps.
  - Configurable YouTube Scope Toggle:
    - Added user-facing toggle `switchYouTubeAllVideos` ("Cover All YouTube (Feed & Videos)") under YouTube switch across all 3 layout themes (`activity_main.xml`, `activity_main_light.xml`, `activity_main_pixel.xml`).
    - Defaults to `false` (Shorts only), enabling users to toggle protection across all YouTube videos and feeds on demand.
    - Added `isYouTubeAllVideosEnabled` in `ScrollDataManager.kt` and wired listeners in `MainActivity.kt`.
- v1.0.53: Snapchat Spotlight continuous swiping responsiveness and upward cooldown fix.
  - Root Cause Analysis:
    - In short-form video feeds without adapter index advancement (like Snapchat Spotlight), an excessive 1200ms upward scroll cooldown (`UPWARD_SCROLL_COOLDOWN_MS`) was triggered by tiny finger lift-off micro-jitters (`deltaY < -10`).
    - Furthermore, during that 1200ms lockout, `updatePkgIndex(fromIndex)` silently advanced `lastIndex` without dropping the curtain.
    - In addition, an intra-swipe branch (`else if (deltaY > 15)`) intercepted discrete video swipes and accumulated tiny 15-30 raw pixel distances instead of discrete page drops.
    - This forced the user to stay on a video for over 1.2 seconds for the settle snap event to fire and pull the curtain down.
  - Fixed Upward Cooldown & Backward Thresholds:
    - Reduced `UPWARD_SCROLL_COOLDOWN_MS` from 1200ms to 250ms (the duration of physical settle animations).
    - Raised backward swipe threshold to `deltaY < -60` so normal finger lift-off tremor never triggers a false backward scroll penalty.
    - Removed `updatePkgIndex(fromIndex)` during the settle cooldown window so indices are not poisoned before curtain drops.
  - Discrete Swipe Gesture Advance:
    - Added dedicated discrete swipe advance for short-form pagers with a 350ms gesture debounce (`DISCRETE_SWIPE_DEBOUNCE_MS`).
    - Forward swipes immediately drop 1 full video (`screenHeight * 0.85f`) without requiring a 1-second pause.
    - Retained state in `isSnapchatSpotlightActive()` to prevent transient null roots during fast flings from discarding scroll events.
  - Clean Installation & Verification:
    - Bumped `versionCode` to 54 and `versionName` to "1.0.53".
    - Compiled and installed release build directly onto connected physical device via ADB with active accessibility permissions.
- v1.0.54: YouTube Shorts false pull-up curtain drop and active playing detection fix.
  - Root Cause Analysis:
    - 1. YouTube Shorts Playing Rejection: `isYouTubeShortsActive()` contained a check rejecting views with `com.google.android.youtube:id/time_bar`. Modern YouTube Shorts displays a progress time bar while playing, causing `isYouTubeShortsActive()` to return false and discard all forward scrolls while the video was playing.
    - 2. Pull-up & Snap-back False Triggers: In discrete pagers with adapter indices (`fromIndex >= 0`), an unconstrained `else if (deltaY > 20)` gesture fallback was running even when `fromIndex == lastIndex`. Whenever a user touched and pulled up slightly without loading the next short, or when the view snapped back, the service charged a full reel drop.
    - 3. Settle Snap False Triggers: A fallback checking `deltaY >= 0` fired during backward swipe settle snap animations (`deltaY == 0`), pulling the curtain down when navigating backwards.
  - Architectural Fixes:
    - Removed `time_bar` from `isYouTubeShortsActive()`, added state retention `isYouTubeShortsCurrentlyActive`, and verified Shorts containers, tabs, and action buttons.
    - Gated adapter-indexed pagers (Instagram Reels, YouTube Shorts): strictly drop only when `fromIndex > lastIndex`. When `fromIndex == lastIndex` (user pulled up slightly or stayed on same video) or `fromIndex < lastIndex` (backward navigation), curtain drops are strictly prohibited.
    - Restricted gesture-based swipe advances (`deltaY > 30` with 350ms debounce) exclusively to unindexed pagers where `fromIndex < 0` (e.g. Snapchat Spotlight).
    - Removed ambiguous `deltaY >= 0` settle snap fallback that was falsely triggering on backward settle animations.
  - Verification & Distribution:
    - Bumped `versionCode` to 55 and `versionName` to "1.0.54".
    - Built release APK (`app/build/outputs/apk/release/app-release.apk`) signed with project release key.
- v1.0.55: Toni & Cypher companion additions, preview curtain fabric reveal, cohesive UI theming, and force stop guardian alerting.
  - Preview Curtain Drop Adjustment:
    - Adjusted preview target drop percentage in `MainActivity.kt` from `0.40f` to `0.52f`.
    - This drops the pole slightly down and reveals the striped curtain fabric above the cat in the companion preview.
  - New Companion Cats (Toni & Cypher):
    - Added `TONI` (stealth ninja cat) and `CYPHER` (cyber calico hacker cat) to `CatBreed` in `KittyCurtainView.kt`.
    - Extracted transparent sprites, loaves, and stickers into `res/drawable-nodpi/`.
    - Configured precise pole stick ratios, aspect ratios, and custom loaf renderings.
    - Added chips to `activity_main.xml`, cards to `activity_main_light.xml`, and cards to `activity_main_pixel.xml`.
    - Integrated equip/unlock states, cosmetic pack mappings, and theme selection in `ScrollDataManager.kt` and `MainActivity.kt`.
  - Cohesive UI Theming:
    - Guardian Role Selection: Created `dialog_guardian_role_light.xml` and `dialog_guardian_role.xml` with card selections, typography, and glass blur matching the active theme.
    - Three-Dot Overflow Menu: Created `sheet_main_menu_light.xml` and styled `sheet_main_menu.xml` for 8-Bit Dark Mode with SilkScreen fonts and retro borders.
    - Uninstall / Cooling-Off Friction Timer Screen: Re-themed `BreathingFrictionActivity` with `activity_breathing_friction_light.xml` and `activity_breathing_friction.xml`, styling cards, countdown ring, and buttons according to the active theme.
  - Force Stop Alerting:
    - Added `EVENT_FORCE_STOP_ATTEMPT` with high priority push notifications in `GuardianAlertManager.kt`.
    - Intercepted force stop or data clear attempts in `KittyAccessibilityService.kt` to alert the guardian immediately.
  - Verification & Distribution:
    - Bumped `versionCode` to 56 and `versionName` to "1.0.55".
    - Compiled signed release build and installed directly onto physical test device via ADB.
- v1.0.56: Hero preview curtain fabric reveal and symmetrical 3x3 cat grid gap resolution.
  - Root Cause Analysis:
    - 1. Missing Curtain Fabric in Active Light Mode: `MainActivity.kt` inflates `activity_main_light.xml` for light mode and `activity_main_pixel.xml` for dark mode (`activity_main.xml` is never displayed). In `activity_main_light.xml`, the companion card hard-pinned `viewYellowRod` to `marginTop="-8dp"` with no curtain fabric view, making the cat hang directly from the ceiling.
    - 2. Huge Gap Below Cat Selection: In `activity_main_light.xml`, Row 3 placed Casper, Toni, and Cypher inside a horizontal `LinearLayout` where each child card had `layout_width="match_parent"`. Casper took the entire screen width, pushed Toni and Cypher off-screen, and left an empty vertical gap before the action button and protection section.
  - Architectural & Visual Fixes:
    - Added `viewHeroCurtainFabric` (`bg_hero_curtain_fabric.xml`) at the top of the hero focus card in `activity_main_light.xml`.
    - Lowered `viewYellowRod` to `marginTop="26dp"` and `ivHeroCat` to `marginTop="28dp"`, cleanly revealing the pleated curtain fabric above the pole while keeping cat paws gripping the pole.
    - Dynamically tinted `viewHeroCurtainFabric` in `MainActivity.kt` based on the selected cat breed's curtain theme palette.
    - Converted Row 3 into a clean, symmetrical 3-column row (`layout_width="0dp"`, `layout_weight="1"`, `layout_height="136dp"`) containing Casper, Toni, and Cypher.
    - Normalized bottom margins so the equip button and `Protection` header transition smoothly with zero awkward gap.
    - Applied matching symmetrical 3-column grid structure in `activity_main_pixel.xml` for Dark Mode consistency.
  - Verification & Distribution:
    - Bumped `versionCode` to 57 and `versionName` to "1.0.56".
    - Compiled signed release build and installed directly onto physical device `000693485000641` via ADB.
    - Captured device screen verification showing the pleated curtain header and the 3x3 cat grid.
- v1.0.57: Authentic live `KittyCurtainView` hero integration and peeking cat drawer bottom sheet.
  - Live Hero Curtain Engine Integration:
    - Replaced the static yellow rod, xml fabric, and static sticker in `cardHeroFocus` (`activity_main_light.xml`) with the authentic `KittyCurtainView`.
    - Added `catHorizontalBias` (0.80f) and `cornerRadius` (26dp) in `KittyCurtainView.kt` so the live curtain draws its fabric, pole, and swaying cat seamlessly inside the hero card while keeping the left stats clear.
    - Added playful tug-and-bounce touch feedback when the hero curtain is tapped.
    - Tapping any cat updates `heroCurtainView.applyTheme()` in real-time, matching the exact scrolling overlay on Reels and Shorts.
  - Compact Cat Preview with Faded Drawer Trigger:
    - Capped the main dashboard cat section height to 215dp (`containerCatPreview`).
    - Row 1 (Ginger, Tabby, Saturn) displays fully.
    - Row 2 (Rolex, Salmon, Katrina) peeks out with its cute circular loaf icons.
    - Added a linear gradient fade overlay (`bg_faded_cat_drawer_overlay.xml`) with a centered pill button `🐾 View all 9 cats ▾`.
  - Cat Companions Bottom Sheet Drawer:
    - Built `sheet_cat_drawer_light.xml` and `sheet_cat_drawer.xml` with drag handle, title, close button, and a 3x3 grid of all 9 cats.
    - Wired `showCatDrawerSheet()` in `MainActivity.kt` with dynamic selection, instant hero preview synchronization, and equip/unlock actions.
  - Verification & Distribution:
    - Bumped `versionCode` to 58 and `versionName` to "1.0.57".
    - Compiled signed release build and installed onto physical test device `000693485000641`.
    - Captured live screenshots verifying both the authentic hero curtain and the peeking drawer flow.
- v1.0.58: Interactive hero preview card inside cat showcase drawer with horizontal breed carousel.
  - User Pain Point Addressed:
    - Previously, opening the cat drawer forced users to select a cat without seeing its live animated curtain, requiring them to dismiss the sheet to check what the cat looked like.
  - Architectural & Visual Fixes:
    - Embedded `cardDrawerHero` (`height="210dp"`) at the top of both light and dark mode drawer bottom sheets (`sheet_cat_drawer_light.xml` and `sheet_cat_drawer.xml`).
    - Added an independent instance of `KittyCurtainView` (`drawerHeroCurtainView`) configured with `catHorizontalBias = 0.80f` and `cornerRadius = 22dp`.
    - Included breed badge tag, cat name, personality bio, and live speech bubble inside the drawer hero card.
    - Replaced vertical grid inside drawer with a fast horizontal scrolling carousel (`HorizontalScrollView`) displaying all 9 cats with high-density cards.
    - Tapping any cat card in the carousel instantly updates `drawerHeroCurtainView`, personality bio, speech bubble, and equip action button without dismissing the sheet.
    - Dismissing or equipping updates the main dashboard hero preview in sync.
  - Verification & Distribution:
    - Bumped `versionCode` to 59 and `versionName` to "1.0.58".
    - Compiled signed release build and installed directly onto physical device `000693485000641` via ADB.
    - Verified build output and stream install succeeded.
- v1.0.59: Cypher companion art de-noising & review box sizing normalization.
  - Root Cause Analysis:
    - 1. Background Dotted Noise: The raw slice of Cypher in `Cats/cypher.png` contained compressed near-white noise pixels (`[191..230]`). When keyed with a simple threshold, over 28,000 grayish specks were left with solid opacity (`alpha = 255`), producing noticeable dotted noise around the cat sprite. In addition, the loaf sprite in `kitty_cypher_loaf.png` contained over 5,000 hazy noise pixels.
    - 2. Cypher Over-Sizing in Review Box: In `KittyCurtainView.kt`, cat height was calculated via `catH = catW / aspectRatio`. Because Cypher is a slender cat (aspect ratio ~0.369 compared to ~0.540 for Ginger/Tabby/Toni), keeping `catW` identical caused `catH` to inflate to 630px (42% taller than standard breeds). This blew past the review box bounds (`height = 210dp`) and made Cypher look gigantic.
  - Art Asset Cleanup:
    - Re-extracted the full hanging Cypher sprite from `Cats/cypher.png` using flood-fill edge segmentation and connected component isolation.
    - Eliminated 100% of background noise specks, leaving a clean contiguous foreground cat component (393x1066) with smooth transparent borders.
    - Saved clean assets to `kitty_cypher_0.png` and `kitty_cypher_sticker.png`.
    - Cleaned and isolated `kitty_cypher_loaf.png` (128x128), stripping out all 5,000+ noisy background pixels.
  - Review Box & Curtain View Sizing Normalization:
    - In `KittyCurtainView.kt`, standardized Cypher's vertical scale to the standard hanging cat height (`catH = baseCatW / 0.540f`).
    - Derived Cypher's width proportionally (`catW = catH * (393f / 1066f)`), maintaining its slender body profile while ensuring its paws, head, and body visually match Ginger, Tabby, Rolex, Toni, and Casper.
    - Configured precise pole gripping ratios (`stickTopRatio = 28f / 1066f`, `stickBotRatio = 75f / 1066f`).
    - Added height clamping in `drawFullSleepyCat` to prevent tall sprites from overflowing during 100% full lock.
  - Verification & Distribution:
    - Bumped `versionCode` to 60 and `versionName` to "1.0.59" in `app/build.gradle.kts`.
    - Compiled signed release APK (`dist/Clawse-v1.0.59-release.apk`, 10.91 MB).
    - Compiled signed Google Play Store production bundle (`dist/Clawse-v1.0.59-release.aab`, 13.04 MB).
- v1.0.60: Popup review box size parity with main blue box & element collision resolution.
  - Root Cause Analysis:
    - In `sheet_cat_drawer_light.xml`, the review box (`cardDrawerHero`) had a hardcoded height of `210dp`, whereas the main screen blue box (`cardHeroFocus`) is `360dp`.
    - In that constrained 210dp space, the personality description `drawerTvCatDesc` ran directly into the bottom-aligned speech bubble `drawerLayoutSpeechBubble`, causing overlapping text and visual collision.
  - Architectural & Visual Fixes:
    - Matched the popup review box (`cardDrawerHero`) to the exact size of the main dashboard blue box (`height="350dp"`, padding 16dp / 20dp).
    - Expanded `drawerHeroCurtainView` height to 250dp, giving the swaying companion cat identical space and presence as on the home screen.
    - Repositioned `drawerLayoutSpeechBubble` to sit naturally below `drawerTvCatDesc` (`layout_below="@id/drawerTvCatDesc"` with 16dp margin) rather than anchoring to bottom, completely eliminating text and card collision.
    - Applied matching spacious proportions to dark theme drawer review box (`sheet_cat_drawer.xml`).
    - Configured `BottomSheetBehavior` to initialize in `STATE_EXPANDED` with `skipCollapsed = true` so the entire drawer opens smoothly and fully.
  - Verification & Distribution:
    - Bumped `versionCode` to 61 and `versionName` to "1.0.60" in `app/build.gradle.kts`.
    - Compiled signed release APK (`dist/Clawse-v1.0.60-release.apk`, 10.91 MB) and installed to connected phone `000693485000641` via ADB.
    - Compiled signed Google Play Store production bundle (`dist/Clawse-v1.0.60-release.aab`, 13.04 MB).
- v1.0.61: Baked-in wooden curtain rod removal from Casper, Toni, and Cypher sprites.
  - Root Cause Analysis:
    - In earlier cat breeds (Ginger, Tabby, Rolex, Salmon, Katrina), the sprite images only contained the cat's body and paws.
    - The screen-wide horizontal wooden pole was drawn independently on the canvas by `KittyCurtainView.drawExtendedStick`.
    - When the companion cat sways in pendulum motion (`canvas.rotate(swayAngle, centerX, pivotY)`), earlier cats sway naturally while their paws grip over the stationary pole.
    - In Casper, Toni, and Cypher, horizontal wooden rod fragments were accidentally baked directly into the sprite PNGs.
    - As a result, the baked-in wooden rod tilted and rotated back and forth with the cat, creating an unnatural visual disconnect against the stationary screen-wide wooden pole.
    - In addition, Cypher had residual checkerboard transparency noise between its arms and above its head.
  - Art Asset Cleanup & De-Noising:
    - Toni (`kitty_toni_0.png` and `kitty_toni_sticker.png`): Cleared the horizontal wood bar and its bottom shadow fringe (`y in [30..128]`) outside the paws (`x < 129` and `x > 598`) and between the paws (`x in [265..463]`).
    - Both of Toni's paws, claws, and black pixel outlines remain 100% intact, gripping cleanly over the canvas-drawn wooden rod.
    - Cypher (`kitty_cypher_0.png` and `kitty_cypher_sticker.png`): Removed the wooden rod at `y in [25..76]` outside the paws (`x < 62`, `x > 342`) and between paws (`x in [148..256]`).
    - Executed boundary-constrained flood fill to clear all residual checkerboard noise between the arms and above the head down to the cat's black outline.
    - Casper (`kitty_casper_0.png`, `kitty_casper_full.png`, `kitty_casper_sticker.png`, and `kitty_casper_1..11.png`): Erased the wooden tabs protruding on the left and right (`x < 50` and `x > 152`) and between the ears (`x in [79..126]`), preserving the cat's ears, forehead, and paws.
  - Verification & Distribution:
    - Verified all cleaned sprites visually and confirmed zero isolated stray pixels.
    - Bumped `versionCode` to 62 and `versionName` to "1.0.61" in `app/build.gradle.kts`.
    - Compiled signed release APK (`dist/Clawse-v1.0.61-release.apk`, 10.81 MB) and installed onto phone `000693485000641` via ADB.
    - Compiled signed Google Play Store production bundle (`dist/Clawse-v1.0.61-release.aab`, 12.93 MB).
    - Verified successful launch on device.
- v1.0.62: Real-Time Guardian Uninstallation Defense, Missed Heartbeat Alerts, and Live Dashboard Status.
  - Root Cause Analysis:
    - In `KittyAccessibilityService.kt`, accessibility node inspection had a depth cap of 8 levels and max 40 items in `extractVisibleTexts`.
    - Modern Material 3 and Google PackageInstaller uninstaller dialogs nest views 10 to 12 levels deep, causing the dialog body, app label, and cancel buttons to be missed.
    - Launcher icon long-pressing and drag events only checked `event.text` rather than `event.contentDescription`, leaving `lastClawseInteractionTs` un-refreshed when users touched the Clawse launcher icon.
    - Dialog cancellation only queried `android:id/button2`, missing modern Google PackageInstaller cancel button resource IDs.
    - In `GuardianAlertManager.kt`, alerts were skipped if `linkCode.isEmpty() && !dataManager.isChildModeEnabled`, blocking custom webhook/endpoint dispatches.
    - In the Cloudflare Worker relay (`worker/src/index.js`), `MISSED_CHECK_IN_HOURS` was set to 6 hours, leaving an uninstalled child phone displayed as "Active" for 6 hours.
    - The Cloudflare Worker relay did not persist alerts into Firestore `links/${code}`, so Guardian phones only received FCM push notifications without dashboard banner visibility.
  - Fixes & Implementations:
    - `KittyAccessibilityService.kt`: Expanded traversal depth to 15 levels and 100 items, and captured `node.viewIdResourceName`.
    - Added dynamic package manager app label resolution and checked `event.contentDescription` during launcher interactions.
    - Expanded recent interaction window to 120 seconds and refreshed timestamps whenever Clawse is viewed in Settings.
    - Upgraded uninstallation dialog dismissal to invoke `performGlobalAction(GLOBAL_ACTION_BACK)` and `performGlobalAction(GLOBAL_ACTION_HOME)`, clicked vendor cancel buttons (`cancel_button`, `button2`, `cancel`), dispatched `EVENT_UNINSTALL_ATTEMPT`, and locked the screen with `GuardianUnlockActivity` or `BreathingFrictionActivity`.
    - `worker/src/index.js`: Reduced `MISSED_CHECK_IN_HOURS` to 1 hour, added `"FORCE_STOP_ATTEMPT"` to `ALERT_TYPES` and `URGENT_TYPES`, and added Firestore patching of `lastAlert` so Guardian phones receive immediate alert updates in Firestore.
    - Deployed live Cloudflare Worker relay update.
    - `GuardianLinkManager.kt`: Added `lastAlertTitle`, `lastAlertBody`, and `lastAlertTime` to `LinkStatus`, added stale heartbeat evaluation (> 35 mins) so `isOffline` triggers on dead child devices without waiting for worker sweep, and added explicit `User-Agent` to prevent Cloudflare 403 blocks.
    - `MainActivity.kt`: Enhanced Guardian views in both Light and Dark themes to display live alert banners (`🚨 ${paired.lastAlertTitle}`) and mark dead/uninstalled child phones immediately as `● Offline / Uninstalled · last check-in $seen` in red.
  - Verification & Distribution:
    - Bumped `versionCode` to 63 and `versionName` to "1.0.62" in `app/build.gradle.kts`.
    - Compiled signed release APK (`dist/Clawse-v1.0.62-release.apk`, 10.81 MB) and installed onto physical phone `000693485000641` via ADB.
    - Compiled signed Google Play Store production bundle (`dist/Clawse-v1.0.62-release.aab`, 12.93 MB).
    - Verified package `com.clawse.app` v1.0.62 running on device.
- Audio Sound Pack Update & Staged Vocalization Enhancement:
  - Replaced legacy raw WAV audio files (`cat_purr_normal.wav` and `cat_purr_angry.wav`) with three new authentic MP3 audio files provided in `Cats/`:
    - `Cats/50% sound.mp3` -> `app/src/main/res/raw/cat_purr_50.mp3` (Stage 1: triggers when curtain drop reaches 50%).
    - `Cats/75% sound.mp3` -> `app/src/main/res/raw/cat_purr_75.mp3` (Stage 2: triggers when curtain drop reaches 75%).
    - `Cats/end sound'.mp3` -> `app/src/main/res/raw/cat_purr_end.mp3` (Stage 3: triggers when doomscroll limit is reached and curtain closes completely at >= 98%).
  - Refactored `CatPurrSoundManager.kt` to load all three stages into `SoundPool` with 3 max streams:
    - Added Stage 3 threshold check at `dropPercentage >= 0.98f` triggering `playEndSound()`.
    - Added `play50Sound()`, `play75Sound()`, and `playEndSound()` methods with backwards-compatible aliases `playNormalPurr()` and `playAngryPurr()`.
  - Updated audio test buttons and subtitle descriptions in both Sticker Pop Light (`activity_main_light.xml`) and 8-Bit Arcade Dark (`activity_main_pixel.xml`):
    - Added "Test End" preview button (`btnTestEndSound`) alongside "Test 50%" and "Test 75%".
    - Updated subtitle description to "Audio cues at 50%, 75%, and curtain lock."
  - Wired `btnTestEndSound` click listeners in `MainActivity.kt` across both Light and Dark themes.
  - Verified build and tests via `./gradlew assembleDebug` and `./gradlew testDebugUnitTest`.
  - Stream-installed updated debug APK onto connected phone (`000693485000641`) via ADB and launched `MainActivity`.

- Per-App Time-Based Foundations, Active Schedules & Remote Guardian Control:
  - Architecture & Data Model:
    - Added `AppRule` data model in `ScrollDataManager.kt` supporting per-app monitoring mode (`MODE_REELS` vs `MODE_TIME`), custom reel limits, daily active minutes limits, and scheduled allowed hours (`startHour:startMinute` to `endHour:endMinute`).
    - Outside of active allowed hours, `isWithinActiveHours()` evaluates to false, locking the curtain down at 100% with no bypass.
    - Added real-time app usage second accumulation in `ScrollDataManager.kt` tracked in `appUsageSecondsMap` and backed by persistent SharedPreferences, with automatic midnight resets.
    - Added full JSON serialization and deserialization (`getAllAppRules`, `saveAppRule`, `saveAllAppRules`, `parseAppRules`, `serializeAppRules`, `exportAppRulesJson`, `importAppRulesJson`).
    - Extended `getDropPercentage(screenHeight, packageName)` to calculate curtain drop by elapsed active seconds when in time mode or by scrolled reels in reels mode.
  - Remote Guardian Firebase Pipeline:
    - Updated `firestore.rules` on production Firebase project `clawse-app` to authorize Guardian UIDs to patch `appLimits`, `dailyLimit`, and `lastLimitsUpdate` on `links/{code}`.
    - Deployed updated rules via Firebase CLI.
    - Enhanced `GuardianLinkManager.kt` with `appLimits` field in `LinkStatus`, `pushChildAppLimits()` mutation, and real-time Firestore listener `listenToChildLink(context)` on child devices for instant remote sync.
  - Accessibility Service Live Time Tracking:
    - Updated `KittyAccessibilityService.kt` to tick active seconds every 1,000ms while a monitored package is active in foreground.
    - Updated curtain drop percentage and alert evaluations dynamically during active screen time.
    - Registered child link Firestore snapshot listener upon service connect to immediately pull Guardian limit updates.
  - UI & Interaction Flow:
    - Created responsive modal dialog layouts `dialog_app_rule_config_light.xml` and `dialog_app_rule_config.xml` with mode toggle (Reels vs Minutes), input field, schedule toggle, and `TimePickerDialog` launchers.
    - Added per-app configure buttons (`btnConfigInstagram`, `btnConfigYouTube`, `btnConfigSnapchat`, `btnConfigFacebook`) in both Light and 8-Bit Dark settings cards.
    - Added "Manage Child App Limits" (`btnGuardianManageChildLimits`) to Guardian view cards in both Light and Dark themes, opening child app selector and remote rule editor.
  - Verification & Deployment:
    - Verified compilation with `./gradlew assembleDebug` and unit tests with `./gradlew testDebugUnitTest`.
    - Stream-installed debug build to physical device `000693485000641` via ADB.
    - Confirmed process running and focused with zero runtime exceptions.

- Three-Dot Menu Protected Apps Management & 24-Hour Cooling-Off Enforcement:
  - Three-Dot Menu Integration:
    - Added "Target Apps & Limits" (`menuItemTargetApps`) into the top-right menu sheet across both 8-Bit Arcade Dark (`sheet_main_menu.xml`) and Sticker Pop Light (`sheet_main_menu_light.xml`).
    - Gives users full post-startup access to choose and reconfigure monitored apps anytime, even after the initial startup popup is completed.
  - Dedicated Post-Startup Apps & Foundations Dialog:
    - Created `dialog_target_apps_light.xml` and `dialog_target_apps.xml`.
    - Features app status rows for Instagram, YouTube, Snapchat, and Facebook, plus YouTube all-videos vs shorts scoping.
    - Each row displays live status badges ("Active", "Pending turn-off tomorrow at 00:00", or "Off") and foundation summaries.
    - Added direct "Limits" buttons opening granular per-app reels vs minutes and active schedule configuration.
  - Strict 24-Hour Cooling-Off for Switching Apps Off:
    - Turning protection ON for any app takes effect immediately without restriction.
    - Turning protection OFF is strictly prohibited from taking effect instantly during an active day.
    - Toggling an app OFF triggers the 24-hour cooling-off prompt and schedules the disable to apply at tomorrow's midnight reset (00:00).
    - In `ScrollDataManager.kt`, added `isAppPendingDisable`, `setAppPendingDisable`, and `setAppMonitoredImmediate`.
    - Synchronized `checkAndPerformMidnightReset()` to safely deactivate `AppRule.isEnabled` in `KEY_APP_RULES` at midnight when pending disable flags trigger.
    - Enforced the same invariant inside `showAppRuleDialog()` save actions to close any potential bypasses.
  - Verification & Deployment:
    - Passed compilation via `./gradlew assembleDebug` and unit tests via `./gradlew testDebugUnitTest`.
    - Stream-installed and launched debug build on connected physical device `000693485000641` via ADB.

- YouTube Shorts Inverted Scroll Direction and Settle Rebound Fix:
  - Root Cause Diagnosis:
    - Logcat analysis of real device `TYPE_VIEW_SCROLLED` events on `com.google.android.youtube:id/reel_player_underlay` revealed YouTube Shorts reports raw finger displacement rather than content scroll offset.
    - Swiping upwards to advance to the next Short produces negative delta (`dy < -60`), which was being discarded by the upward scroll filter.
    - Swiping downwards to return to a watched Short produces positive delta (`dy > 60`), which was triggering false forward reel advances.
    - Snap-settle fling animations emitted opposite rebound deltas within 50-200ms of each swipe.
  - Direction Normalization & Rebound Debounce:
    - In `KittyAccessibilityService.kt`, introduced `effectiveDeltaY = if (isYouTubeShorts) -deltaY else deltaY` so forward swipes are normalized to positive delta across all platforms.
    - Added discrete pager debounce guard (`now - lastDiscreteSwipeTs < DISCRETE_SWIPE_DEBOUNCE_MS`) to swallow intra-swipe slices and settle rebounds before backward scroll evaluation.
    - Increased `UPWARD_SCROLL_COOLDOWN_MS` to 400ms to eliminate rebound curtain drops after backward navigation.
    - Added `com.google.android.youtube:id/reel_player_underlay` to `shortsIds` and view check filters for instant zero-latency Shorts detection.
  - Verification & Deployment:
    - Passed compilation via `./gradlew assembleDebug` and unit tests via `./gradlew testDebugUnitTest`.
    - Stream-installed updated debug APK onto connected device `000693485000641` via ADB and launched `MainActivity`.
    - Confirmed `KittyAccessibilityService` connected and actively monitoring.

- Browser Overlay Leak Elimination & Strict Monitored Package Whitelisting:
  - Root Cause Diagnosis:
    - Logcat analysis revealed `com.brave.browser` was triggering `Scroll ignored: Not on allowed target screen` inside `handleViewScrolled`.
    - `ScrollDataManager.getDefaultAppRule()` contained a fallback wildcard `else -> true`, causing `isPackageMonitored("com.brave.browser")` to evaluate to true for all non-monitored packages.
    - When entering the browser, `handleWindowStateChanged` treated the browser as a monitored target app and attached the curtain overlay.
  - Strict Target Whitelisting & Leak Prevention:
    - In `ScrollDataManager.kt`, restricted `isPackageMonitored` to strictly validate against the 4 canonical targets (`PKG_INSTAGRAM`, `PKG_YOUTUBE`, `PKG_SNAPCHAT`, `PKG_FACEBOOK`) and set `getDefaultAppRule` fallback to `isEnabled = false`.
    - Added guard in `getDropPercentage` to immediately return `0f` for any unmonitored package.
    - Added threshold guard in `KittyOverlayManager.showOrUpdateOverlay` to call `hideOverlay()` if drop percentage is `<= 0.0001f`.
    - In `KittyAccessibilityService.kt`, introduced immediate overlay dismissal and usage timer cleanup whenever an event arrives from an unmonitored application (`!dataManager.isPackageMonitored(eventPkg) && !isIgnoredPackage(eventPkg)`).
    - Hardened `handleWindowStateChanged` to immediately dismiss overlays if `packageName`, `activePkg`, or `targetPackage` is unmonitored.
  - Verification & Deployment:
    - Built debug APK via `./gradlew assembleDebug` and verified all unit tests with `./gradlew testDebugUnitTest`.
    - Installed updated build to physical device `000693485000641` via ADB and confirmed accessibility service active.


- Reel Backtracking Memory (Instagram & YouTube Shorts Distinct Signatures) & Slow Drag Curtain Freeze:
  - Instagram Already-Watched Reel Suppression:
    - Added `maxInstagramIndex` tracking in `KittyAccessibilityService.kt`.
    - When advancing forward (`fromIndex > lastIndex`), if `fromIndex <= maxInstagramIndex`, immediately abort scroll processing with zero pixels added.
    - Only increment the reel count and drop the curtain when encountering an unvisited index (`fromIndex > maxInstagramIndex`).
    - Reset `maxInstagramIndex` on tab switches, pull-to-refresh, and app switches.
  - YouTube Shorts Distinct Signature Tracking & Intra-Short Freeze:
    - Implemented `getYouTubeShortSignature()` extracting channel name and video title from `com.google.android.youtube:id/reel_player_page_container`.
    - Maintained `currentYouTubeShortSignature` and `visitedYouTubeShorts` session history.
    - When `currentSig == currentYouTubeShortSignature` (user dragging slowly with fingers on screen, or settling back), immediately return with 0 pixels added.
    - When `visitedYouTubeShorts.contains(currentSig)` (user returned to a previously watched Short), immediately return with 0 pixels added.
    - Only advance the curtain when `!visitedYouTubeShorts.contains(currentSig)`.
  - Verification & Deployment:
    - Unit tests passed via `./gradlew testDebugUnitTest`.
    - Build compiled via `./gradlew assembleDebug`.
    - Stream-installed updated debug APK to connected device `000693485000641` via ADB.
    - Verified `KittyAccessibilityService` active and connected.

- Instant Reels & Session Reset Broadcast Hook:
  - Added exported broadcast receiver `com.clawse.app.RESET_REELS` in `KittyAccessibilityService.kt`.
  - Clears `dailyScrollCount`, `accumulatedScrollPx`, per-app usage seconds, and sound stage thresholds.
  - Clears session caching: `visitedYouTubeShorts`, `currentYouTubeShortSignature`, `maxInstagramIndex`, and hides active overlays.
  - Wired into `MainActivity` intent handling and `btnGuardianResetToday`.
  - Executed on connected phone `000693485000641` with verified 0 reels in `anti_scroller_prefs.xml` and logcat confirmation.

- YouTube Shorts Delta Direction Correction & High-Watermark Index Tracking:
  - Coordinate Sign Alignment:
    - Restored standard delta sign (`effectiveDeltaY = deltaY`) in `KittyAccessibilityService.kt`.
    - Advancing down to the next short produces positive delta (`dy > 0`), which reliably pulls the curtain down.
    - Going back up to the previous short produces negative delta (`dy < 0`), which is strictly rejected by the backward scroll check (`effectiveDeltaY < -40`).
  - High-Watermark Index Tracking (`maxYouTubeShortsIndex`):
    - Added `youtubeShortsIndex` and `maxYouTubeShortsIndex` tracking for YouTube Shorts.
    - Advancing increments `youtubeShortsIndex`; the curtain drops strictly when `youtubeShortsIndex > maxYouTubeShortsIndex`.
    - Backtracking decrements `youtubeShortsIndex` without dropping the curtain.
    - Returning downward to previously watched shorts checks `youtubeShortsIndex <= maxYouTubeShortsIndex` and prevents the curtain from dropping.
    - Disallows slow drag leakage by requiring decisive swipes (`effectiveDeltaY > 100`).
  - Verification & Reset:
    - Tested live on physical device `000693485000641` via ADB swipes with full logcat validation.
    - Reset reels counter to 0 on phone for clean user verification.

- YouTube Shorts Net-Delta Settle Aggregator (supersedes the sign-based approach above) (2026-11-07):
  - Root Cause Found via Live Logcat:
    - The sign-based assumption above (forward swipe = positive `dy`, backward = negative `dy`) does not hold on-device.
    - Logcat on physical device `000693485000641` showed every single physical swipe on YouTube Shorts, regardless of direction, emits a negative-delta burst followed by a positive-delta settle 30-250ms later (e.g. `dy=-837` then `dy=789` then `dy=48`).
    - The old per-event logic treated the first (negative) event as "backward", decrementing `youtubeShortsIndex` immediately, then the `UPWARD_SCROLL_COOLDOWN_MS` window swallowed the real positive settle that followed, so `youtubeShortsIndex` oscillated between 0 and 1 and the curtain only ever dropped once per session.
  - Fix in `KittyAccessibilityService.kt`:
    - Replaced per-event sign classification for YouTube Shorts with a 300ms net-delta aggregator (`ytShortsDeltaAccumulator`, `ytShortsSettleRunnable`, `YT_SHORTS_SETTLE_WINDOW_MS`, `YT_SHORTS_NET_DELTA_THRESHOLD = 150f`).
    - Each scroll event on a YT Shorts source now accumulates `effectiveDeltaY` and reschedules a debounced "settle" `Runnable`; only once the gesture goes quiet for 300ms does the code commit to forward (net > 150), backward (net < -150), or no-op.
    - This fully bypasses the shared sections 1-4 (pull-to-refresh, discrete debounce, backward suppression, upward cooldown) for YouTube Shorts, since those were built around Instagram's reliable per-event sign and actively caused the misclassification for YouTube.
    - Removed the now-dead old per-event YouTube Shorts branches (sign-based forward/backward handling) from `handleViewScrolled`.
    - Clear the pending aggregator/runnable on `resetSessionAndCounters()` and whenever the foreground app switches away from YouTube, to avoid a stale settle decision firing in another app.
  - Verification:
    - `./gradlew assembleDebug` compiled clean before and after the fix.
    - Reproduced the bug live on device `000693485000641` (logcat showed the curtain dropping once then never again across many subsequent forward swipes).
    - Fix installed and reset for live retest; retest in progress with the user.

- YouTube Shorts Signature-Based Detection Replaces Net-Delta Aggregator (the aggregator above was also wrong) (2026-11-07):
  - Root Cause Found via Second Round of Live Logcat:
    - The user retested the net-delta aggregator fix above and the curtain still never dropped on subsequent Shorts.
    - Fresh logcat showed every single swipe-settle burst on YouTube Shorts sums to **exactly 0.0** net deltaY, whether or not the page actually advanced (`-928+824+104=0`, `-265+265=0`, `695-687-8=0`, etc., every time, no exceptions).
    - Conclusion: this `reel_player_underlay`/`reel_recycler` view's reported scroll delta is fundamentally unusable for detecting a page change at all on this device/app version. The view's own scroll offset always snaps back to its resting baseline after a settle, regardless of whether a new child page was swapped in. No sign- or magnitude-based delta heuristic can work here.
  - Fix in `KittyAccessibilityService.kt`:
    - Abandoned scroll-delta detection for YouTube Shorts entirely.
    - Reused the previously-dormant `getYouTubeShortSignature()` (extracts "Go to channel @Handle" / video title content-descriptions from `reel_player_page_container`) and the `visitedYouTubeShorts` / `currentYouTubeShortSignature` fields, which existed from ADR-019 but had been disconnected from the decision path when the sign-based approach replaced them.
    - On fling settle (300ms quiet window via `ytShortsSettleRunnable`), reads `rootInActiveWindow`, extracts the current signature, and compares it to `currentYouTubeShortSignature`: unchanged/null = no-op (intra-short drag), changed-but-already-visited = replay (no curtain drop), changed-and-new = genuinely new Short (curtain drops, signature recorded).
    - Deleted the now-dead `youtubeShortsIndex`/`maxYouTubeShortsIndex` fields and the net-delta accumulator/threshold, since neither is referenced anywhere once delta-based detection was removed.
  - Verification:
    - `./gradlew assembleDebug` compiled clean.
    - Installed to device `000693485000641`, reset reels, and handed back to the user for live retest (pending confirmation).

- YouTube Shorts Signature Detection Bugfix: Wrong Page Container Picked (2026-11-07):
  - Root Cause Found via Third Round of Live Logcat:
    - The signature-based detection above worked on the very first Short (`visited=1`) but logged "same short... no-op" on every single swipe afterward, even though the user kept advancing.
    - YouTube's Shorts pager keeps 3 `reel_player_page_container` nodes mounted simultaneously (previous/current/next, for smooth swipe transitions). `getYouTubeShortSignature()` was taking `containers.firstOrNull()`, i.e. whichever container happened to be first in tree order, not the one actually on screen. That container's content never changed across swipes, so the signature never changed either.
  - Fix in `KittyAccessibilityService.kt`:
    - Changed container selection to `containers.firstOrNull { it.isVisibleToUser } ?: containers.firstOrNull() ?: root`, so the signature is always extracted from the page container actually rendered on screen.
    - Added the extracted signature string to the existing log lines (no-op / already-visited / new-short) so a future regression is diagnosable from logcat alone without more guessing.
  - Verification:
    - `./gradlew assembleDebug` compiled clean.
    - Installed to device `000693485000641`, reset reels, handed back to user for live retest (pending confirmation).

- YouTube Shorts Signature Detection Bugfix #2: Generic "Video Progress" Label Collision (2026-11-07):
  - Root Cause Found via Fourth Round of Live Logcat:
    - The visible-container fix above still only advanced once; added the signature to every log line and the retest showed why: the extracted signature was the literal string `"Video Progress"`, identical across every Short, so after the first Short it always equalled `currentYouTubeShortSignature` and no-op'd forever.
    - `extractShortSignatureFromNode`'s generic content-description fallback (anything len > 5 not matching an exclusion list) was picking up a seekbar/progress accessibility label before reaching the actual "Go to channel @Handle" node, because the real channel node was not reliably reachable from whichever `reel_player_page_container` ended up selected.
  - Fix in `KittyAccessibilityService.kt`:
    - Replaced the whole container-walk + generic-fallback approach with a direct, targeted search: `root.findAccessibilityNodeInfosByText("Go to channel")` (then `"Subscribe to"` as a fallback) against the entire window, filtered to `isVisibleToUser`, taking that node's `contentDescription` as the signature.
    - Deleted the generic-text fallback entirely (`extractShortSignatureFromNode`) since it was the direct cause of the collision; a null signature (no channel node found yet) now safely means "no-op" rather than risking another generic collision.
  - Verification:
    - `./gradlew assembleDebug` compiled clean.
    - Installed to device `000693485000641` (confirmed via `adb dumpsys package` `lastUpdateTime`), reset reels, handed back to user for live retest (pending confirmation).

- v1.0.63 Release Bundle (versionCode 64): Production Release App Bundle for Google Play Console.
  - Bumped release `versionCode` to 64 and `versionName` to "1.0.63" in `app/build.gradle.kts`.
  - Bundles all three YouTube Shorts Shorts-detection fixes from this session: abandoning scroll-delta detection entirely (ADR-021) and switching to a targeted `findAccessibilityNodeInfosByText("Go to channel")` content-signature search after two intermediate bugs (wrong page container, generic "Video Progress" label collision).
  - Compiled signed release Android App Bundle (`dist/Clawse-v1.0.63-release.aab`) via `./gradlew bundleRelease`.
  - Delivered the AAB file directly to the user; live on-device confirmation of the underlying YouTube Shorts fix was still pending at build time.

- YouTube Shorts Confinement Bugfix: Eliminated False Curtain Drop on Home Feed & Regular Videos (2026-11-09):
  - Root Cause:
    - In isYouTubeShortsActive(), normal YouTube videos were erroneously classified as Shorts because Remix and dislike_button checks matched regular video action controls.
    - isYouTubeShortsActive() returned cached isYouTubeShortsCurrentlyActive instead of resetting to alse when Shorts containers were absent.
    - In isYouTubeShortsScroll(), non-Shorts views on the Home feed (
esults, pane_fragment_container) fell through to isYouTubeShortsActive() instead of being rejected.
    - In handleViewScrolled(), isYouTubeShorts used an OR condition (isYouTubeShortsScroll(source) || isYouTubeShortsActive()) which treated any Home feed scroll as Shorts whenever isYouTubeShortsActive() was true, causing getYouTubeShortSignature() to match video card channel handles on the feed and drop the curtain 85% per scroll.
  - Fix in KittyAccessibilityService.kt:
    - Re-architected isYouTubeShortsActive() to inspect pivot_bar tab selection first: if Home, Subscriptions, or You tab is selected, it immediately resets isYouTubeShortsCurrentlyActive = false and returns alse.
    - Added checks for browse/feed containers (rowse_fragment_layout_coordinator_layout) and regular video watch screens (watch_scroll_view, watch_panel, elow_player_view, ideo_actions) to reject false positives.
    - Removed Remix and dislike_button checks that caused false positives on regular videos.
    - Reset isYouTubeShortsCurrentlyActive = false by default when Shorts indicators are absent.
    - Required both isYouTubeShortsScroll(source) AND isYouTubeShortsActive() to be true for Shorts scroll handling.
    - Added instant overlay dismissal if a scroll or window content change occurs in YouTube while not on Shorts screen in Shorts-only mode.
    - Added unit test suite YouTubeShortsConfinementTest.kt.

- Anti-Uninstall Protection & Settings False-Positive Fix (v1.0.65, versionCode 66, 2026-11-09):
  - Root Cause Analysis:
    - In KittyAccessibilityService.kt, extractVisibleTexts() added node.viewIdResourceName to screenTexts.
    - Because the app's own overlay windows contained view IDs prefixed with com.clawse.app, hasAppReference evaluated to true on every screen where the overlay was attached.
    - Coupled with hasAppAction (matching standard buttons like Uninstall and Storage & cache present on all App Info screens), opening Settings for ANY app falsely triggered tampering protection, displayed the 60-second breathing friction timer, and dispatched an alert to the Guardian.
    - Furthermore, isRecentClawseTarget maintained a loose 2-minute time window that caused false positives whenever Clawse had been opened recently.
    - Conversely, when attempting to uninstall Clawse directly from the home screen launcher, the system uninstaller confirmation dialog displayed generic text ("Do you want to uninstall this app?") without naming Clawse in text.
    - When isRecentClawseTarget was expired, isTamperingTarget evaluated to false, allowing direct home-screen uninstallation without triggering protection or notifying the Guardian.
  - Implemented Fixes:
    - Sanitized extractVisibleTexts(): Removed node.viewIdResourceName from visible text extraction so view IDs from overlay windows no longer pollute screen text matching.
    - Granular Settings Verification (isClawseSettingsTarget): Required that Settings screens explicitly verify Clawse as the primary entity header title, candidate Compose title, or explicit package name before applying tampering friction.
    - If another app's title (e.g. Brave, YouTube, WhatsApp) is detected, protection is immediately skipped, completely preventing false-positive timers and false Guardian alerts.
    - Launcher Target Tracking: Added lastTargetedLauncherApp and lastTargetedLauncherAppTs in trackClawseInteractions().
    - When an app icon is clicked or long-pressed on the launcher, the targeted app is recorded; action buttons (e.g. "uninstall", "app info") preserve the targeted app rather than overwriting it.
    - Uninstallation Protection (isTamperingUninstallTarget): In PackageInstaller and system dialogs, generic uninstall prompts are strictly verified against lastTargetedLauncherApp == "clawse" within a 15-second window, or explicit package/label mentions.
    - Dialogs explicitly naming another app are safely ignored.
    - One-Tap Standard Device Administrator Activation: Updated MainActivity.kt and updateDeviceOwnerUI() to check devicePolicyManager.isAdminActive(adminComponent).
    - If inactive, tapping the protection button launches Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN) allowing users to activate OS-level anti-uninstall protection directly without needing ADB or a computer.
    - When Device Admin is active, Android OS blocks direct launcher uninstallation natively with DELETE_FAILED_DEVICE_POLICY_MANAGER.
  - Verification & Release:
    - Added comprehensive unit test suite in UninstallProtectionTest.kt covering home-screen uninstall interception, other app uninstalls, explicit package matches, and Settings App Info distinction.
    - All unit tests passed via .\gradlew.bat testDebugUnitTest.
    - Built signed release APK dist/Clawse-v1.0.65-release.apk and release bundle dist/Clawse-v1.0.65-release.aab via .\gradlew.bat assembleRelease bundleRelease.
    - Installed v1.0.65 onto physical test device 000693485000641 and confirmed active accessibility service and Device Administrator privileges.

- YouTube Shorts Detection & Feed Confinement Resolution (v1.0.66, versionCode 67, 2026-11-09):
  - Root Cause Analysis:
    - 1. In isYouTubeShortsActive(), pivot_bar (HorizontalScrollView) nests tab buttons inside a child LinearLayout.
    - Iterating only immediate children of pivot_bar never reached the buttons, causing shortsTabSelected to remain false.
    - Furthermore, browse_fragment_layout_coordinator_layout remains present in the background view hierarchy of YouTube even while playing Shorts.
    - The guard if (!hasBrowseContainer) caused all active Shorts containers (reel_time_bar, reel_recycler, etc.) to be skipped, making isYouTubeShortsActive() return false 100% of the time.
    - In Shorts-only mode (!dataManager.isYouTubeAllVideosEnabled), debounced TYPE_WINDOW_CONTENT_CHANGED and handleWindowStateChanged continuously called overlayManager.hideOverlay(), completely preventing the curtain from showing on Shorts.
    - 2. In isYouTubeShortsScroll(), the condition if (dataManager.isYouTubeAllVideosEnabled) return !isCommentScroll(sourceNode) allowed any scrolling on YouTube to pass as Shorts scroll.
    - In handleViewScrolled(), isYouTubeContinuousFeed was set to true whenever isYouTubeAllVideosEnabled was on and !isYouTubeShorts was true.
    - Because isYouTubeShortsActive() returned false, YouTube Home feed scrolling was treated as continuous feed scroll and added effectiveDeltaY, pulling the curtain down on the Home feed.
    - Conversely, in YouTube Shorts, isYouTubeShorts was false so signature-settle detection was skipped, and deltaY netted to 0 on Shorts snaps, preventing the curtain from ever dropping on Shorts.
  - Implemented Fixes in KittyAccessibilityService.kt:
    - Added getAppRoot(ScrollDataManager.PKG_YOUTUBE) to query the active TYPE_APPLICATION window belonging to YouTube even when Clawse overlay is attached.
    - Re-architected isYouTubeShortsActive():
      - Rejects regular video watch screens (watch_panel, watch_scroll_view, below_player_view, video_actions).
      - Positively detects active full-screen Shorts player containers (reel_time_bar, reel_watch_fragment_root, reel_player_page_container, reel_watch_player, reel_player_overlay_root, reel_recycler) regardless of background browse containers.
      - Recursively traverses pivot_bar tab children to detect when the Shorts tab is selected.
    - Restricted isYouTubeShortsScroll(): Strictly requires isYouTubeShortsActive() and rejects comments and browse/search feed containers.
    - Eliminated isYouTubeContinuousFeed: YouTube Home feed and regular video scrolling never advance the curtain.
    - Only YouTube Shorts fling-settle with a new short signature advances the curtain (85% of screen height per new Short).
    - Expanded getYouTubeShortSignature() queries to match action text ("Go to channel", "Subscribe to", "Remix this Short", "like this video", "Dislike this video") with visibility fallback.
    - Symmetric Overlay Management in TYPE_WINDOW_CONTENT_CHANGED: In Shorts-only mode, attaches the overlay when entering Shorts and dismisses it when leaving Shorts.
  - Verification & Release:
    - Updated YouTubeShortsConfinementTest.kt with testYouTubeHomeFeedScrollNeverDropsCurtain.
    - All unit tests passed via .\gradlew.bat testDebugUnitTest.
    - Built signed release APK dist/Clawse-v1.0.66-release.apk and bundle dist/Clawse-v1.0.66-release.aab via .\gradlew.bat assembleRelease bundleRelease.
    - Installed v1.0.66 directly onto physical test device 000693485000641 via ADB and verified active accessibility service.

- YouTube All Videos Toggle & Feed Confinement Resolution (v1.0.67, versionCode 68, 2026-11-09):
  - Root Cause Analysis:
    - In isYouTubeShortsActive(), activeShortsPlayerIds (reel_watch_fragment_root, reel_recycler) was evaluated before inspecting pivot_bar.
    - Because YouTube's WatchWhileActivity retains reel_watch_fragment_root in memory within the background view hierarchy even on the Home feed, findAccessibilityNodeInfosByViewId matched non-empty nodes.
    - This caused isYouTubeShortsActive() to prematurely return true on the Home feed without checking pivot_bar's selected tab.
    - Consequently, the service believed the user was in Shorts while on the Home feed, rendering the curtain even when Cover All YouTube was turned OFF.
  - Implemented Fixes in KittyAccessibilityService.kt:
    - Prioritized pivot_bar bottom navigation tab check as the primary authoritative ground truth.
    - When pivot_bar is present and the Home, Subscriptions, or You tab is selected, isYouTubeShortsActive() immediately sets isYouTubeShortsCurrentlyActive = false and returns false.
    - Relegated Shorts player seekbar (reel_time_bar) to a fallback check strictly filtered by isVisibleToUser == true.
    - Added comprehensive handling for Cover All YouTube toggle in TYPE_WINDOW_CONTENT_CHANGED: when toggle is ON, the curtain remains attached over YouTube; when toggle is OFF, the curtain is strictly confined to Shorts and dismissed on Home and videos.
  - Verification & Release:
    - All unit tests passed via .\gradlew.bat testDebugUnitTest.
    - Built signed release APK dist/Clawse-v1.0.67-release.apk and bundle dist/Clawse-v1.0.67-release.aab via .\gradlew.bat assembleRelease bundleRelease.
    - Installed v1.0.67 directly onto physical test device 000693485000641 via ADB.

- YouTube Shorts Tab Seeding & Home Feed Shorts Launch Resolution (v1.0.68, versionCode 69, 2026-11-09):
  - Root Cause Analysis:
    - 1. Instant Curtain Drop on Dedicated Shorts Tab Click:
      - When tapping the dedicated Shorts tab, handleViewClicked() resets currentYouTubeShortSignature to null and clears visitedYouTubeShorts.
      - YouTube loads the Shorts feed and emits an initial scroll settle event for Short #0.
      - In handleViewScrolled(), ytShortsSettleRunnable extracted newSig.
      - Because currentYouTubeShortSignature was null, it evaluated newSig != currentYouTubeShortSignature as true, immediately added 85% of screen height in scroll pixels, and dropped the curtain down before the user ever scrolled.
    - 2. Curtain Vanishing on Shorts Opened from Home Feed Suggestions:
      - When clicking a suggested Short on the Home feed, YouTube opens the vertical Shorts player over the Home feed.
      - In the background view hierarchy, pivot_bar remains present with the Home tab selected (otherTabSelected = true).
      - In isYouTubeShortsActive(), pivot_bar was evaluated before checking active player controls.
      - Seeing otherTabSelected == true, it returned false, setting isYouTubeShortsCurrentlyActive = false.
      - Consequently, TYPE_WINDOW_CONTENT_CHANGED immediately hid the overlay, causing the curtain to vanish after a split second.
      - Subsequent vertical scroll events were rejected because isYouTubeShortsScroll() checked isYouTubeShortsActive() and returned false, allowing infinite scrolling without curtain drops.
  - Implemented Fixes in KittyAccessibilityService.kt:
    - Seeded Initial Short Signature:
      - In ytShortsSettleRunnable, if currentYouTubeShortSignature == null, the incoming Short signature is stored in currentYouTubeShortSignature and added to visitedYouTubeShorts without adding scroll pixels or dropping the curtain.
      - Only subsequent swipes that transition to a new unvisited Short signature drop the curtain.
    - Restructured isYouTubeShortsActive():
      - First checks for regular video watch screens (watch_panel, watch_scroll_view, below_player_view, video_actions) with isVisibleToUser == true to reject regular video playback.
      - Next checks for actively visible Shorts player controls (reel_time_bar with isVisibleToUser == true, or "Remix this Short" with isVisibleToUser == true) prior to checking pivot_bar.
      - This correctly detects Shorts opened from Home feed suggestions or search even though pivot_bar in the background has Home selected.
      - Fallback to pivot_bar correctly identifies when the user is on the Home feed or has navigated away.
    - Added markYouTubeShortsActive() Helper:
      - Cleanly manages state transitions into and out of Shorts mode.
      - When entering Shorts, seeds state and displays existing daily drop progress if any.
      - When exiting Shorts in Shorts-only mode, hides the overlay.
  - Verification & Release:
    - Expanded YouTubeShortsConfinementTest.kt with testInitialShortSeedDoesNotDropCurtain and testShortsOpenedFromHomeFeedDetectedPriorToPivotBar.
    - All unit tests passed via .\gradlew.bat testDebugUnitTest.
    - Built signed release APK dist/Clawse-v1.0.68-release.apk and bundle dist/Clawse-v1.0.68-release.aab via .\gradlew.bat assembleRelease bundleRelease.
    - Installed v1.0.68 directly onto physical test device 000693485000641 via ADB.

- YouTube Home Feed Ghost Container & Confinement Resolution (v1.0.69, versionCode 70, 2026-11-09):
  - Root Cause Analysis:
    - In v1.0.68, isYouTubeShortsActive() checked findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/reel_time_bar") with isVisibleToUser.
    - Live device hierarchy dump revealed that YouTube's WatchWhileActivity permanently mounts a ghost reel_time_bar ViewGroup at android.R.id.content ([0,0][1084,2412]) even on the Home feed.
    - On the Home feed, this ghost reel_time_bar container is empty (childCount == 0), but isVisibleToUser is true.
    - When a Short is actively playing, reel_time_bar contains an active child SeekBar (childCount > 0) with playback progress.
    - Because v1.0.68 checked reel_time_bar without verifying childCount > 0, it returned true on the Home feed, causing the curtain to show on the Home feed even when Cover All YouTube was OFF.
    - Furthermore, on the Home feed, feed results (com.google.android.youtube:id/results), top tabs (tabs_bar), and youtube_logo are actively attached and visible, whereas when a Short is playing, they are completely detached from the window hierarchy.
  - Implemented Fixes in KittyAccessibilityService.kt:
    - 1. Home Feed Precedence Guard: Checked for homeFeedIds (results, results_recycler_view, tabs_bar, feed_filter_bar, youtube_logo). If any are present, immediately calls markYouTubeShortsActive(false) and returns false.
    - 2. Dedicated Shorts Tab Check: In the bottom navigation bar, checks if the "Shorts" tab button has selected == true -> returns true.
    - 3. Active Reel Seekbar Validation: Strictly requires reel_time_bar to have childCount > 0 (the actual SeekBar child view) or matches reel_recycler / reel_player_underlay before returning true.
    - 4. Immediate Overlay Dismissal: In markYouTubeShortsActive(false), if Cover All YouTube is OFF and the overlay is currently attached, immediately invokes overlayManager.hideOverlay().
  - Verification & Release:
    - Updated YouTubeShortsConfinementTest.kt with testYouTubeShortsActiveDetectionHierarchy covering Home feed, dedicated Shorts tab, Home-launched Shorts, and regular watch panels.
    - All unit tests passed via .\gradlew.bat testDebugUnitTest.
    - Built signed release APK dist/Clawse-v1.0.69-release.apk and bundle dist/Clawse-v1.0.69-release.aab via .\gradlew.bat assembleRelease bundleRelease.
    - Installed v1.0.69 directly onto physical test device 000693485000641 via ADB.

- Volume Rocker Overlay Persistence & Production AAB Release (v1.0.70, versionCode 71, 2026-11-09):
  - Bug Report & Investigation:
    - User reported that pressing the volume rocker caused the curtain to disappear on some devices while the volume slider was on screen.
    - This allowed users to scroll through feeds unobstructed until the volume slider timed out.
    - Live window hierarchy inspection revealed the volume panel (e.g. VolumeDialogImpl) has window type TYPE_VOLUME_OVERLAY and is placed above the curtain in z-order.
    - The curtain was disappearing because system-level accessibility events emitted by the Android OS framework ("android") or OEM volume panels were classified as unmonitored user apps.
    - When an event arrived from "android" or a volume panel, isIgnoredPackage() returned false.
    - Consequently, the service treated it as a transition away from the monitored app and invoked overlayManager.hideOverlay().
    - In getActiveForegroundPackage(), the rootInActiveWindow fallback also returned system/framework packages ("android", "com.android.systemui"), triggering overlay dismissal.
    - In onAccessibilityEvent() window state handling, the fallback dismissed the overlay whenever activePkg was null or a transient system overlay.
  - Implemented Fixes in KittyAccessibilityService.kt:
    - 1. Comprehensive System and Volume Package Filtering:
      - Updated isIgnoredPackage() to ignore "android", any package containing "systemui", "volume", "honeyboard", "inputmethod", "keyboard", and "keyguard".
    - 2. System Package Guard in getActiveForegroundPackage():
      - In the rootInActiveWindow fallback, checked !isIgnoredPackage(pkg) before returning.
      - Returns null instead of system/framework packages so system UI overlays never masquerade as user apps.
    - 3. Monitored App Continuity Guard:
      - In onAccessibilityEvent() window transition handling, ensured the fallback only dismisses the overlay if currentForegroundPackage is not already a monitored app.
      - Guarded handleWindowStateChanged() so transient system packages never trigger hideOverlay().
  - Verification & Release:
    - Added testVolumeAndSystemPackagesIgnored in YouTubeShortsConfinementTest.kt verifying framework, SystemUI, Samsung/Oppo volume panels, and OEM keyboards are ignored.
    - All 29 unit tests passed via .\gradlew.bat testDebugUnitTest.
    - Built production Android App Bundle (AAB) at dist/Clawse-v1.0.70-release.aab (12.49 MB) and APK dist/Clawse-v1.0.70-release.apk (10.35 MB).
    - Stream-installed v1.0.70 release APK to physical device 000693485000641 via ADB.

- Elimination of Transitive 4KB Native Libraries & Play Store 16KB Compliance (v1.0.71, versionCode 72, 2026-11-09):
  - Root Cause Analysis:
    - Google Play Console flagged version code 71 with an error: "Your app does not support 16 KB memory page sizes", and a warning about missing native debug symbols.
    - Deep inspection of the bundle revealed that the project contains zero native C/C++ code of its own.
    - The native code was introduced transitively by AndroidX DataStore via `libdatastore_shared_counter.so` across 4 ABIs (arm64-v8a, armeabi-v7a, x86, x86_64).
    - These shared libraries were compiled with legacy 4 KB memory page alignment.
    - Clawse does not use DataStore multi-process IPC or shared counters at all.
  - Implemented Fix in app/build.gradle.kts:
    - Configured `packaging.jniLibs.excludes += "**/libdatastore_shared_counter.so"`.
    - Stripped all unused transitive native shared objects from the final APK and AAB.
    - Verified bundle archive inspection confirmed exactly 0 `.so` native libraries remain.
    - Because pure Kotlin/Java DEX bytecode is inherently page-size agnostic, the 16 KB memory page size error and native debug symbol warning are completely eliminated.
    - Bumped `versionCode` to 72 and `versionName` to "1.0.71" to allow seamless upload to Google Play Console.
  - Verification & Release:
    - All 29 unit tests passed via .\gradlew.bat testDebugUnitTest.
    - Built production Android App Bundle (AAB) dist/Clawse-v1.0.71-release.aab (12.48 MB) and APK dist/Clawse-v1.0.71-release.apk (10.32 MB).

- Local DNS Sinkhole Ad Blocker & Instagram Reels Button Masking (v1.0.72, versionCode 73, 2026-11-14):
  - Reverse Engineering of Social Lite (`com.sociallite.android`):
    - Pulled APK splits (`base.apk`, `split_config.arm64_v8a.apk`, `split_config.xxhdpi.apk`) from connected Android test device (`000693485000641`) using REA and Android SDK tools.
    - Disassembled AndroidManifest and DEX bytecode to understand its ad-blocking and Reels removal implementation.
    - Discovered Social Lite relies on an Accessibility Service with an overlay window (`NativeIgCurtain` / `TYPE_APPLICATION_OVERLAY`) placed over Instagram's `clips_tab`, plus a loopback VPN (`WebBlockerVpnService`) on `10.111.222.1` acting as an on-device port 53 DNS sinkhole.
  - Implemented Local DNS Sinkhole (`ClawseVpnService.kt`):
    - Built a 100% on-device, zero-cost DNS sinkhole VPN service using Android's native `VpnService`.
    - Configured TUN interface on `10.111.222.1/32` routing DNS queries on UDP port 53.
    - Added curated asset list of 142 mobile advertising networks, analytics trackers, and telemetry hosts (`ad_domains.txt`).
    - Queries matching ad domains are immediately answered with `0.0.0.0` or `NXDOMAIN`, preventing ads and tracking beacons from loading.
    - Clean queries are forwarded to upstream DNS (`1.1.1.1:53`) via a protected socket (`protect(socket)`).
    - Requires zero subscriptions, zero third-party accounts, and zero remote proxy servers.
  - Implemented Reels Button Hider & Ejection (`KittyOverlayManager.kt` & `KittyAccessibilityService.kt`):
    - Added `showReelsMask(bounds: Rect)` and `hideReelsMask()` to `KittyOverlayManager` using `TYPE_APPLICATION_OVERLAY`.
    - Added `checkInstagramReelsHider()` in `KittyAccessibilityService` to locate `com.instagram.android:id/clips_tab` and track its screen coordinates.
    - Automatically attaches and sizes a dark rounded mask (`bg_reels_mask.xml`) over the button.
    - Added emergency ejection fallback: if the user opens a reel via in-feed preview or shared link (`clips_viewer_container`), it immediately executes `performGlobalAction(GLOBAL_ACTION_BACK)` to eject them back to the feed.
    - Added `checkAndSkipYouTubeAd()` to automatically click "Skip Ad" buttons on YouTube.
  - User Settings & Controls:
    - Added "AD BLOCKER (DNS SINKHOLE)" toggle in Main Menu bottom sheet with native VPN permission launcher.
    - Added "HIDE REELS BUTTON" toggle in Target Apps & Limits configuration dialog for Instagram.
    - Persisted settings in `ScrollDataManager.kt` and updated `AppRule` serialization.
  - Verification:
    - Successfully compiled and built debug APK via `./gradlew.bat assembleDebug`.

- Multi-Platform Short-Form Button Hider & Feed Ejection Elimination (v1.0.72-hotfix, 2026-11-14):
  - Bug Report & Resolution:
    - User reported that enabling the Reels button hider caused Instagram to immediately close/exit to the home screen.
    - Root cause analysis revealed that Instagram inflates or recycles viewer containers (`clips_viewer_video_layout` / `clips_viewer_container`) in background fragment memory even when the user is on the main Home feed.
    - The previous implementation called `performGlobalAction(GLOBAL_ACTION_BACK)` blindly on any match, which pressed the system Back key on the Home feed and terminated Instagram.
    - Completely eliminated the destructive `GLOBAL_ACTION_BACK` ejection call.
    - The mask overlay (`bg_reels_mask`) is set to `isClickable = true`, absorbing all touch events over the button directly so the user cannot click or see the button without closing the app.
  - Multi-Platform Short-Form Button Masking:
    - Expanded the button hider across all four monitored platforms:
      1. Instagram: Masks bottom navigation `clips_tab` ("Reels").
      2. YouTube: Masks bottom `pivot_bar` button with content description "Shorts".
      3. Snapchat: Masks bottom navigation `ngs_spotlight_icon_container` ("Spotlight").
      4. Facebook: Masks top/bottom navigation tab for Video / Watch / Reels.
    - Integrated `findBottomBarNode()` and `findFacebookVideoTabNode()` in `KittyAccessibilityService.kt` to dynamically resolve button bounds on screen.
    - Sized and positioned `reelsMaskView` via `WindowManager.updateViewLayout` in `KittyOverlayManager.kt`.
  - UI Controls:
    - Added a global "HIDE SHORT-FORM BUTTONS" switch in the 3-dot Main Menu across dark and light themes (`sheet_main_menu.xml`, `sheet_main_menu_light.xml`).
    - Added per-app toggles in Target Apps & Limits config dialog (`dialog_app_rule_config.xml`, `dialog_app_rule_config_light.xml`) with dynamic titles ("HIDE REELS BUTTON", "HIDE SHORTS BUTTON", "HIDE SPOTLIGHT BUTTON", "HIDE VIDEO TAB").
    - Added `isHideShortFormButtonEnabled(packageName)` helper in `ScrollDataManager.kt`.
  - Verification & Deployment:
    - Built and verified release APK (`dist/Clawse-v1.0.72-release.apk`) via `./gradlew.bat assembleRelease`.
    - Stream-installed updated release build directly to connected physical device `000693485000641` via ADB.

- Button Mask Camouflage, Home Screen Dismissal & VPN Toggle Desync Fix (v1.0.72-hotfix2, 2026-11-14):
  - Camouflage UI Polish:
    - Replaced hardcoded black #000000 with app-specific palette detection (#0F0F0F for YouTube dark mode, #000000 for Instagram, #242526 for Facebook, #FFFFFF for light themes).
    - Removed rounded corners and stroke from bg_reels_mask.xml to eliminate edge artifacts.
    - Verified on device that YouTube's Shorts button mask blends 100% invisibly into the bottom navigation bar.
  - Home Screen Mask Dismissal:
    - Added dismissAllOverlays() to immediately tear down the button mask whenever the user presses Home or backs out to the launcher or an unmonitored window.
    - Verified on device via screenshots that backing out from YouTube and Instagram leaves the home launcher completely clean.
  - VPN First-Tap Toggle Desync:
    - Fixed state callback handling in vpnPermissionLauncher by saving pendingVpnStateCallback.
    - Resolved stale state evaluation in toggleAdBlocker by evaluating live service state ClawseVpnService.isServiceRunning.
    - Verified on device that toggling Ad Blocker directly activates the VPN service and slides the switch to ON on first tap.

- Navigation Bar Exact Gray Camouflage & Full Vertical Span Expansion (v1.0.72-hotfix3, 2026-11-14):
  - Exact Gray Palette Matching:
    - Replaced black #000000 fallback on Instagram with the exact measured RGB (12, 16, 20) / #0C1014 dark gray used across Instagram's bottom navigation bar.
    - Updated bg_reels_mask.xml and KittyOverlayManager showReelsMask default to #0C1014.
  - Full Vertical Span Expansion:
    - Expanded target button bounds vertically to match parent navigation bar bounds.
    - Eliminates any top or bottom subpixel seam lines between the button mask and the navbar background.
  - On-Device Verification:
    - Captured screenshot from live device and analyzed all 21,168 pixels within the mask bounding box.
    - Verified 0 pure black pixels remain and 100.0% of pixels match the exact (12, 16, 20) gray background of the surrounding navigation bar.

- Short-Form Button Hider 24-Hour Cooling-Off Timer & Release AAB Bundle (v1.0.73, 2026-11-14):
  - 24-Hour Cooling-Off Lock for Button Hider:
    - Added KEY_PENDING_DISABLE_HIDE_REELS and KEY_PENDING_DISABLE_HIDE_REELS_AT to ScrollDataManager.kt.
    - Enabling the button hider is always instantaneous.
    - Disabling the button hider in Solo Mode enforces a 24-hour cooling-off lock (or scheduled turn-off for tomorrow at midnight).
    - If scheduled, clicking the toggle again displays the hours remaining and provides an option to cancel the pending turn-off.
    - If Guardian maintenance mode is active, the guardian can bypass the 24-hour timer and restore buttons immediately.
    - Midnight reset in checkAndPerformMidnightReset() automatically applies the pending turn-off once the day transitions.
    - Added guard in showAppRuleConfigDialog to prevent bypassing the 24-hour lock from per-app rule settings.
  - Release AAB Bundle Build:
    - Bumped versionCode to 73 and versionName to 1.0.72 in app/build.gradle.kts.
    - Successfully built signed production Android App Bundle via ./gradlew.bat bundleRelease.
    - Output release bundle saved to dist/Clawse-v1.0.73-release.aab (and dist/Clawse-v1.0.72-release.aab).
    - Updated release APK dist/Clawse-v1.0.73-release.apk stream-installed to connected device 000693485000641.

- Snapchat DM & Keyboard Mask Dismissal and YouTube VPN Playback Fix (v1.0.74, 2026-11-16):
  - Snapchat DM & Keyboard Mask Dismissal:
    - Resolved issue where short-form button mask remained on screen when opening Snapchat DMs or typing with the on-screen keyboard.
    - Root cause 1: In Snapchat, the Next Generation Snapchat (NGS) navigation bar is retained in background fragment memory when opening a chat or DM, reporting isVisibleToUser as true.
    - Root cause 2: Content change checks for the button hider were accidentally nested inside an Instagram-only branch, preventing Snapchat from reacting to chat navigations.
    - Added isKeyboardVisible() using interactive window inspection (TYPE_INPUT_METHOD) to immediately dismiss the mask whenever the software keyboard is active.
    - Added hasBottomTextInput(root, screenHeight) to immediately dismiss the mask whenever an EditText or chat composer is visible on the lower half of the screen.
    - Added isSnapchatChatOrSubScreen(root, screenHeight) to detect Snapchat chat containers, message lists, and verify whether NGS sibling tabs (camera or chat tab) are genuinely visible.
    - Added isInstagramDmOpen(root) for Instagram DM composer detection.
    - Fixed event filtering in onAccessibilityEvent so all monitored apps trigger debounced button checks on window state, content changes, and view focus.
    - Added scheduleShortFormButtonCheck() on TYPE_WINDOWS_CHANGED and handleViewClicked for instant mask removal when opening chats or tapping friends.
  - YouTube VPN Ad Blocker Video Playback Fix:
    - Resolved issue where turning on the Ad Blocker VPN prevented YouTube videos from loading.
    - Root cause: ClawseVpnService hardcoded 1.1.1.1 and used synchronous, blocking DNS resolution on a single thread.
    - Concurrent DNS bursts from YouTube caused out-of-order DNS transaction ID mismatches and timeouts.
    - In addition, DNS sinkholing cannot block YouTube in-stream video ads (served via googlevideo.com) and instead broke YouTube video player initialization.
    - Excluded YouTube from the VPN via builder.addDisallowedApplication("com.google.android.youtube").
    - YouTube video playback now runs with 100% native network speed with zero DNS stalls, while YouTube ads continue to be skipped automatically via Clawse's accessibility ad skipper.
    - Upgraded ClawseVpnService with asynchronous DNS forwarding using a dedicated receiver thread and ConcurrentHashMap of DNS query IDs.
    - Added getBestUpstreamDns() to dynamically resolve upstream DNS from the active network's LinkProperties.
  - Release Build:
    - Bumped versionCode to 74 and versionName to 1.0.73 in app/build.gradle.kts.
    - Verified compilation and unit tests with 0 errors via ./gradlew.bat testDebugUnitTest.
    - Successfully built signed production release APK: dist/Clawse-v1.0.74-release.apk (and dist/Clawse-v1.0.73-release.apk).
    - Successfully built signed production Google Play AAB bundle: dist/Clawse-v1.0.74-release.aab (and dist/Clawse-v1.0.73-release.aab).

- Guardian PIN Hashing & Backup/Restore Entitlement Bypass Fix (2026-11-17, unreleased):
  - A world-class-readiness audit (billing, paywall, PIN security, manifest, pricing) found a real free-unlock loophole: `allowBackup="true"` plus plaintext-stored state meant `adb backup`/`adb restore` could read the plaintext Guardian PIN and could temporarily forge purchase flags.
  - Root cause: `KEY_GUARDIAN_PIN` was stored as a raw string in `anti_scroller_prefs`, and the manifest declared no backup exclusion rules for that file.
  - Noted but not a hole on its own: `BillingManager.queryActivePurchases()` already re-syncs `isCosmeticPackUnlocked`/`isParentalSubscribed` from the real Play Store state on every successful billing connection, so a backup-forged entitlement self-heals at next online app start; the residual risk was reading the plaintext PIN, not permanently faking a purchase.
  - Fix in `ScrollDataManager.kt`: Guardian PIN is now stored as a salted SHA-256 hash (`KEY_GUARDIAN_PIN_HASH` + `KEY_GUARDIAN_PIN_SALT`), never in plaintext. `verifyPin` and `isGuardianLockEnabled` call `migrateLegacyPlaintextPin()` first, which hashes and clears any pre-existing plaintext PIN so upgrading users keep their lock.
  - Fix in `AndroidManifest.xml`: added `android:fullBackupContent="@xml/backup_rules"` (API 23-30) and `android:dataExtractionRules="@xml/data_extraction_rules"` (API 31+), both excluding the `anti_scroller_prefs` SharedPreferences file from cloud backup, `adb backup`, and device-to-device transfer.
  - Verified `./gradlew.bat :app:compileDebugKotlin` compiles clean; no unit test added yet for the hash/migration path (flagged as follow-up before shipping).
  - Also produced (not yet acted on) a monetization review: billing/paywall is only 2 SKUs ($2.50 lifetime cosmetic pack, $0.50/mo parental alerts) with the entire core scroll-limiter free; recommended regional/PPP-based pricing instead of USD-only fallback strings, raising the Guardian subscription price, adding a real "Pro" tier, and keeping subscription (not per-use/per-scan) pricing since willingness-to-pay in this category tracks urgency/pain, not usage frequency.

- v1.0.74 (versionCode 75): VPN Ad Blocker Removal & Dark/Light Theme Parity Fixes.
  - VPN removal: Google Play rejected the previous submission ("VpnService policy: Missing or Incomplete Declaration") because the Play Console VPN declaration form was never filled in; the feature itself (a local-only DNS sinkhole ad blocker, `ClawseVpnService`) was judged not worth the ongoing policy-review risk for a minor side-feature that only affected third-party ad domains (YouTube was already excluded from it for playback).
  - Deleted `ClawseVpnService.kt` and the `ad_domains.txt` asset list it used.
  - Removed from `AndroidManifest.xml`: the `ClawseVpnService` `<service>` entry, `BIND_VPN_SERVICE`, `FOREGROUND_SERVICE`, and `FOREGROUND_SERVICE_SPECIAL_USE` permissions (all were VPN-only).
  - Removed the "Ad Blocker (DNS Sinkhole)" toggle row from both `sheet_main_menu.xml` and `sheet_main_menu_light.xml`, and the matching `startAdBlockVpn`/`stopAdBlockVpn`/`toggleAdBlocker` functions, `vpnPermissionLauncher`, and `isAdBlockEnabled` pref from `MainActivity.kt` / `ScrollDataManager.kt`.
  - Theme parity audit: diffed every `_light` layout against its dark/pixel counterpart by view ID and found three real gaps behind the user's "some buttons are missing or placed differently" report:
    1. `activity_main_pixel.xml` (8-Bit Arcade/dark main screen): the 9 cat cards had no lock/equipped badge at all, unlike the light theme's `badgeCatX` views. Added a `badgeCatX` `ImageView` wrapped in a `FrameLayout` per card, plus two new drawables (`bg_pixel_dark_cat_badge_locked`, `bg_pixel_dark_cat_badge_equipped`) and a new `updateDarkCardBadge()` in `MainActivity.kt` mirroring the existing `updateLightCardBadge()`, called from `updateDarkModeCatUI()`.
    2. `sheet_cat_drawer.xml` (dark cat-selection bottom sheet): the 9 `drawerBadgeX` views that `updateDrawerBadges()` already looked for (via `findViewById(...) ?: continue`) didn't exist in the layout, so the badge logic silently no-op'd every time. Added the missing `drawerBadgeX` `ImageView`s.
    3. `dialog_app_rule_config_light.xml`: the hide-reels/shorts/spotlight/video-tab title `TextView` had no `android:id`, unlike dark's `tvHideReelsTitle`, so `MainActivity.kt`'s per-app label swap (`tvHideReelsTitle?.text = ...`) silently no-op'd in light theme and the row stayed stuck on its static XML text. Added the matching id.
    - Left alone (cosmetic-only, not referenced by any code): `dialog_progress_history.xml`'s extra `cardSelectedDetail` wrapper card (dark-only) and `sheet_cat_drawer_light.xml`'s `drawerLayoutSpeechBubble` id (light-only).
  - Release Build:
    - Bumped versionCode to 75 and versionName to "1.0.74" in `app/build.gradle.kts`.
    - Verified `./gradlew.bat :app:compileDebugKotlin` compiles clean after each change.
    - Built signed production Android App Bundle via `./gradlew.bat bundleRelease`, copied to `dist/Clawse-v1.0.74-release.aab` (overwriting the previous same-named file, which held the now-obsolete VPN-declaring build Play Store had just rejected).
    - No release APK built this pass; no physical-device install this pass.

- Reels/Shorts Button-Hider Mask Leaking Onto Unrelated Content (2026-11-19, unreleased):
  - User report: enabling "hide the Reels button" worked on the main feed/tab bar but, in many cases, a black box kept covering unrelated content (posts, comments) inside Instagram even after the real Reels tab button was no longer on screen.
  - Root cause (see [[Mistakes to Avoid#[ERR-056]]] in the vault's Schema): three compounding bugs in `KittyAccessibilityService.checkShortFormButtonHider()`:
    1. The `getAppRoot(currentPkg) ?: return` early exit and the function's `catch` block both returned without calling `overlayManager.hideReelsMask()`, so a failed accessibility-tree read left the mask floating at its last position over whatever screen was now showing.
    2. `scheduleShortFormButtonCheck()` debounced (cancel + re-post 80ms) instead of throttled, so continuous `WINDOW_CONTENT_CHANGED` events while scrolling/video playback kept resetting the timer and the recheck could starve.
    3. When the reliable view-id lookup (`clips_tab` / `ngs_spotlight_icon_container`) didn't find a visible node, the code fell back to a loose `findBottomBarNode(..., listOf("reels"))` text/contentDescription keyword search across the whole screen, which could match unrelated "Reels"-labeled content on post/comment screens, then expand the match to its parent container's full bounds, painting a large box over real content.
  - Fix in `KittyAccessibilityService.kt`:
    - Both early-exit paths now call `hideReelsMask()` before returning (fail safe to hidden).
    - `scheduleShortFormButtonCheck()` switched from debounce to throttle via an `isShortFormCheckPending` flag.
    - Removed the keyword-search fallback entirely for Instagram and Snapchat (their id-based primary lookup is reliable on its own); kept it only for YouTube/Facebook, which have no id-based alternative.
    - Parent-bounds expansion (used to stretch a matched tab icon's bounds to its full nav-bar row) now requires `pb.top >= screenHeight * 0.7`, so it can no longer balloon into a tall content container; added the missing bottom-band sanity check after expansion for YouTube/Facebook.
    - Raised `hasBottomTextInput`'s BFS node budget from 120 to 400 so a bottom comment composer deep in a large view tree (e.g. Instagram comments) is more reliably found and hides the mask.
  - Verified `./gradlew.bat compileDebugKotlin` builds clean (only pre-existing deprecation warnings). Not verified on a physical device (no `adb`/device available in this session) — flagged as a follow-up: re-test Instagram home -> post -> comments -> back, plus YouTube and Snapchat, with the Reels-hider toggle on.

- Security/Monetization Audit From Another Session: Triaged, Only ntfy.sh Warning Shipped (2026-11-21, unreleased):
  - A security+pricing audit pasted in from another session flagged: (1) no server-side purchase verification, (2) `allowBackup`/plaintext Guardian PIN loophole, (3) default ntfy.sh guardian-alert endpoint is a public, guessable topic with no warning, (4) thin monetization (two cheap SKUs, free core), (5) USD-only pricing with no PPP tiers, (6) no trial/intro offer, (7) dead theme-compat code.
  - Checked current code against the report: items (1) and (2) were stale — already fixed in the 2026-11-17 pass (see entry above): manifest has `fullBackupContent`/`dataExtractionRules` excluding the prefs file, and the Guardian PIN is a salted SHA-256 hash with legacy-plaintext migration. The report also mischaracterized ntfy.sh as an auto-generated "default" — it is actually a user-typed value in a dialog labelled "Advanced (optional): webhook or ntfy topic" (`MainActivity.kt`, `showConfigureGuardianEndpointDialog`), but that dialog gave no warning that a bare topic name posts via the public `ntfy.sh` service and is readable by anyone who guesses/learns it.
  - Fix shipped: added a static warning `TextView` under the endpoint field in `showConfigureGuardianEndpointDialog()` explaining the public-topic risk and recommending a long random topic or a full webhook URL. `./gradlew.bat compileDebugKotlin` verified clean.
  - Not shipped (left as business/backend decisions for the user, not code the AI should pick numbers for on its own): server-side Play receipt verification (needs a backend / RTDN listener, not a client code tweak), raising the Guardian subscription price and adding a "Clawback Pro" tier, PPP-based regional pricing tiers, a free trial on the subscription, and the dead `THEME_BLACK`/`THEME_ORANGE` compat cleanup (low priority, no risk).

- Guardian Pricing Raise, Annual Plan, Trial, Paywall-on-Open, and First AdMob Wiring (2026-11-21, unreleased):
  - Correction: the app is called **Clawse**, not "ClawBack" (that name only lives in this vault's project hub title/folder and some old code comments/doc strings — not renamed, since the vault project registry and workspace path are keyed off it; just noting it going forward). Core scroll limiter stays free forever by the user's explicit call — no new "Pro" tier gating it.
  - Guardian subscription price raised from $0.50/mo: `BillingManager.kt` now reads `$3.00/mo` and `$30.00/yr` as fallback display strings, and supports **two billing periods under the same existing product id** (`clawback_parental_monthly`) via `findParentalOffer(period)`, matching Play Billing's `pricingPhases` by ISO period (`P1M`/`P1Y`) rather than by base-plan id string. `launchParentalSubscriptionPurchase(activity, period)` now takes the period.
  - **Still needs a Play Console action from the user** (code can't set subscription prices): add a yearly base plan to the existing Guardian subscription product, priced $30/yr, and set the monthly base plan to $3/mo. Code will pick both up automatically via `queryProducts()`/`subscriptionOfferDetails` once they exist.
  - Guardian 3-day free trial: deliberately NOT built as a local/client-side flag (that would duplicate billing's source of truth and reopen the same class of free-unlock hole as ERR in the 2026-11-17 entry above — a flag `queryActivePurchases()` doesn't know about). Instead added `BillingManager.hasParentalFreeTrial(period)`, which detects a $0 intro pricing phase Play Billing already returns, and the paywall UI shows a "🎁 First 3 days free" badge when present. **Still needs a Play Console action**: add a free-trial offer to the Guardian base plan(s); Play's own checkout handles the trial-to-paid conversion, no app code required beyond the display.
  - `dialog_paywall.xml` / `PaywallBottomSheetDialog.kt`: added a Monthly/Yearly toggle for the Guardian card (reuses `@color/primary`/`@color/secondary`-based Material3 styling already in the file, so it follows both themes automatically), live price + trial-badge updates on toggle, fallback prices and doc comments updated off $0.50.
  - Paywall-on-open: added `MainActivity.maybeShowPaywallOnOpen()`, called from `onResume()`'s already-existing "onboarding + setup done" branch. Shows the existing `PaywallBottomSheetDialog` unprompted at most once every 3 days (first time included, since `lastPaywallPromptTs` starts at 0), skipped while a permission dialog is showing or permissions aren't granted yet, and never for a user who already owns both the cosmetic pack and the Guardian subscription. New pref: `ScrollDataManager.lastPaywallPromptTs`.
  - First AdMob wiring: added `com.google.android.gms:play-services-ads:23.6.0`, a manifest `APPLICATION_ID` meta-data, and `MainActivity.setupAdBanner()` which initializes the SDK and loads a banner into the ad placeholder each theme reserves at the bottom of the main screen. Also fixed a theme-parity gap found while doing this: the ad placeholder (`layoutAdContainer`) only existed in `activity_main_light.xml`; added the matching container to `activity_main_pixel.xml` (the dark/pixel theme) styled with its existing `bg_pixel_dark_hero_card`/Silkscreen conventions.
  - `shortcut`: both the AdMob App ID (manifest) and the banner ad unit id (`MainActivity.setupAdBanner()`) are Google's public TEST ids, so ads shown right now are test creatives only. Upgrade: once the user has created the app in their AdMob console, swap those two ids for the real ones — no other code change needed. No ad-free perk tied to the Guardian subscription or cosmetic pack; that's an easy separate follow-up if wanted.
  - Verified `./gradlew.bat compileDebugKotlin` clean. Not verified on a device or against real Play Console products (no `adb`/device, and the new base plans/trial offer/AdMob app don't exist yet) — flagged as follow-up once those exist.

- Theme-Parity Audit (`/frontend-design` skill) + Fixes (2026-11-21, unreleased): User asked to find inconsistencies between the Light/Dark/Pixel theme layouts and loopholes letting protection be bypassed. Audited `MainActivity.kt`'s theme-forked code and diffed every paired layout's view IDs.
  - Findings:
    1. A Guardian-PIN bypass: the global "hide Shorts/Reels button" toggle in `showMainMenuSheet()` checked only `isMaintenanceModeActive()` before letting the user schedule turning it off, never `checkGuardianLocked()` — unlike every per-app monitoring switch (Instagram/YouTube/Snapchat/Facebook), which calls `checkGuardianLocked()` first and refuses outright when the Guardian PIN is set and locked. A child could schedule (and cancel) disabling the button-hider with the PIN locked, no PIN entry at all.
    2. `MainActivity` inflated a third, never-shown `ActivityMainBinding` (`activity_main.xml`) in `onCreate` alongside the real `bindingLight`/`bindingDark`, and ~130 lines across the file (two entirely-uncalled functions `setupUI()`/`setupListeners()`, plus scattered lines inside otherwise-live functions) wired listeners and protection-check logic onto this invisible view tree — a triple-maintained copy of every protection rule, where a future fix applied only to the dead copy would silently do nothing.
    3. That dead-code pattern had already caused a real bug: `updateDeviceOwnerUI()` updated the dead `binding` and `bindingDark` but had no `bindingLight` branch, so in the light theme (the app's default) the anti-uninstall button never updated after activation — stuck showing "Enable" forever, giving no confirmation device-owner/admin protection was on.
    4. `updateDarkDashboard()` never showed the "(Tomorrow: N Reels)" pending-limit-change notice that `updateLightDashboard()` already showed.
    5. Two cosmetic-only unused IDs (`drawerLayoutSpeechBubble` in `sheet_cat_drawer_light.xml`, `cardSelectedDetail` in `dialog_progress_history.xml`) with no code reference — left alone.
  - Fixes shipped in `MainActivity.kt`:
    - Added the missing `checkGuardianLocked()` guard to the Shorts/Reels hide-button toggle, matching the per-app switches.
    - Deleted the dead `ActivityMainBinding` field, its inflate call, `setupUI()`, `setupListeners()`, and every dead-binding line left in `updateGuardianUI()`, `updateDashboard()`, `updateEquipButtonState()`, `updateThemeChips()`, and `checkPermissions()`. Deleted the now-orphaned `activity_main.xml` layout.
    - Added the missing `bindingLight` branch to `updateDeviceOwnerUI()` so the light-theme anti-uninstall button now reflects active/admin/unprotected state.
    - Added the pending-limit-change label to `updateDarkDashboard()`.
    - Mid-cleanup regression (see [[Mistakes to Avoid#[ERR-057]]]): the dead-code deletion range, found by grepping only `setup*`/`update*` function names, accidentally swallowed a live shared helper (`handleDeviceAdminButtonClick()`) that had been refactored into that same byte range. Caught by `:app:compileDebugKotlin` failing with two unresolved references; restored the function from the removed inline dialog code visible in `git diff`.
  - Verified `./gradlew.bat :app:compileDebugKotlin` builds successfully after all changes. Not verified on a physical device/emulator this pass — no UI screenshot confirmation that the light-theme device-owner button now visually updates.

- Short-Form Mask Precision, Ad-Earned Bonus Reels, Ad Slot Move, Paywall-on-Open Fix (2026-11-21, v1.0.74 debug, unreleased):
  - Short-form button mask (`KittyAccessibilityService.checkShortFormButtonHider`): now only covers the real nav button. New `isNodeOnTop()`/`hitTest()` hit-tests the button's center, walking views topmost-first (drawing order, then child index); if any other real view (clickable or has text/description) is drawn there, the mask hides. Empty transparent containers are skipped.
  - Mask camouflage: samples the real bar background pixel just beside the mask via `AccessibilityService.takeScreenshot` (API 30+, `canTakeScreenshot="true"` in `accessibility_service_config.xml`), re-sampled when package, bounds or night mode change; falls back to the old per-app theme colors below API 30 or until the first sample lands. Verified by the user on device.
  - Ad slot: the hard-coded 56dp "AD BANNER" box (and `bg_sticker_ad_banner.xml`) was removed; `layoutAdContainer` is now a blank wrap_content container directly below the header in both `activity_main_light.xml` and `activity_main_pixel.xml`, collapsing until a banner loads.
  - Ad-earned bonus reels: a small `btnBonusReels` box inside the blue hero card (light) / stats bar (pixel). Each rewarded ad counts toward the next +10 reels for today; the Nth grant of the day costs N ads. `ScrollDataManager.bonusReelsToday` is added to every reel limit (`getDropPercentage` both branches, `isLimitReached`, limit alert), so the curtain retracts on the next window event. Resets at midnight; hidden in child mode; purr stages reset on grant. Rewarded unit id is Google's TEST id (`shortcut`).
  - Hide-short-form toggle (`isHideReelsButtonEnabled`) now defaults to on; users who explicitly turned it off keep their stored value.
  - Paywall-on-open fix: it never showed because it required both permissions and was blocked whenever the permission dialog showed, and the 3-day slot was spent before the sheet drew. Now no permission gate, it retries when the permission dialog is dismissed, and the timestamp is written only when the sheet actually goes on screen in a RESUMED activity. Verified on device (sheet appeared).
  - Known gaps: paywall sheet is dark over the light theme; cosmetic pack copy lists only 5 cats (not Casper/Toni/Cypher); YouTube/Facebook tab detection still uses loose keyword matching.
  - Release bundle: bumped to versionCode 76 / 1.0.75 and built a signed `app-release.aab` (2026-11-21). Still ships Google TEST AdMob ids. Guardian price shown in-app comes from Play Console (`clawback_parental_monthly` base plans), so the $3/mo and $30/yr change must be made there.
  - AdMob app-ads.txt (2026-11-21): created public repo `raxblackwood/raxblackwood.github.io` serving `https://raxblackwood.github.io/app-ads.txt` (pub-3242087169838378). Play listing must list `https://raxblackwood.github.io` as developer website for AdMob verification.
  - Real AdMob ids (2026-11-22): manifest App ID `ca-app-pub-3242087169838378~2959988525`; release builds use banner `/7535005851` and rewarded `/3173536125`, debug builds keep Google test units (`BuildConfig.DEBUG`) to avoid invalid-traffic flags. Bumped to versionCode 77 / 1.0.76, signed `app-release.aab` rebuilt.

- Promo video (2026-11-28): Remotion project at `app-promo/` (1080x1920, 30fps, 12s, composition `ClawsePromo` in `app-promo/src/ClawsePromo.tsx`).
  - Sticker style from `colors.xml` (ink outlines, hard offset shadows, Bricolage Grotesque): reel cards stacking -> "3 hours. gone." -> curtain drops with the kitty peeking -> supported-feed tabs -> "Clawse / Claw back your time / On Google Play" end card, joined by layered three-panel tab wipes.
  - Preview with `npm run dev` in `app-promo/`; export with `npx remotion render ClawsePromo out/clawse-promo.mp4` (rendered 2026-11-28, H.264 + AAC). Audio is synthesized by `app-promo/scripts/make_audio.py` into `public/audio/` (120 BPM music bed, beats on every cut, plus pop/tick/whoosh/impact/swish/peek/chime SFX), no third-party licensing.
  - Music v2 (2026-11-28, user asked for a hookier track): repeating syncopated hook from frame 0 over Bb-F-C-Dm (drop lands on F at the curtain, C->F resolve on the end card); polyBLEP supersaw with sidechain pump, saturated 808 tresillo bass, full drums, ping-pong delay and FFT convolution reverb; whole track low-passed during the spiral, riser + snare roll, one-16th silence before the drop. Measured: >2 kHz energy 10% -> 0.1% in the spiral, gap fully silent, drop +3 dB over intro, final mix peak 0.92 with no clipping. Music volume in Remotion 0.65. Not listened to by the agent; user to judge by ear.

- Google Play Subscriptions Policy Fix (2026-12-04):
  - Play Console flagged "Currency differences with prominent display price" because the paywall showed hardcoded USD prices (`$2.50`, `$3.00 / mo`, `$30.00 / yr`) whenever Play Billing `ProductDetails` had not yet loaded or failed to load, causing a currency mismatch with localized Play Billing checkout carts.
  - `BillingManager`: `getCosmeticFormattedPrice()` and `getParentalFormattedPrice()` now return `String?` (`null` until Play Billing returns localized `formattedPrice`) with no USD fallback. Added `onProductDetailsUpdated` callback and `ensureProductsLoaded()`.
  - `PaywallBottomSheetDialog`: registers `onProductDetailsUpdated` on the UI thread (cleared in `onDestroyView`), calls `ensureProductsLoaded()` on open, and displays neutral non-currency labels (`One-time` / `Unlock all cats` and `Monthly` or `Yearly` / `Subscribe`) until Play Billing provides the localized price.
  - `tools/gen_paywall_layouts.py` + `dialog_paywall.xml` + `dialog_paywall_light.xml`: replaced hardcoded USD placeholder strings with neutral non-currency labels.
  - Verified `.\gradlew.bat compileDebugKotlin testDebugUnitTest` passes (`BUILD SUCCESSFUL`). Not tested on a live device with Play Store billing.

- Instagram Floating Bottom Bar Reels Mask Fix (2026-12-07):
  - Instagram updated its bottom navigation bar to a floating pill that no longer touches the bottom edge of the screen.
  - Because `KittyAccessibilityService.checkShortFormButtonHider()` previously expanded `clips_tab` bounds to `tab.parent` (`b.top = pb.top; b.bottom = pb.bottom`), the Reels mask stretched from the floating Reels tab all the way down to the bottom of the screen.
  - Updated `PKG_INSTAGRAM` in `checkShortFormButtonHider()` to use `clips_tab`'s own screen bounds directly without parent expansion.
  - Updated `sampleMaskColor()` to sample 6 pixels across left/right sides (`bounds.left - 4`, `bounds.right + 4` at 25%/50%/75% height) and pick the median-luminance color, plus a one-shot 600ms settle re-sample so launch transitions do not lock in a stale color, and updated Instagram's dark-mode fallback to `0xFF1C1E21`.
  - Uninstalled the debug APK (`adb uninstall com.clawse.app` -> `Success`) per user request so they can reinstall from Google Play.
  - Verified `.\gradlew.bat testDebugUnitTest` passes (`BUILD SUCCESSFUL`).
  - Bumped `versionCode` to `80` (`versionName = "1.0.80"`) in `app/build.gradle.kts` and built the signed release AAB (`.\gradlew.bat bundleRelease`, `BUILD SUCCESSFUL`) copied to `dist/Clawse-v1.0.80-release.aab`.
  - Release output convention: always copy signed release AABs to `E:\CODES\anti scroller\dist\Clawse-v<versionName>-release.aab`.
  - Not verified on a physical device against live Instagram after the median-sampling update.

- Instagram Reels Refresh Loophole Closure (2026-12-14):
  - Closed the loophole where refreshing Instagram Reels at index 0 (via re-clicking the `clips_tab` bottom nav button while already in Reels, or pulling down in `SwipeRefreshLayout` without a `TYPE_VIEW_SCROLLED` delta) loaded unlimited new Reels without dropping the curtain.
  - `KittyAccessibilityService.handleViewClicked()`: checks `isSelected` and `isInstagramReelsActiveInWindow()` when `clips_tab` is tapped; re-clicking while already in Reels calls `triggerInstagramReelRefresh("Reels tab re-clicked")`, while entering from another tab still resets index to 0 with no drop.
  - `KittyAccessibilityService.handleViewScrolled()`: tightened top-of-Reels pull-to-refresh to `lastInstagramIndex <= 0 && (fromIndex == 0 || fromIndex == -1)` with `effectiveDeltaY < -5` (outside swipe/upward cooldowns) so backward swipes (`1 -> 0`) never false-trigger.
  - `KittyAccessibilityService.checkInstagramReelsRefreshBySignature()`: added a 350ms-throttled `TYPE_WINDOW_CONTENT_CHANGED` check at index `<= 0` using `getInstagramReelSignature()` and `visitedInstagramReels` to catch refreshes when `SwipeRefreshLayout` swallows scroll events, plus text/description inspection on `TYPE_WINDOW_CONTENT_CHANGED` in `checkInstagramRefreshAnnouncement()`.
  - Added unit tests in `app/src/test/java/com/antiscroller/kitty/InstagramReelsRefreshTest.kt` and verified `.\gradlew test` passes (`BUILD SUCCESSFUL`).
  - Installed debug build on `000693485000641` (`A142`); user confirmed live Instagram Reels refresh fix works on device.
  - Bumped `versionCode` to `81` (`versionName = "1.0.81"`) in `app/build.gradle.kts` and built the signed release AAB (`.\gradlew bundleRelease`, `BUILD SUCCESSFUL`) copied to `dist/Clawse-v1.0.81-release.aab` (16,815,680 bytes).

- Adaptive Launcher Icon Tail Fix & Play Console AD_ID Fix (2026-12-14, v1.0.82):
  - Regenerated `ic_kitty_launcher_foreground.png`, `ic_kitty_launcher.png`, and `ic_kitty_launcher_round.png` across all `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}` densities from `Cats/playstore_icon_512.png` (which has the full uncropped tail), scaled to 54% width of the `108dp` adaptive canvas (`max_r <= 127.4 px` inside the `132.0 px` `66dp` circular safe zone at `xxxhdpi`) so circular launchers no longer clip the tail.
  - Added `<uses-permission android:name="com.google.android.gms.permission.AD_ID" />` to `app/src/main/AndroidManifest.xml` to satisfy Play Console's Advertising ID declaration check.
  - Bumped `versionCode` to `82` (`versionName = "1.0.82"`) in `app/build.gradle.kts` and built signed `dist/Clawse-v1.0.82-release.aab` (`.\gradlew bundleRelease`, `BUILD SUCCESSFUL`, 16,728,463 bytes).

- First-Launch Paywall Skip & Premium Ad-Free Banner (2026-12-14, v1.0.83):
  - `ScrollDataManager`: added `hasSkippedFirstPaywallPrompt` (`KEY_HAS_SKIPPED_FIRST_PAYWALL`).
  - `MainActivity`: on the user's very first `onCreate()`, flips `hasSkippedFirstPaywallPrompt = true` and `skipPaywallThisLaunch = true` so `maybeShowPaywallOnOpen()` skips the entire first session (including permission-grant Settings round-trips), then shows normally on subsequent opens per `isPaywallDue()`.
  - `MainActivity`: added `isPremiumUser()` (`isCosmeticPackUnlocked || isParentalSubscribed`, which includes redeemed promo keys) and `hideAndDestroyBannerAd()`, wired into `setupAdBanner()`, `onResume()`, and `showPaywallDialog()`'s `onPurchaseCompletedListener` so premium users never see the top banner ad.
  - Verified `.\gradlew test bundleRelease` passes (`BUILD SUCCESSFUL`) and copied signed `dist/Clawse-v1.0.83-release.aab` (16,729,301 bytes).

- Competitor Expansion: New Platforms, Downtime, Widget, Streaks, Guardian Audit (2026-12-15, v1.0.84):
  - Removed the "+10 reels for watching an ad" feature completely (rewarded ad, `btnBonusReels`, bonus prefs); the banner ad stays.
  - New platforms in one app registry (`ScrollDataManager.MONITORED_APPS`, `canonicalPackage()` aliases for Lite, regional and browser packages): TikTok (whole app), Reddit and X (only their full-screen video pager), and Browsers (Shorts / Reels / TikTok / Spotlight URLs read from the address bar).
  - Verified on device A142 with a side-by-side `com.clawse.guardian` debug build: Chrome YouTube Shorts counts one reel per new `/shorts/<id>` (landing redirect not charged), X and Reddit viewers count one per new video and swiping back counts nothing, their text feeds and normal web pages stay uncurtained. TikTok is not installed on that phone (not available in India), so its detection is untested.
  - Scheduled Downtime (menu > Downtime): windows with day presets; curtain fully closed on every monitored short-form surface; removal is refused while the window is running and needs guardian unlock on guarded or child phones. Verified on device.
  - Streak + earned cat loans (user chose time-limited loans): a clean day is one where no curtain closed fully from use (downtime does not count). Milestones 3, 7, 14, 30, then every 30 days lend the next premium cat for 7 days and equip it; it returns to the previous cat when the loan ends. Streak badge sits where the ad button was (both themes). Verified a real day rollover on device (streak 2 -> 3, Tabby lent).
  - Home-screen widget `ClawseWidgetProvider` (RemoteViews, 3x2): cat, reels/cap, progress, streak / loan / downtime line. Verified placed on device. Launchers cannot load app fonts, so it uses system bold weights.
  - Guardian audit fixes: removed two exported backdoors in `MainActivity` (launch extra `reset_today` / `ACTION_RESET_REELS` zeroed the count; `ACTION_DEACTIVATE_ADMIN` removed device admin and the uninstall block), and the reset broadcast receiver is now `RECEIVER_NOT_EXPORTED` (both reset attacks reproduced via adb before the fix and blocked after). Child unlink needs guardian unlock and alerts the guardian first. Child mode locks every loosening path even without a PIN. Child telemetry writes `childDailyLimit`, never the guardian's `dailyLimit`. Alerts are queued in WorkManager (`GuardianAlertWorker`) so airplane mode cannot drop them. New alerts: `SHIELD_OFF` (heartbeat + `onUnbind`), `CHILD_UNLINKED`, `CLOCK_CHANGED` (manual time only), `PIN_LOCKOUT`. PIN lockout escalates from 1 min, doubling to 24 h. Limit alert also fires for time mode and per-app limits.
  - Also: privacy policy and accessibility description disclose on-device browser address reading and correct the Guardian data list; light menu "Hide Short-form Buttons" row font fixed; 9 pre-existing lint errors fixed (0 left).
  - Verified `testDebugUnitTest` (47 tests incl. new `ShortFormAndDowntimeTest`), `lintDebug` 0 errors, signed `dist/Clawse-v1.0.84-release.aab` (16,747,630 bytes, rebuilt below).
  - **Before shipping**: deploy `worker/` (`npx wrangler deploy`, new alert types) and `firestore.rules`, re-upload `privacy.html`, and update the Play Console accessibility declaration for browser address reading.
  - Not tested end to end: Guardian alerts with a real linked pair (relay not yet deployed), TikTok, browsers other than Chrome.
  - Review follow-ups (same day): moving the clock backwards no longer resets the day or earns streak days, and with manual time a forward jump earns none; `ScrollDataManager.init` moved to the end of the class (a milestone loan during construction read the uninitialised lazy `promoDeviceId`, crashing promo-key users); child phones compare guardian `appLimits` after normalising (older 4-app pushes re-imported and toasted on every telemetry write); turning off "Protect entire YouTube app" is gated; removing a downtime now waits for midnight unless the guardian has unlocked; the in-app accessibility disclosure mentions browser address reading. Final AAB 16,748,787 bytes.
  - Also before shipping: update the Play Data safety form (reel counts and limits go to Firebase). Until the relay is deployed, child-side unlink fails (relay rejects `CHILD_UNLINKED`).
  - Firestore rules tests (`firebase-dev`, emulator needs JDK 21 at `~/.jdks/jdk-21.0.13.1+2`): 8/8 pass, including a new limit-ownership case. Fixed the `test:rules` script for Node 24 (`node --test test/` treated the folder as a file).

- Guardian Visibility Policy, Themed Dialogs, Widget Button, Premium Delay, Guardian Downtime (2026-12-15, v1.0.85):
  - **Declined: hiding the app icon on the child's phone.** Google Play requires a monitoring app (transmits a person's activity to another) to show a persistent notification and an identifiable icon and not cloak itself; hiding the launcher icon breaks policy and is flagged as stalkerware. The visible, Play-legal way to stop a child removing it is Device Owner uninstall-block (already supported via `KittyAdminReceiver.setUninstallBlocked`, set over ADB).
  - Uninstall prevention vs competition: at parity on strength (Device Owner is the strongest tier; child cannot uninstall or disable), behind only on setup ease (needs ADB/factory-fresh vs Family Link's account flow).
  - Ad removal: deferred per user (not touched this round).
  - **Themed dialogs:** `ThemeOverlay.Clawse.Dialog.Light` / `.Pixel` in `themes.xml` + `themedDialog()` helper; all 41 `MaterialAlertDialogBuilder(this)` in `MainActivity` now themed (cream/ink or dark/amber, rounded, bricolage). Verified both themes on device.
  - **In-app Add Home Widget:** menu row in both `sheet_main_menu(_light).xml` -> `requestPinWidget()` (`AppWidgetManager.requestPinAppWidget`, falls back to a toast). Verified pin dialog on device.
  - **Premium popup after 3 min:** `maybeShowPaywallOnOpen` now posts `paywallRunnable` at `3 min`, cancelled in `onPause`; no launch-time popup.
  - **Guardian can push downtime to the child:** new Firestore `downtimes` field (guardian-writable, child read-only); `pushChildAppLimits` writes only changed fields; child's `listenToChildLink` imports downtimes (normalised compare); guardian UI adds "Downtime" to the child-manage chooser (`showChildDowntimeDialog` / `pickChildDowntime`). `LinkStatus.downtimes` added.
  - **Missed-heartbeat window 1h -> 8h** in `worker/src/index.js`: a phone offline overnight no longer false-alarms; a daytime uninstall is still caught. Note: an offline overnight uninstall is only ever caught by this server watchdog (on-device interception dies with the app if it was offline at uninstall) - unavoidable tradeoff with false alarms, 8h is the compromise.
  - **New apps (TikTok/Reddit/X/Browsers) default on, first turn-off instant:** `canTurnOffInstantly`/`consumeInstantOff` one-time grace (seeded `KEY_INSTANT_OFF_GRACE`), so nobody is stuck 24h on an auto-enrolled app.
  - Verified: 47 unit tests, lint 0 errors, 9/9 Firestore rules tests (added guardian-owns-downtimes case; fixed an identical-value no-op in the test). Bumped to `1.0.85` (`versionCode 85`).
  - Review follow-ups (gate skipped after its fix agent hit a claude session limit): `ShortForm.isVideoKey` made null-safe (no `!!`), guardian alert retry cap 40 -> 15 (~a day). Two review findings accepted as-is per user: shadow-impl tests (pre-existing, Robolectric not set up) and claim-time child dailyLimit seed (guardian push takes over after pairing). 47 unit tests pass; signed `dist/Clawse-v1.0.85-release.aab` (16,754,036 bytes). no-mistakes gate not completed (opencode gemini free-tier quota, claude session limit); work committed on `feat/themed-premium-promo-keys`, not pushed.

- Pearl UI Redesign & Google Pay Edge Tray (2026-12-17, unreleased on `fm/clawse-v3-theme`):
  - Preserved the previous Calm v3 UI on git branch `backup/ui-v3-calm` at commit `dcbca4f` while keeping legacy `*_calm.xml`, `*_light.xml`, and `activity_main_pixel.xml` files intact so `CalmLayoutParityTest` continues to pass.
  - Replaced `MainActivity`'s view layer with the new Pearl UI (`activity_main_pearl.xml` + `PearlMainController.kt`) built to the approved Lavish UI Reference Board.
  - Home (`layerHome`): centered today's reel count, `reels today, limit X` subtitle, `Active`/`Setup` status pill, `This week` bar chart (`PearlWeekBarView`, tap opens History), `Edit reel limit` button, and swipe-down gesture to open Modes.
  - Edit Reel Limit (`layerEditLimit`): dark rounded card holding the equipped cat's loaf sprite, tabular limit number (tappable for keyboard entry), and draggable tick ruler (`PearlRulerView`) with `#E8B100` yellow needle.
  - Modes (`layerModes`): 2x2 frosted tile grid (`Strict mode` lime when active, `Guardian` teal boundary when bought/active and lock badge before buying, `Skins`, `Downtime` lime when active) plus top-right gear popover (`Apps watched`, `History`, `Theme`, `Permissions`, `Cat purr sounds`, `Add home widget`, `How it works`).
  - Dedicated Settings sub-pages (`layerSubPage`): `Apps watched` (all 8 monitored apps, each tapping into a dedicated `<App>` settings page for Reels/Time mode, minutes, schedule, hide-tab, and feed toggles), `History` (`Week`/`Month` segmented chart + `Streak` and `Best day` cards), `Theme` (`Light` Pearl white, `Dark` Ink and glass, `Match phone`), and `How it works` (3-step glow card).
  - Skins (`layerSkins`): liquid-glass radial-glow card featuring live `KittyCurtainView` preview, monospace cat title, draggable ruler + dots across all 9 real Clawse cats (`Ginger`, `Casper`, `Tabby`, `Saturn`, `Rolex`, `Salmon`, `Katrina`, `Toni`, `Cypher`), bottom `Equip` + `+` glass pill, and rising `All skins` 3x3 grid drawer with pixel loaf icons and lock/equipped badges.
  - Rising sheets & pop-ups (`layerSheetContainer`): `Strict mode`, `Guardian` (PIN, linking, child live controls), `Downtime` (`From`/`To` time pickers + `M T W T F S S` day chips + active window removal), and frosted `Permissions` pop-up with monochrome icons.
  - Google Pay edge tray (`GPayEdgeTrayView` + `KittyOverlayManager.showGPayEdgeTray()` + `KittyAccessibilityService`): right-edge concave black notch slides in over Google Pay (`com.google.android.apps.nbu.paisa.user` / `com.google.android.apps.walletnfcrel`) with a red crossed-out accessibility icon (`TURN OFF` -> `pauseForPayment()` / `disableSelf()`) and a muted gray icon to dismiss for that visit.
  - Verified `.\gradlew.bat testDebugUnitTest assembleDebug` passes (`PearlChartHelperTest`, `CalmLayoutParityTest`, `UiThemeResolveTest`, and all existing tests), installed on phone `000693485000641`, and visually inspected on-device screenshots across Home, Edit Limit, Modes, Popover, Apps Watched, App Detail, History, Theme, How it works, Skins + All skins drawer, Strict/Guardian/Downtime sheets, and Permissions pop-up.
  - Not verified live on device: Google Pay edge tray rendering over live Google Pay (Clawse Accessibility is not currently enabled in device Settings on `000693485000641`) and Dark theme (`Ink and glass`) visual pass.

- Firebase Project Switch (`drive-project-469709`) & Sign In with Google (2026-12-18):
  - Switched `app/google-services.json` and `.firebaserc` to the new Firebase project `drive-project-469709` and ignored `google secrets/` in `.gitignore`.
  - Added Android Credential Manager dependencies (`androidx.credentials:credentials:1.3.0`, `androidx.credentials:credentials-play-services-auth:1.3.0`, `com.google.android.libraries.identity.googleid:googleid:1.1.1`) in `app/build.gradle.kts` and keep rules in `app/proguard-rules.pro`.
  - Added `GoogleAuthManager` (`app/src/main/java/com/antiscroller/kitty/auth/GoogleAuthManager.kt`) using `GetGoogleIdOption` and Firebase Auth, linking existing anonymous Guardian sessions via `linkWithCredential` (with `FirebaseAuthUserCollisionException` fallback) plus `signOut()` and `deleteAccount()`.
  - Added `Account` row to the Pearl Settings popover (`activity_main_pearl.xml`), `pearl_page_account.xml`, `ic_pearl_account.xml`, and `SubPage.ACCOUNT` / `bindAccountPage()` in `PearlMainController.kt`.
  - Added mandatory full-screen `layerAuthGate` in `activity_main_pearl.xml` + `PearlMainController.syncAuthGate()` + `MainActivity.continueAfterAuthGate()` so users must sign in with Google before entering the app (onboarding/setup/permissions/paywall wait until signed in; sign-out/delete returns to the gate).
  - Updated `privacy.html` to disclose Google sign-in and in-app account deletion.
  - Deployed `firestore.rules` and `firestore.indexes.json` to `drive-project-469709`, and moved `clawback-guardian` Cloudflare Worker (`https://clawback-guardian.hussrun.workers.dev`, `FIREBASE_PROJECT_ID = "drive-project-469709"`, `FIREBASE_SERVICE_ACCOUNT` secret) to `colonistx@gmail.com` (`GUARDIAN_RELAY_URL` updated in `app/build.gradle.kts`).
  - Updated initial setup (`dialog_initial_setup*.xml` + `MainActivity.showInitialSetupDialog()` / `showChangeLimitDialog()`): collapsed Protected Apps into a clickable drawer (`4 of 4` summary), capped typed limits to `5..250` with a shared `max250InputFilters()` `InputFilter`, bumped to `versionCode 92` (`1.0.92`), passed 71/71 unit tests across 13 suites, and built signed `dist/Clawse-v1.0.92-release.aab` (`15,304,493` bytes).
  - Redesigned `layerAuthGate` (`activity_main_pearl.xml`, `bg_auth_gate_canvas.xml`, `bg_auth_medallion.xml`, `bg_auth_google_pill.xml`, `ic_google_g.xml`, `PearlMainController.kt`) to a warm-porcelain `#FCFBF9` -> `#F5F2EE` full-bleed canvas with matching light system bars, soft-white circular `kitty_ginger_loaf` medallion, `figtree_medium` editorial headline, and bottom-anchored pure-white `Continue with Google` pill; verified live on `A142` via `pm clear` + screenshot.
  - Simplified `dialog_initial_setup*.xml` to a clean `"Daily reel limit"` heading + single input (`25 (5 - 250)`) and a borderless inline `"Protected apps"` text + count + chevron drawer toggle above `"Continue"`.
  - Device install preference: whenever pushing/installing a new debug build on a connected phone, always wipe app data (`adb shell pm clear com.clawse.app`) and relaunch `MainActivity` so the user can test fresh from the first-launch login screen.
  - Populated initial setup Protected Apps drawer dynamically with all 8 `ScrollDataManager.MONITORED_APPS` (`Instagram`, `YouTube`, `Snapchat`, `Facebook`, `TikTok`, `Reddit`, `X`, `Browsers`) across `dialog_initial_setup*.xml` and `MainActivity.showInitialSetupDialog()`, bumped to `versionCode 93` (`1.0.93`), passed 71/71 unit tests across 13 suites, and built signed `dist/Clawse-v1.0.93-release.aab` (`15,306,235` bytes).
  - Enabled **Email/Password** in Firebase Console (`drive-project-469709`, free Spark plan), added **Username and password** alongside **OAuth** in Play Console Data safety and submitted for review, and redesigned `layerAuthGate` to the dark-teal atmospheric UI (`AuthTealBackdropView.kt`, `bg_auth_root_teal.xml`, `bg_auth_capsule_white.xml`, `bg_auth_capsule_glass.xml`, `bg_auth_chip_teal.xml`, `bg_auth_dark_input.xml`, slimmer `48dp` **Sign In** and **Register** capsules, untinted `42dp` Clawse pixel cat logo) with nested **Sign In** / **Register** sub-screens supporting **Google** and **Email & Password** + **Forgot password?** (arc dims to `22%` behind the form); verified 71/71 unit tests, installed fresh (`pm clear`) on `A142`, and visually verified both Landing and Sign In screenshots.
  - Bumped to `versionCode 94` (`1.0.94`), passed 71/71 unit tests across 13 suites, and built signed `dist/Clawse-v1.0.94-release.aab` (`15,317,953` bytes).
  - Added `GetSignInWithGoogleOption` fallback in `GoogleAuthManager.kt` for `NoCredentialException`, bumped to `versionCode 95` (`1.0.95`), passed 71/71 unit tests, and built signed `dist/Clawse-v1.0.95-release.aab` (`15,319,217` bytes).
  - **Resolved (2026-12-20) - Google Sign-In `"Sign-in cancelled"` root cause:** Pulled the Play Store-installed `com.clawse.app` v1.0.95 APK from `A142` (`000693485000641`) and extracted its actual signing certificate (rotated Play App Signing key). It did NOT match either `keystore/release.jks` (`4b:e2:6d:...`) or the previously registered Play cert (`a9:2c:63:...`). Added the missing certificate fingerprints to `com.clawse.app` (`1:1271231800:android:c400bc73f84bdfa78e3dcd`) in Firebase Console (`drive-project-469709`):
    - SHA-1: `37:4a:a4:ab:94:5a:c9:50:34:02:78:8a:4c:e8:44:ef:d7:39:ff:14`
    - SHA-256: `B8:BE:F7:3C:88:98:26:31:7B:47:88:B3:E7:C1:72:1E:1F:D0:87:25:5A:4C:E2:B5:2C:F8:4F:DA:11:C9:09:C6`

- v1.0.96 Handoff (2026-12-20): Paywall gating, Ultra-Minimal Pearl paywall (Iteration C), Strict Mode info icon, editable Account name, and widget fix.
  - **Guardian & PIN paywall gating:**
    - `MainActivity.kt`: Added `requireGuardianSubscription()` gating `showSetPinDialog()`, `showNewPinPromptDialog()`, `showGuardianRoleChooserDialog()`, `showConfigureGuardianEndpointDialog()`, `showPairChildPhoneDialog()`, and `sendTestGuardianAlert()`.
    - `PearlMainController.kt`: `guardianOwned` now strictly checks `dm.isParentalSubscribed`. Added `requireGuardianPro(closeSheetFirst)` gating Guardian tile tap (unless already active for lapsed users to unlock/unlink), setting a new PIN, pairing/linking/changing code, test alerts, `setChildGuardingEnabled()`, `toggleChildApp()`, and all remote kid controls.
  - **Clawse Premium pop-up (Iteration C - Ultra-Minimal Pearl, chosen via Lavish Editor):**
    - Rebuilt `dialog_paywall_calm.xml` with title only, single `One-time` pill + horizontal 7-cat sprite strip + single price CTA (`Unlock all cats · <price>`), lime `3 days free` pill + 4 concise check-dot Guardian items (`PIN lock`, `Tamper alerts`, `Live reel count`, `Remote limits`), segmented `Monthly` / `Yearly (-17%)` toggle, single CTA (`Try free, then <price>` / `Subscribe · <price>`), and `Restore · Promo key` footer.
    - Trimmed filler copy, outdated webhook/ntfy text, and duplicate prices from `dialog_paywall_light.xml`, `dialog_paywall.xml`, and `PaywallBottomSheetDialog.kt` while keeping all 13/13 `DialogPaywallBinding` IDs and view types identical.
    - Added `color/paywall_seg_text.xml` and `drawable/bg_paywall_{check_dot,soft_pill,lime_pill,seg_track,seg_item}.xml`.
  - **Strict Mode label & info icon:**
    - Removed `"No pause, 5:50 AM lock"` and `"Removal lock (5:50 - 6:00 AM)"` copy from `activity_main_pearl.xml`, `pearl_sheet_strict.xml`, and `PearlMainController.kt`.
    - Added circular `i` button (`btnTileStrictInfo` / `btnSheetStrictInfo` using `@drawable/ic_calm_info`) next to **Strict mode** opening `showStrictModeInfoDialog()` explaining the 5:50-6:00 AM removal window. Tile/sheet subtitle simplified to `On` / `Off` / `PIN priority`.
  - **Editable display name in Account tab:**
    - Added `accountDisplayName` pref in `ScrollDataManager.kt` and `updateDisplayName()` (Firebase `UserProfileChangeRequest`) in `GoogleAuthManager.kt`.
    - Updated `pearl_page_account.xml` and `PearlMainController.bindAccountPage()` to replace hardcoded `"Clawse User"` with saved/Firebase display name (`"Set your name"` fallback), added `Edit` pill on profile card + `Display name` row opening a save dialog.
  - **Widget `"Can't load widget"` fix:**
    - Replaced disallowed `<View>` divider at line 180 of `widget_clawse.xml`, `widget_clawse_pearl_light.xml`, and `widget_clawse_pearl_dark.xml` with `<TextView>` (`android.view.View` is not `@RemoteView` and throws `InflateException` in launchers and picker previews).
  - **Version bumped** to `versionCode = 96` (`versionName = "1.0.96"`) in `app/build.gradle.kts`.
  - **Verification & build (2026-12-20):**
    - Pulled `94c44f6` (`fm/clawse-v3-theme`), passed `./gradlew testDebugUnitTest lintDebug`, and built signed `dist/Clawse-v1.0.96-release.aab` (`15,328,666` bytes).
    - **Pending on-device verification:** (1) Google Sign-In works without `"Sign-in cancelled"`, (2) Guardian/PIN opens paywall when unsubscribed, (3) Iteration C paywall renders cleanly across themes (especially `Yearly (-17%)` and trial pill contrast), (4) Strict Mode `i` dialog, (5) Account display name editing, and (6) home screen widget loads cleanly.
- Account-Linked Premium, Guardian-Only Billing, & Side-by-Side Multi-Host Screens (2026-12-21):
  - **Account-linked premium storage (`users/{uid}` in Firestore):**
    - `GoogleAuthManager.kt` now syncs `isCosmeticPackUnlocked`, `isParentalSubscribed`, and `isParentalUnlimited` to `users/{uid}` on Google Sign-In, Email Sign-In, purchase, restore, and promo key redemption, and clears account-synced flags on `signOut()`.
    - `ScrollDataManager.kt` keeps account-synced entitlement keys (`account_*`) separate from local Play Billing keys so `BillingManager.queryActivePurchases()` on a secondary device does not wipe out account-linked premium.
    - `firestore.rules` adds strict per-user `users/{uid}` read/create/update rules.
  - **Guardian-only premium & 1-host limit with Unlimited upgrade:**
    - Removed `requireGuardianSubscription()` / `requireGuardianPro()` from Host ("Phone to protect") flows (`showGuardianRoleChooserDialog`, `showConfigureGuardianEndpointDialog`, Guardian sheet `Link a phone` / `Protected phone` actions) so only the Guardian phone needs premium.
    - Added `PRODUCT_PARENTAL_UNLIMITED = "clawback_parental_unlimited"` in `BillingManager.kt` and `isParentalUnlimited` in `ScrollDataManager.kt`.
    - Standard Guardian premium allows 1 connected host phone; tapping `"Connect another phone"` (or `showPairChildPhoneDialog()` when `pairedCount >= 1 && !isParentalUnlimited`) opens the upgrade pop-up (`"Add/upgrade the plan to get unlimited, to connect unlimited host phones."`).
  - **Side-by-side multi-host screens (`GuardianEdgeMorphLayout` + `PearlMainController`):**
    - Extended `GuardianEdgeMorphLayout` from a 2-screen toggle to a multi-page `[Host 1, Host 2, ..., Host N, Me]` side-by-side sequence where each screen keeps covering from the right (and swiping back from the left), with `outgoingHostSnapshot` bitmap caching for seamless Host-to-Host liquid balloon morphs.
    - `PearlMainController` tracks `selectedHostCode` so `Guard` toggle, `Daily limit`, `Apps watched`, and `Guardian` sheet actions target the currently viewed host phone.
  - **Verification:** `./gradlew testDebugUnitTest` passed (`BUILD SUCCESSFUL`). Note: `firestore.rules` needs `firebase deploy --only firestore:rules` and `clawback_parental_unlimited` needs to be configured in Play Console.
- Games Blocking (2026-12-21):
  - Added `PKG_GAMES = "games"` to `ScrollDataManager.MONITORED_APPS` (`isGamePackage()` checks `ApplicationInfo.CATEGORY_GAME`, `FLAG_IS_GAME`, and `GAME_PACKAGE_PREFIXES` with a `ConcurrentHashMap` cache).
  - Defaults `PKG_GAMES` to `isEnabled = false, mode = AppRule.MODE_TIME, timeLimitMinutes = 0` (immediate block when enabled, or configurable daily minutes/schedule in `Apps watched` -> `Games`).
  - Exposed `Games` (`GAME` badge, `"All installed games"`) in `PearlMainController.bindAppsWatchedPage` and `bindAppDetailPage`, and in Guardian child app toggles.
  - Added `gamesBlockingRecognizesKnownGamePackages` in `GuardianModeLogicTest.kt`; `./gradlew testDebugUnitTest` passed (`BUILD SUCCESSFUL`).
- Top-Edge Liquid Capsule Morph & Time-Bound Games Mode (2026-12-21):
  - Designed and iterated `clawse-games-mode.html` in Lavish Editor (v3 flat capsule -> liquid metaball merge + `0.35x Slow-Mo` approved by user).
  - Built `ui/pearl/TopModeMorphLayout.kt` with pure unit-testable `TopModeMorphMath` (razor-sharp flat capsule at rest with zero droop, GPU `RenderEffect` blur + alpha-threshold metaball fuse on API 31+ with cubic bridge fallback on API 26-30, floating droplet preview, and portal bloom into incoming mode).
  - Wrapped `[layerHome, layerGamesHome]` inside `homeTopModeMorph` as Child 0 of `GuardianEdgeMorphLayout` in `activity_main_pearl.xml`, preserving zero collision with side-edge Guardian Host/Me trays and swipe-up Modes.
  - Added `layerGamesHome` (`Set cap` picker `15..120m / 0m Block all`, `Block now / Turn off / Unblock`, remaining time hero readout) styled in `PearlSoftClayStyler.kt` and wired in `PearlMainController.kt`.
  - Updated `ScrollDataManager.gamesDropPercentage()` so games run 100% unobstructed (`0f`) while time remains and drop the full-screen Kitten Lock (`1.0f`) at `0m` (plus `5m` / `1m` remaining toast warnings in `KittyAccessibilityService.kt`).
  - Added `gamesDropPercentageStaysUnobstructedUntilZero` and `topModeMorphIsFlatAtRestAndExpandsCleanly` in `GuardianModeLogicTest.kt`; `./gradlew.bat testDebugUnitTest` passed (`BUILD SUCCESSFUL`).
- Modes Info Icons, Casper/Saturn Removal, & 15/15/15 Streak Skin Unlocks (2026-12-21):
  - Added `"i"` info icon buttons (`btnTileGuardianInfo`, `btnTileSkinsInfo`, `btnTileDowntimeInfo`) alongside `btnTileStrictInfo` in `activity_main_pearl.xml` and wired tinted info dialogs in `PearlMainController.kt` (hidden in Kid Controls context).
  - Removed **Casper** and **Saturn** from `ScrollDataManager.kt`, `PearlSkinsCatalog.kt`, `ClawseWidgetProvider.kt`, `activity_main_pearl.xml`, `PearlMainController.kt` (default Guardian loaf switched to `kitty_tabby_loaf`), `dialog_paywall*.xml`, and unit tests (`7` active skins remain: `Ginger`, `Tabby`, `Rolex`, `Salmon`, `Katrina`, `Toni`, `Cypher`).
  - Updated streaks to the **15/15/15 rule**: `ScrollDataManager.isCleanStreakDay()` requires `< 15` reels **and** `< 15` min of games; every `15` clean days in a row (`15`, `30`, `45`, ...) permanently unlocks the next locked skin in `unlockedStreakThemes` (no longer a temporary 7-day loan).
  - Updated `MainActivity.showStreakDialog()`, `maybeAnnounceCatLoan()`, and unit tests (`ShortFormAndDowntimeTest`, `PearlChartHelperTest`, `UiThemeResolveTest`, `EntitlementsAndGuardianTest`); `./gradlew.bat testDebugUnitTest` passed (`BUILD SUCCESSFUL`).
- +10m Game Grace, `PROFILE_TAMPER` Guard, & Instagram DM Curtain Fix (2026-12-21):
  - **10-minute "Finish match" grace (`ScrollDataManager.kt`, `activity_main_pearl.xml`, `PearlMainController.kt`, `PearlSoftClayStyler.kt`):**
    - Once per day, when `<= 10m` remain on an active Games timer, `Finish match (+10m · from tomorrow)` appears on `layerGamesHome`, granting `+10m` today (`KEY_GAME_GRACE_BONUS_SEC`) and deducting `10m` from tomorrow's budget (`KEY_GAME_DEBT_TOMORROW_SEC` rolled over in `checkAndPerformMidnightReset()`).
    - Updated `KittyAccessibilityService` game warnings to `10 min` (noting 10m grace available) and `1 min`.
  - **`PROFILE_TAMPER` alert & clone/dual-app guard (`GuardianAlertManager.kt`, `KittyAccessibilityService.kt`):**
    - Added `EVENT_PROFILE_TAMPER = "PROFILE_TAMPER"` (`HIGH_PRIORITY`) and `isCloneOrMultiUserApp()` matching known parallel/dual-space/island apps; pops `GuardianUnlockActivity` (or `BreathingFrictionActivity`) when Guardian/Child lock is enabled and queues the alert via WorkManager (survives offline).
  - **Instagram DMs curtain fix (`KittyAccessibilityService.kt`):**
    - Root cause: `isShortFormSurfaceActive()` and `isShortFormSurfaceCached()` fell through to `else -> true` for `PKG_INSTAGRAM`, and `isInstagramDmOpen()` missed Inbox/Notes/Search view IDs.
    - Added explicit `PKG_INSTAGRAM` DM checks in both surface helpers, expanded `isInstagramDmOpen()` with Inbox/header/notes/share view IDs, tracked `isInstagramDmCurrentlyActive`, and hid the overlay immediately on DM scroll or DM icon tap.
  - **Verification:** Added grace & tomorrow-debt assertions in `GuardianModeLogicTest.kt`; `./gradlew.bat testDebugUnitTest` passed (`BUILD SUCCESSFUL`).
- Transparent Curtain, 50% Smaller Cat, & Device Install (2026-12-21):
  - Updated `KittyCurtainView.kt`: curtain fabric alpha set to `46` (~`18%` opacity) and pleats to `20` (~`8%`) while descending/previewing so the feed stays clearly visible behind it, restoring solid opaque (`255` / `51`) only at the `100%` lock (`animatedProgress >= 0.96f`).
  - Halved cat size across all skins (`PREVIEW_VISIBLE_CAT_H_DP = 68f`, `PREVIEW_CAT_MAX_H_DP = 75f`, `PREVIEW_CAT_MAX_W_DP = 48f`, and `baseCatW` halved to `totalW * 0.11f` clamped `105..135`).
  - Updated `PearlChartHelperTest.kt` to `68f * density`; `./gradlew.bat testDebugUnitTest assembleDebug` passed (`74` tests).
  - Installed `app-debug.apk` fresh on connected phone `000693485000641` (`adb install -r`, `pm clear com.clawse.app`, relaunched `MainActivity`).
- Morph Speedup, History Streak Goal, & OEM Battery/Autostart (2026-12-21):
  - **`TopModeMorphLayout.kt`:** cut switch animation from `740ms` -> `360ms` (reverse `210ms`), moved `playSettlePop()` to its own `settleAnimator` (`160ms`), cancelled it immediately on `ACTION_DOWN`, and committed pending switches at `morphProgress >= 0.80f` for instant re-swiping.
  - **History page (`pearl_page_history.xml`, `PearlMainController.kt`):** updated `"Streak"` label to `"Streak goal = 15"` with a tinted `"i"` info button (`btnHistoryStreakInfo`) opening `showStreakDialog()`.
  - **OEM Battery Killers (`AndroidManifest.xml`, `pearl_popup_permissions.xml`, `MainActivity.kt`, `PearlMainController.kt`):** added `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, a `Keep alive (Battery & Autostart)` tile in the Permissions popup showing live exemption state, and `requestBatteryAndAutostart()` launching battery exemption + OEM Autostart intents (Xiaomi/MIUI, Oppo/Realme/OnePlus, Vivo, Huawei, Samsung) with App Info fallback.
  - **Verification:** `./gradlew.bat testDebugUnitTest assembleDebug` passed (`BUILD SUCCESSFUL`), installed fresh (`pm clear` + launch) on `000693485000641`.
- QC Audit & Silent-Kill `Fix Now` Banner (2026-12-21):
  - Audited connected `Nothing A142` (Android 17, SDK 37): Doze whitelist (`user,com.clawse.app,10035`) passed, forced deep Doze and `am kill com.clawse.app` both kept `KittyAccessibilityService` enabled; flagged `AUTO_REVOKE_PERMISSIONS_IF_UNUSED` (`default`), `BootReceiver` missing `GuardianHeartbeatWorker` reschedule, and no persistent foreground notification.
  - Added 1-tap `bannerAccessibilityFix` (`"Protection paused · Accessibility is off"` + **`Fix Now`**) on Home (`activity_main_pearl.xml`, `PearlMainController.kt`, `PearlSoftClayStyler.kt`), jumping directly to Accessibility settings and hiding automatically once enabled.
  - `./gradlew.bat testDebugUnitTest assembleDebug` passed (`BUILD SUCCESSFUL`), installed fresh (`pm clear` + launch) on `000693485000641`.
- v1.0.97 Release AAB — Guardian Free-For-Now Switch (2026-12-21):
  - Added single toggle `ScrollDataManager.GUARDIAN_PAYWALL_ENABLED = false` to make Guardian Mode and unlimited host phones free right now while keeping all Play Billing (`PRODUCT_PARENTAL_MONTHLY`, `PRODUCT_PARENTAL_UNLIMITED`), 1-host limit, Unlimited upgrade pop-up, and Firestore `users/{uid}` sync intact (flip to `true` to re-enable paid Guardian).
  - Separated raw `hasPaidParentalSubscription` / `hasPaidParentalUnlimited` getters for `GoogleAuthManager.syncEntitlementsToAccount()`, `BillingManager.queryActivePurchases()`, and `MainActivity.isPremiumUser()` / `maybeShowPaywallOnOpen()` so free users do not get fake `true` entitlements persisted to Firestore or ads disabled accidentally.
  - Updated `PaywallBottomSheetDialog` to show `"Free for now ✓"` (`Free` badge) while `GUARDIAN_PAYWALL_ENABLED == false`.
  - Confirmed `Forgot password` (`btnAuthForgotPassword` -> `GoogleAuthManager.sendPasswordReset()`) is wired and enabled on Email Sign-In.
  - Bumped to `versionCode = 97` (`versionName = "1.0.97"`), passed `./gradlew.bat testDebugUnitTest bundleRelease` (`BUILD SUCCESSFUL`), and built signed `dist/Clawse-v1.0.97-release.aab`.

- Guardian PIN Sync Tightening (2026-12-21):
  - Added `ScrollDataManager.hasAppRules()` and guarded `GuardianLinkManager.listenToChildLink()` so meta-only `appLimits` JSON does not overwrite the child's app rules or trigger a false toast.
  - Changed `setChildReelsAllowed()` and `syncGuardianPinToChild()` to fall back to `"{}"` instead of the Guardian's own `dm.exportAppRulesJson()` when `existingAppLimits` is null.
  - Replaced `MainActivity.lastSyncedPinKey` with `syncedPinKeys` tracking `code:hash:salt`, clearing failed entries on `!ok` so snapshot updates retry automatically, and waiting for callbacks before toasting sync success or failure.
  - Skipped the redundant current-PIN prompt in `MainActivity.showSetPinDialog()` when `isMaintenanceModeActive()` is already true.
  - Added null/blank/invalid checks for `hasAppRules()` in `GuardianModeLogicTest.kt`; `./gradlew.bat testDebugUnitTest` passed (`BUILD SUCCESSFUL`).

- Play In-App Updates & v1.0.98 Release AAB (2026-12-21):
  - Added `com.google.android.play:app-update-ktx:2.1.0` in `app/build.gradle.kts` and bumped to `versionCode = 98` (`versionName = "1.0.98"`).
  - Wired Flexible Google Play In-App Updates in `MainActivity.kt`: checks once per session in `continueAfterAuthGate()`, launches Play's update sheet, listens via `InstallStateUpdatedListener`, and shows a themed `"Update ready"` restart dialog calling `completeUpdate()` once `InstallStatus.DOWNLOADED` fires (also checked on resume).
  - Unregisters `installStateListener` in `onDestroy()` and logs update check failures quietly (expected on sideloaded/debug builds).
  - Verified `./gradlew.bat testDebugUnitTest bundleRelease` passed (`BUILD SUCCESSFUL`) and produced signed `dist/Clawse-v1.0.98-release.aab` (includes the Guardian PIN sync tightening and uncommitted `Change PIN` button).

- Games Blocking Root-Cause Fixes & Live Device Verification (2026-12-21):
  - **Root cause 1 (`AndroidManifest.xml`):** `<queries>` only declared `ACTION_MAIN`/`CATEGORY_HOME`, missing `CATEGORY_LAUNCHER`. On Android 11+, `PackageManager.getApplicationInfo()` threw `NameNotFoundException` for any game not in `GAME_PACKAGE_PREFIXES` (e.g. `com.natenai.glowhockey`, `com.chess`, `com.asurafall.app`), permanently caching `false` in `gamePackageCache`. Added `<intent>` for `ACTION_MAIN`/`CATEGORY_LAUNCHER` (no `QUERY_ALL_PACKAGES` needed).
  - **Root cause 2 (`KittyAccessibilityService.kt`):** OEM game dashboards/boosters (`com.nothing.ntgamedashboard` observed live) and floating Play Games sign-in banners (`com.google.android.gms`) fired accessibility events over the running game, triggering `"Curtain leak prevented"` and hiding the curtain immediately. Added OEM game-overlay packages to `isIgnoredPackage()` and guarded the unmonitored-app hide block to check `getActiveForegroundPackage()` first so floating overlays never knock the curtain off a focused monitored app.
  - **Verification:** Rebuilt `assembleDebug`, installed via `adb install -r` on `000693485000641` (preserving user data), confirmed `com.natenai.glowhockey`, `com.asurafall.app`, and `com.chess` all keep the fullscreen Clawse curtain attached (visually confirmed via `chess_blocked2.png`), and passed `./gradlew.bat testDebugUnitTest`.
  - **Note:** `dist/Clawse-v1.0.98-release.aab` was built before this fix; rebuild release AAB before uploading to Play Console.

- Recents-Return Curtain Bypass Fix (2026-12-21):
  - **Root cause (`KittyAccessibilityService.kt`):** On launch and when returning from Recents, `com.nothing.launcher` emits a trailing accessibility event 180-400ms after the game regains focus.
    The unmonitored-app hide block skipped checking `getActiveForegroundPackage()` for launcher events (`!isLauncherPackage(eventPkg)`), and the window transition block dismissed overlays on `eventPkg` before checking `getActiveForegroundPackage()`.
    Additionally, `onAccessibilityEvent` dropped `TYPE_WINDOWS_CHANGED` events whenever `event.packageName` was null.
  - **Fix (`KittyAccessibilityService.kt`):** Resolved null `packageName` for `TYPE_WINDOWS_CHANGED` via `getActiveForegroundPackage()`.
    Removed the `!isLauncherPackage(eventPkg)` exemption in the unmonitored-app hide block so trailing launcher events cannot dismiss the curtain while a monitored app holds focus.
    Moved `getActiveForegroundPackage()` ahead of the `eventPkg` launcher/unmonitored dismissal checks in the window transition block and stopped the usage timer when an active non-monitored window takes focus.
  - **Verification:** Passed `.\gradlew.bat testDebugUnitTest assembleDebug` and verified live on `000693485000641` across `com.chess` and `com.natenai.glowhockey` (curtain attached on initial launch, hidden in Recents, re-attached and held after returning from Recents, hidden on Home).
  - **Note:** `dist/Clawse-v1.0.98-release.aab` predates both the games-blocking fix and this Recents-return fix; rebuild before uploading to Play Console.

- Rebuilt v1.0.98 Release AAB (2026-12-21):
  - Re-ran `.\gradlew.bat testDebugUnitTest bundleRelease` (`BUILD SUCCESSFUL`) after the games-blocking and Recents-return curtain fixes.
  - Replaced `dist/Clawse-v1.0.98-release.aab` so it now includes Play In-App Updates, Guardian PIN sync fixes, the `Change PIN` button, games-blocking (`CATEGORY_LAUNCHER` query + game overlay ignores), and the Recents-return bypass fix.

- v1.0.99 Release AAB (2026-12-21):
  - Bumped `app/build.gradle.kts` to `versionCode = 99` (`versionName = "1.0.99"`).
  - Ran `.\gradlew.bat testDebugUnitTest bundleRelease` (`BUILD SUCCESSFUL`).
  - Built signed `dist/Clawse-v1.0.99-release.aab` including Play In-App Updates, Guardian PIN sync fixes, the `Change PIN` button, games-blocking fixes (`CATEGORY_LAUNCHER` query + game overlay ignores), and the Recents-return bypass fix.

- Play rejection fix for Submission 39 (2026-12-23, v1.0.100):
  - Rejected for Accessibility prominent disclosure and missing reviewer credentials.
  - `openAccessibilitySettings()` now shows a non-cancelable Agree / No thanks disclosure first; the GPay "Turn back on" notification routes through it too.
  - Corrected "nothing leaves the phone" claims (strings, onboarding, `privacy.html`, upload guide declaration and Data Safety).
  - Built `dist/Clawse-v1.0.100-release.aab`; 74 unit tests pass. Dialog verified on the Nothing phone (tile, Fix Now, notification action, Agree, No thanks, Back, outside tap).
  - Disclosure reworded as short, gentle bullet points.
  - Fixed YouTube Shorts never being counted: `findAccessibilityNodeInfosByText` returns nothing on YouTube's current Shorts screen, so the signature is now read by walking the node tree (`pickShortSignature`, unit tested). Three new Shorts counted on the phone; the AAB was rebuilt with it.
  - `privacy.html` published (commit `50a9006`). The rest of v1.0.100 is not committed.
  - Owner created the reviewer account and recorded the declaration video (public Drive link).
  - Known limit: two different Shorts from the same channel in one session count once.
  - Open: Play Console declarations, reviewer login check, AAB upload.
  - Removed automatic tapping of YouTube "Skip ad" (undisclosed, on by default, against Play ad-interference rules). Do not bring it back.
  - Privacy policy now discloses AdMob banner ads. 76 unit tests pass; the AAB was rebuilt afterwards but not run on a phone.
  - Fixed Sign out and Delete account freezing: `clearCredentialStateAsync` (androidx.credentials 1.3.0) ignores its executor and calls back on a binder thread, so `signOut` now returns to the UI thread. Not yet retested on a phone.
  - Sign out now asks for confirmation.
  - Delete account removes `users/{uid}` and writes `deletedAccounts/{uid}` with only the created and deleted dates (no name or email); it is rolled back if the account deletion fails.
  - Firestore rules deployed to `drive-project-469709`. The live rules had been missing the `users` section, so premium status had never been saved to accounts before.
  - Delete account also deletes the links of phones this one guards; a guarded phone must unlink first, so deletion cannot bypass the guardian PIN.
  - A guarded phone can now unlink when its link is already gone (it used to fail forever because the guardian could not be told).
  - `users/{uid}` is read-only for clients: `syncEntitlementsToAccount` is removed. Premium comes from Google Play, device promo keys, or an owner grant made in the Firebase console. The matching rules are live.
  - Consequence: a purchase does not follow the Clawse account to a phone with a different Google Play account. That would need server-side purchase verification.
