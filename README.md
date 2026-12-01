# Cell-ID Grabber

**Open-source Android cell tower logger.** Reads the cell towers your phone sees (MCC, MNC, LAC/TAC, Cell ID, eNodeB, PCI, ARFCN, signal) across **2G, 3G, 4G LTE and 5G NR**, on **both SIMs**, and tags every reading with **time and GPS**. Exports a CSV log with a **SHA-256 hash** so the file can be shown to be unchanged later.

Originally built for the **Namakkal Cyber Cell** (Tamil Nadu Police) for on-ground cell site verification: standing at a location and recording which towers actually serve it, to compare against operator CDR / tower-dump records.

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
| **Fresh data** | Asks the modem for a new scan every 5 seconds (no stale cache) |

## Screenshots

| Main screen | Tower list | Saved |
|---|---|---|
| <img src="demo/Home-Screen.jpeg" width="220"> | <img src="demo/Tower-List-Screen.jpeg" width="220"> | <img src="demo/Save-Conformation.jpeg" width="220"> |

*(Screenshots are from v1; v2 adds the SIM, RAT, eNB and dBm columns.)*

## Install

Download the latest APK from **[Releases](https://github.com/Akash-2176/Cell-Id-Grabber/releases)** and install it (allow "install unknown apps" when asked).

Requires **Android 10 (API 29) or newer**.

## Use

1. Tap **Start** and allow *Phone* and *Precise location*.
2. Keep the app open. The screen stays on while logging. Logging stops if you leave the app, because Android blocks background cell scans.
3. Tap **Export CSV**. The file path and its SHA-256 appear on screen.

To check a file later: `sha256sum -c cells_XXXXXXXX.csv.sha256`

## CSV columns

`timestamp_iso, timestamp_ms, sim_slot, carrier, rat, serving, mcc, mnc, lac_tac, cell_id, enodeb_id, sector, pci_psc_bsic, arfcn, dbm, lat, lon, location_accuracy_m`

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

## Contributing

Issues and pull requests are welcome. Please describe the phone model and Android version when reporting missing cells.

## License

MIT. See [LICENSE](LICENSE.txt).

## Contact

**Akash MG** · akashthewarrior2176@gmail.com · [GitHub](https://github.com/Akash-2176)
