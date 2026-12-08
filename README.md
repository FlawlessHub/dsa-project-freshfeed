# FreshFeed

This repository contains two independent Java Swing versions of FreshFeed. Open the app folder you want to run in IntelliJ, or use PowerShell with JDK 25 on PATH. Both apps use `FreshFeedApp` as their main class.

## Offline catalog

From `FreshFeed`, run `.\build.ps1 run`. The app starts with its fictional sample catalog. Search titles and transcripts, jump to matching timed captions, and compare full-scan and inverted-index search. Each profile has its own watch history and recommendations.

The real catalog and its captions are excluded from version control. The full catalog checks require an authorized local copy. See the [offline setup and checks](FreshFeed/README.md).

## Live YouTube search

From `freshfeed-youtube`, run `.\build.ps1 run`. The app retrieves YouTube candidates on request and compares local rankings of the loaded videos. It also offers profile-specific watch history and FreshFeed Picks.

For live requests, enable YouTube Data API v3 in your Google Cloud project and restrict your API key to that API. In Windows, open **Edit environment variables for your account**, add a user variable named `YOUTUBE_API_KEY` with your key as its value, then restart IntelliJ or PowerShell. Keep the value out of source files and shared run configurations. The fixture checks run without a key. See the [YouTube setup and checks](freshfeed-youtube/README.md).
