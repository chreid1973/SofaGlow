# SofaGlow

A configurable ambient screensaver for Android TV, Google TV and compatible Fire OS devices.

## v0.3.0 (experimental)

Clock and weather customization, nine widget positions, Cinema Mode with rotating TMDB movie/series artwork, optional logos and metadata, dimming and crossfade. Firestick testing confirmed through v0.2.1; v0.3.0 is untested.

## Install

Download the APK from Releases or the build artifact from Actions. Sideload, open SofaGlow, preview and choose it as the system screensaver using your device settings or launcher manager.

## Cinema setup

Obtain your own TMDB API read access token or v3 API key at https://www.themoviedb.org/settings/api. Enter it in Cinema settings, choose your content and set Display > Background to Cinema. Credentials are stored in private app preferences, not sent to SofaGlow servers. Weather uses Open-Meteo.

This product uses the TMDB API but is not endorsed or certified by TMDB.

## Signing

CI uses a debug key unless the repository owner configures all four Actions secrets: SOFAGLOW_KEYSTORE_B64 (base64 of a private JKS), SOFAGLOW_STORE_PASSWORD, SOFAGLOW_KEY_ALIAS and SOFAGLOW_KEY_PASSWORD. Keep the private key backed up outside the repository. Switching signing keys requires uninstalling prior builds. Never commit the key.

## Roadmap

Personal catalogs, trailers, mobile configuration and device compatibility testing.
