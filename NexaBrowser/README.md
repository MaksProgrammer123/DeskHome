# Nexa Browser

Android browser prototype built with Kotlin, Jetpack Compose, Material 3 and Android WebView.

## Build
Requires JDK 17, Android SDK Platform 35, Build Tools 35.0.0 and Gradle 8.9.

```bash
cd NexaBrowser
gradle :app:assembleDebug
```

Debug APK:
`app/build/outputs/apk/debug/app-debug.apk`

## Implemented in this build
- First-run default search engine choice (Google, Bing, DuckDuckGo, Yahoo, Ecosia, Brave Search, Startpage, Qwant).
- Persistent selected search engine and dark theme.
- Real Android WebView with JavaScript, DOM storage, Safe Browsing, HTTPS-only mixed content policy and SSL error cancellation.
- Multiple browser tabs, tab switching and closing.
- Bookmarks and browsing history stored locally.
- DownloadManager integration.
- In-page share, desktop user-agent toggle and Android default-browser role request.
- Separate Android process and WebView data directory for private browsing.

## Not yet implemented
This is an initial build, not the complete specification. It does not yet include a custom search engine editor, translation provider, ad/tracker filter lists, password manager, biometric lock, tab groups, bookmark import/export, search autocomplete or full tablet-specific layouts. Incognito currently offers a separate process/data directory and cookie disabling; it is not anonymity from websites or networks.

## GitHub Actions
Pushing to branch `nexa-browser-build` runs the Android build and publishes `nexa-browser-debug-apk` as a workflow artifact.
