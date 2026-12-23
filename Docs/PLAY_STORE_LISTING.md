# Google Play Store Listing & Submission Guide
**App Name:** Clawse  
**Package ID:** `com.clawse.app`  
**Version:** 1.0.0 (Version Code: 1)  

---

## 1. Store Metadata

### Title (max 30 characters)
`ClawBack: Kitty Screen Curtain`

### Short Description (max 80 characters)
`Claw back your focus on Reels & Shorts with a cute, gradual kitty screen curtain!`

### Full Description (up to 4,000 characters)
```text
Tired of losing hours to endless scrolling on Instagram Reels and YouTube Shorts? 🐾

ClawBack: Kitty Screen Curtain is the gentle, playful, yet firmly effective digital wellbeing companion that helps you claw back your focus and screen time. Instead of jarring locks or frustrating timers, ClawBack introduces a cute kitty that slowly drops down a screen curtain as you scroll!

🐾 HOW IT WORKS
1. Choose Your Daily Limit: Pick how many Reels or Shorts you want to allow yourself each day (e.g., 10, 20, 50, or custom).
2. Browse Mindfully: As you scroll through Instagram Reels or YouTube Shorts, ClawBack accurately measures your scroll distance (1 screen height = 1 Reel).
3. The Curtain Descends: The more you scroll, the further your cute kitty curtain lowers from the top of your screen, progressively covering your view.
4. Take a Break: Once you reach 100% of your limit, the screen is covered-signaling it's time to put your phone down and get back to your life!
5. Daily Midnight Reset: Your counter resets automatically every night at midnight so you start fresh each morning.

✨ KEY FEATURES
• Accurate Scroll Distance Tracking: Specifically monitors vertical scroll depth in Instagram Reels and YouTube Shorts without false triggers when reading DMs, reading comments, or watching long YouTube videos.
• Multiple Kitty Themes: Choose between Ginger Cat 🐱, Midnight Black Tuxedo 🐈‍⬛, Calico, and Siamese!
• Guardian / Parental PIN Lock: Perfect for parents, friends, or accountability partners. Lock your limit settings and prevent unauthorized disabling or uninstallation without the PIN.
• 100% Private & Offline: ClawBack runs completely on your device. Zero internet requests, zero tracking, zero data collection.

🔒 ACCESSIBILITY SERVICE API DISCLOSURE
Clawse uses Android's AccessibilityService API to:
• Count short videos from scrolls and screen content in video apps, and the browser address bar.
• Apply your app and game limits by noticing which app is open.
• Match the curtain colour with a momentary screenshot that is never saved.
• Read Settings and uninstall screens, and press Back or Home, if Clawse is being removed.
• Offer to pause if Google Pay shows a safety block.
Screen content is checked on your phone and never uploaded. If you link a Guardian, they receive your reel count, limit, device name, last activity and protection alerts.

Claw back your focus and time today with ClawBack: Kitty Screen Curtain! 🐾
```

---

## 2. Google Play Console Form Answers

### Category & Tags
- **App Category:** Productivity / Health & Fitness / Digital Wellbeing
- **Tags:** Screen Time, Digital Wellbeing, Focus, App Blocker, Parental Controls, Habit Tracker

### Target Audience & Content Rating
- **Target Age:** 13 and up (or All Ages if certified)
- **Content Rating:** Everyone (no violence, no sexual content, no user-generated content, no tracking)
- **Contains Ads:** No
- **In-App Purchases:** No

---

## 3. Accessibility Service Declaration Form

Use the text in `PLAY_STORE_UPLOAD_GUIDE.md`, section 6.

---

## 4. Privacy Policy URL
Host `PRIVACY_POLICY.html` on GitHub Pages or paste the raw GitHub link:
- GitHub Pages: `https://raxblackwood.github.io/kitty-scroller/PRIVACY_POLICY.html` (after enabling Pages in repo settings)
- Raw File: `https://raw.githubusercontent.com/raxblackwood/kitty-scroller/main/PRIVACY_POLICY.md`

---

## 5. Artifacts Checklist

| Asset | Location in Repo | Specifications |
|---|---|---|
| **Production App Bundle** | `dist/ClawBack-v1.0.0-release.aab` | Signed AAB (Upload to Play Console Release track) |
| **Shareable Test APK** | `dist/ClawBack-v1.0.0-release.apk` | Signed APK (Direct installation / Sideloading) |
| **App Icon** | `play_store_assets/icon_512.png` | 512 x 512 PNG, 32-bit color with alpha |
| **Feature Graphic** | `play_store_assets/feature_graphic_1024x500.png` | 1024 x 500 PNG with ClawBack branding |
| **Privacy Policy** | `PRIVACY_POLICY.md` & `PRIVACY_POLICY.html` | Compliant with Google Accessibility Disclosures |
| **Keystore File** | `keystore/release.jks` | Keystore credentials in `keystore/KEYSTORE_INFO.txt` |
