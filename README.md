# Strøm+ for Android

[![CI](https://github.com/majidkabir/strom-plus-android/actions/workflows/ci.yml/badge.svg)](https://github.com/majidkabir/strom-plus-android/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-green.svg)](LICENSE)

The Android version of [Strøm+](https://github.com/majidkabir/strom-plus): when electricity is cheapest in Denmark,
and what your own use costs. The same app as on iPhone: the price clock, a plan for your machines and car,
your usage from Eloverblik, tips from your own use, and whether a home battery or solar panels would pay,
worked out on your own months and the sun that really shone on your home. If you run Home Assistant or evcc,
Strøm+ works with them on your own Wi-Fi: evcc gets your charging plan and your exact price, Home Assistant starts
appliances at the cheapest minute and gives today's use from your meter reader.

No account, no ads, no tracking. Your data stays on your phone.

![Strøm+ on Android](store/en-GB/phone/1-now.png)

## How it is built

- `core/`: the app's logic in plain Kotlin (prices, usage analysis, battery and solar models), tested for the
  same numbers as the iOS app.
- `app/`: Jetpack Compose with Material 3 and Navigation 3, a Glance home-screen widget, WorkManager,
  DataStore, Ktor, and the Android Keystore for the Eloverblik token.
- `tesla/`: the iOS app's Go package for Tesla's Fleet API, built for Android with gomobile.
- `store/`: the Google Play listing (texts, feature graphic, screenshots).

Everything builds in GitHub Actions: CI builds the app, runs the tests and draws every screen
(on the `screenshots` branch). `Smart home check` runs the Home Assistant and evcc features against a real
evcc (demo mode and its own `evcc tariff` with Strøm+'s price formula) and a fresh Home Assistant in Docker.
`Release` builds the signed bundle for Google Play.

Prices: Energi Data Service (Energinet, CC BY 4.0). Usage and tariffs: DataHub through Eloverblik.
Weather: Open-Meteo (CC BY 4.0). Map: © OpenStreetMap contributors.
