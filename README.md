# Dev Timer

An Android (Jetpack Compose) darkroom timer for black-and-white and CineStill CS41 color development.

## Features

- Development chart for common black-and-white films and developers, usable offline
- Temperature (°C or °F), push/pull and rotary agitation adjustments
- CS41 four-stage sequence with a roll counter
- Timers that keep running across tab switches and rotation, with an alarm when they finish
- Optional Gemini lookup using your own API key (set in the app's settings)

## Editing the chart

All black-and-white times are in `app/src/main/resources/dev_chart.csv`, one row per film, developer and dilution:

    film,developer,dilution,minutes,temperature_c,source_url

- `minutes` is decimal (9.75 is 9:45).
- `dilution` is `Stock`, a ratio such as `1:1`, or an HC-110 letter.
- Leave `source_url` empty if there is no datasheet for the row.
- Do not use commas inside a field.

Run the unit tests after editing.

## How times are adjusted

- Temperature: `time × exp(-0.0815 × (°C - 20))`
- Push/pull: `time × 1.33^stops`
- Rotary agitation: `time × 0.85`

Times for combinations that are not in the chart are estimates. Check them against the manufacturer's datasheet.

## Build and test

Open the folder in Android Studio and run the `app` configuration (compile SDK 37, Java 17, Android 7.0 or later).

    ./gradlew testDebugUnitTest
