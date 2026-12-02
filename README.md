# SofaGlow

A configurable ambient screensaver for Android TV, Google TV and compatible Fire OS devices.

## v0.9.0 (experimental)

Clock and weather customization, nine widget positions, Cinema Mode with rotating TMDB movie/series artwork, optional logos and metadata, dimming and crossfade. Firestick testing confirmed through v0.2.1; v0.3.0 Cinema visually confirmed; v0.5.2 Firestick and personal catalog rendering confirmed; v0.9.0 is untested.

## Settings navigation

Use the left sidebar to choose General, Appearance, Clock, Weather, Connections or About. Selecting Cinema under Appearance > Background reveals Cinema and Catalogs immediately below Appearance. Switching backgrounds hides them without deleting their preferences. Right enters the settings panel; left or Back returns to categories. Each category remembers its focused row and scroll position during the session.

## Install

Download the APK from Releases or the build artifact from Actions. Sideload, open SofaGlow, preview and choose it as the system screensaver using your device settings or launcher manager.

## Cinema setup

Obtain your own TMDB API read access token or v3 API key at https://www.themoviedb.org/settings/api. Enter it under Connections, choose your content and set Appearance > Background to Cinema. Credentials are stored in private app preferences, not sent to SofaGlow servers. Weather uses Open-Meteo.

This product uses the TMDB API but is not endorsed or certified by TMDB.

## Personal catalogs

Add HTTPS Stremio-compatible manifest URLs (one per line) under Catalogs. Select TMDB, Personal catalogs or Mixed sources. Catalogs without required extras are loaded from their first page; movie and series entries are deduplicated. Catalog background and logo URLs are used directly, with optional TMDB enrichment for IMDb or tmdb IDs. Catalog URLs may contain private credentials; do not share them. Optional TMDB fallback is enabled by default. No streaming links are resolved.

## Mobile setup

Open Connections > Configure from phone, scan the QR code on a phone connected to the same trusted LAN, edit settings, and approve changes on the TV. The temporary HTTP session expires after ten minutes or when leaving the setup screen. Existing TMDB credentials and manifest URLs are not returned to the phone; blank fields preserve them. HTTP is not encrypted: do not use on public or untrusted networks. No cloud account or port forwarding is needed.

## Signing

CI uses a debug key unless the repository owner configures all four Actions secrets: SOFAGLOW_KEYSTORE_B64 (base64 of a private JKS), SOFAGLOW_STORE_PASSWORD, SOFAGLOW_KEY_ALIAS and SOFAGLOW_KEY_PASSWORD. Keep the private key backed up outside the repository. Switching signing keys requires uninstalling prior builds. Never commit the key.

## Roadmap

Personal catalogs, trailers, mobile configuration and device compatibility testing.

## Ratings

Cinema > Ratings & Metadata supports compact original text badges and optional personal MDBList API enrichment (Connections). Scores are cached for 24 hours; missing scores are omitted. Rotten Tomatoes display is off by default pending applicable permissions; no official third-party logo assets are bundled. Runtime, genre and certification availability depends on the response. Public distribution and data usage permissions must be reviewed before stable release.

## Discovery and filters

Cinema-only Discovery settings offer Popular, Trending, Top rated and Upcoming (movies only), year and minimum TMDB score filters, included/excluded genres and conservative family mode. Choose a classification region under Ratings & Metadata. Regional values come from TMDB and unknown values are omitted. Family mode requires an explicit region and rejects unknown classifications; it is not a parental-control guarantee. Catalog IDs may be selected manually (one per line, blank means all). Filters apply to fallback content too. A bounded search retries when no match is found. All preferences are also editable via phone setup.

## Visual effects

Optional weather glyphs and animations, slow backdrop zoom, local widget gradients and independent metadata size. Widgets sharing an anchor stack in clock, weather, movie order; oversized groups scale down. Phone settings use collapsible groups. Effects are off by default except the static weather icon. Different-anchor collisions are not automatically resolved. Device testing is pending.
