# Cell-ID Grabber · by [EzuraArc](https://www.ezuraarc.com)

**Open-source Android cell tower logger.** Reads the cell towers your phone sees (MCC, MNC, LAC/TAC, Cell ID, eNodeB, PCI, ARFCN, signal) across **2G, 3G, 4G LTE and 5G NR**, on **both SIMs**, and tags every reading with **time and GPS**. Exports a CSV log with a **SHA-256 hash** so the file can be shown to be unchanged later.

Originally built for police cyber-crime field work in Tamil Nadu: standing at a location and recording which towers actually serve it, to compare against operator CDR / tower-dump records. Also handy for telecom field engineers, RF hobbyists and anyone checking coverage.

No ads, no tracking, no network access. Nothing leaves the phone unless you share the export.

---

## What it does

| | |
|---|---|
| **All network types** | GSM, WCDMA, LTE, 5G NR (standalone and NSA anchor) |
| **Dual SIM** | Scans every active SIM separately and labels each row with its slot |
| **Serving vs neighbour** | ★ marks the cell the phone is actually registered on |
| **LTE eNodeB + sector** | Splits the 28-bit ECI into eNB ID and sector |
| **Exact codes** | MCC/MNC kept as text, so `05` and `005` stay different |
| **Time + location** | Every reading has an ISO timestamp, GPS lat/lon and accuracy |
| **Evidence-friendly export** | CSV + `.sha256` file in `Documents/CellIdGrabber/` |
| **Band names** | Shows India's bands in plain words (B3 · 1800 MHz, n78 · 3500 MHz) |
| **Signal at a glance** | dBm, a colour-coded bar and Excellent → Very weak rating |
| **Honest location** | Shows whether the fix is GPS or network, its accuracy and how old it is |
| **Share in one tap** | Send the CSV straight to WhatsApp, email or Drive |
| **Fresh data** | Asks the modem for a new scan every 5 seconds (no stale cache) |

## Screenshots

| Main screen | Tower list | Saved |
|---|---|---|
| <img src="demo/Home-Screen.jpeg" width="220"> | <img src="demo/Tower-List-Screen.jpeg" width="220"> | <img src="demo/Save-Conformation.jpeg" width="220"> |

*(v1 screenshots; v2.1 has a new dark EzuraArc design with a serving-cell card and a nearby-cells list.)*

## Install

Download the latest APK from **[Releases](https://github.com/Akash-2176/Cell-Id-Grabber/releases)** and install it (allow "install unknown apps" when asked).

Requires **Android 10 (API 29) or newer**.

## Use

1. Tap **Start** and allow *Phone* and *Precise location*. Turn on Location for position tags.
2. Keep the app open. The screen stays on while logging. Logging pauses if you leave the app, because Android blocks background cell scans.
3. Tap the serving-cell card to copy its identity (MCC-MNC, TAC, Cell ID, eNB, PCI).
4. Tap **Export**, then **Share** to send the CSV. The file and its `.sha256` are also saved in `Documents/CellIdGrabber/`.

To check a file later: `sha256sum -c cells_XXXXXXXX.csv.sha256`

## CSV columns

`timestamp_iso, timestamp_ms, sim_slot, carrier, rat, serving, mcc, mnc, lac_tac, cell_id, enodeb_id, sector, pci_psc_bsic, arfcn, band, dbm, lat, lon, location_accuracy_m, location_provider, location_age_s`

`location_provider` and `location_age_s` tell you whether a position is a live GPS fix or an older network estimate.

Lines starting with `#` at the top record the app version, device model, Android version and export time.

## Permissions

| Permission | Why |
|---|---|
| `READ_PHONE_STATE` | List active SIMs |
| `ACCESS_FINE_LOCATION` | Android requires it to read cell info; also used for GPS tags |
| `ACCESS_COARSE_LOCATION` | Requested together with fine location |

No internet permission, no background location, no storage permission (export uses MediaStore).

## Limits

- What you see depends on the phone's modem. Some devices hide neighbour cell IDs or 5G NR details.
- This shows what **this phone** sees at **this place and time**. It is a field aid, not a substitute for operator records or a calibrated RF survey.

## Build

```bash
git clone https://github.com/Akash-2176/Cell-Id-Grabber.git
cd Cell-Id-Grabber
./gradlew testDebugUnitTest assembleDebug
```

Kotlin, Android SDK only (TelephonyManager, SubscriptionManager, LocationManager, MediaStore). No third-party libraries.

Pushing a tag like `v2.0.0` builds the APK on GitHub Actions and attaches it to a release. For a signed release APK, add these repository secrets: `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. Without them the release gets the debug APK.

## Need something like this for your team?

Cell-ID Grabber is built and maintained by **[EzuraArc](https://www.ezuraarc.com)**, a product studio in Tamil Nadu.

We build custom field apps, data tools and web platforms: for example a version that checks CDR/tower-dump towers on the spot, produces signed PDF reports, or syncs readings to a central dashboard for a whole team.

📧 **hello@ezuraarc.com** · 📱 **+91 95002 64291** (call / WhatsApp) · 🌐 **[ezuraarc.com](https://www.ezuraarc.com)**

## Contributing

Issues and pull requests are welcome. Please describe the phone model and Android version when reporting missing cells.

## License

MIT. See [LICENSE](LICENSE.txt).

## Contact

**EzuraArc** · hello@ezuraarc.com · +91 95002 64291 · [ezuraarc.com](https://www.ezuraarc.com)

Maintainer: Akash MG ([@Akash-2176](https://github.com/Akash-2176))
