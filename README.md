# Meter Mate

An Android app that keeps an eye on your electricity bill as the month goes on.

- **Snap the meter** and Gemini reads the kWh, or type the reading in. Readings that go backwards or jump are flagged.
- **Set up from your bill:** snap your latest BESCOM bill to fill in the starting reading, rate per unit, charges and your Gruha Jyothi free units.
- **See where the bill is heading:** units so far, the projection for the cycle, a bill estimate, the units a day that keep the bill free, and a usage chart.
- **Warnings and nudges:** a notification when you're heading past your free units or past 200, and a nudge when you haven't snapped the meter for 3 days.
- **Your own look:** pick a palette, light or dark, and festival touches in Setup.

Everything stays on the phone. The only thing sent anywhere is a meter or bill photo, to Gemini with your own API key, when you ask it to read one.

The bill estimate is a guide: within your free units it's ₹0; between your free units and 200 you pay for the extra units plus other charges; above 200 the whole bill is payable.

## Build

GitHub Actions builds a debug APK on every push to `main` and publishes it as a release (`metermate-debug.apk`). `debug.keystore` is the same debug key the app was first built with, so new builds install over it.
