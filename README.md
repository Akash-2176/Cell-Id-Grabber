# Cell-ID Grabber · by [EzuraArc](https://www.ezuraarc.com)

**See every mobile tower around you, and keep a log you can prove.**

Cell-ID Grabber is a free, open-source Android app that reads the cell towers your phone can see on **2G, 3G, 4G LTE and 5G NR**, on **both SIMs**. It tags every reading with **time and location** and exports a CSV with a **SHA-256 hash**, so anyone can check later that the file wasn't changed.

It was first built for police cyber-crime field work in Tamil Nadu: standing at a place and recording which towers actually serve it, to compare with operator CDR / tower-dump records. Telecom field engineers, RF hobbyists and anyone checking coverage use it too.

No ads. No tracking. No internet permission: nothing leaves the phone unless you share it.

<p align="center">
  <img src="demo/2-live-5g.jpg" width="230" alt="Live 5G serving cell and nearby cells">
  <img src="demo/3-export-share.jpg" width="230" alt="Export with SHA-256 and share">
  <img src="demo/1-start.jpg" width="230" alt="Start screen">
</p>

---

## Why people use it

- **Know exactly which tower you're on.** One clear card shows the serving cell: network type, signal strength, band and full identity.
- **See the towers around you too.** Nearby cells are listed by signal strength.
- **Logs that hold up.** Every reading has a timestamp, location, accuracy and location source, and every export comes with a SHA-256 hash.
- **Works with India's networks.** Band names in plain words: B3 1800, B5 850, B40 2300, n28 700, n78 3500.
- **One tap to share.** Send the log straight to WhatsApp, email or Drive.

## What it reads

| | |
|---|---|
| **Network types** | 2G GSM, 3G WCDMA, 4G LTE, 5G NR (standalone and NSA) |
| **Dual SIM** | Every active SIM is scanned and labelled by slot |
| **Serving vs nearby** | The cell the phone is registered on is shown separately |
| **Cell identity** | MCC-MNC, LAC/TAC, Cell ID (CID / ECI / NCI), LTE eNodeB + sector, PCI/PSC/BSIC, ARFCN |
| **Signal** | dBm with a colour-coded Excellent → Very weak rating |
| **Exact codes** | MCC/MNC kept as text, so `05` and `005` stay different when matching operator records |
| **Location** | Lat/lon, accuracy, source (GPS / fused / network) and fix age |
| **Fresh data** | Asks the modem for a new scan every 5 seconds instead of using cached values |

## Field-tested

Tested in Tamil Nadu in December 2026 on a **realme RMX5085 (Android 17)** with a **Jio** SIM.

- **5G standalone.** The serving cell was on n28 (700 MHz), with nearby cells on n28 and n78 (3500 MHz), all with full 36-bit NR cell IDs.
- **Handover.** In an earlier session it caught a live switch from 4G LTE (B3 / B5) to 5G NR.
- **Volume.** About 100 readings logged per minute, exported and shared in one tap.

A real log looks like this (coordinates removed):

```csv
timestamp_iso,sim_slot,carrier,rat,serving,mcc,mnc,lac_tac,cell_id,pci_psc_bsic,arfcn,band,dbm,location_accuracy_m,location_provider,location_age_s
2026-12-01T19:13:45.524+05:30,1,Jio,NR,true,405,869,83,4508811282,247,156510,n28 · 700 MHz,-98,20.0,network,4
2026-12-01T19:13:45.524+05:30,1,Jio,NR,false,405,869,83,4423417872,428,156510,n28 · 700 MHz,-110,20.0,network,4
2026-12-01T19:13:45.524+05:30,1,Jio,NR,false,405,869,83,4423417856,428,634080,n78 · 3500 MHz,-113,20.0,network,4
```

## Install

Download the latest APK from **[Releases](https://github.com/Akash-2176/Cell-Id-Grabber/releases)** and open it on your phone. Allow "install unknown apps" when asked.

Needs **Android 10 or newer**.

## How to use

1. Tap **Start** and allow *Phone* and *Precise location*. Turn on Location so readings get a position.
2. Keep the app open. The screen stays on while logging. Logging pauses if you leave the app, because Android blocks background cell scans.
3. Tap the serving-cell card to copy its identity.
4. Tap **Export**, then **Share**. The CSV and its `.sha256` file are also saved in `Documents/CellIdGrabber/`.

To check a file later: `sha256sum -c cells_XXXXXXXX.csv.sha256`

## CSV columns

`timestamp_iso, timestamp_ms, sim_slot, carrier, rat, serving, mcc, mnc, lac_tac, cell_id, enodeb_id, sector, pci_psc_bsic, arfcn, band, dbm, lat, lon, location_accuracy_m, location_provider, location_age_s`

The lines at the top starting with `#` record the app version, device model, Android version and export time.

## Permissions

| Permission | Why |
|---|---|
| `READ_PHONE_STATE` | List the active SIMs |
| `ACCESS_FINE_LOCATION` | Android requires it to read cell info; also used to tag readings |
| `ACCESS_COARSE_LOCATION` | Requested together with fine location |

No internet, background location or storage permission. Exports go through Android's MediaStore.

## Limits

- What you see depends on the phone's modem. Some phones hide nearby cell IDs or 5G details (nearby cells then show PCI only).
- It records what **this phone** sees at **this place and time**. It helps in the field; it does not replace operator records or a calibrated RF survey.
- A **network** location can be off by tens of metres. Check `location_provider` and `location_accuracy_m` before relying on a position.

---

## Need something like this for your team?

Cell-ID Grabber is built and maintained by **[EzuraArc](https://www.ezuraarc.com)**, a product studio in Tamil Nadu. *Where dreams are crafted to reality.*

We build custom mobile apps, field tools, dashboards and web platforms. For a tool like this one, that could mean:

- checking the towers in a CDR or tower dump on the spot and producing a signed PDF report
- syncing readings from a whole team to one central map and dashboard
- a white-label version with your department's or company's branding

<p align="center"><img src="demo/4-about-ezuraarc.jpg" width="230" alt="About EzuraArc screen in the app"></p>

📧 **hello@ezuraarc.com** · 📱 **+91 95002 64291** (call / WhatsApp) · 🌐 **[ezuraarc.com](https://www.ezuraarc.com)**

---

## Build from source

```bash
git clone https://github.com/Akash-2176/Cell-Id-Grabber.git
cd Cell-Id-Grabber
./gradlew testDebugUnitTest assembleDebug
```

Written in Kotlin with only the Android SDK and AndroidX/Material. No third-party libraries.

Pushing a tag like `v2.1.0` builds the APK on GitHub Actions and attaches it to a release. For a signed release APK, add these repository secrets: `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. Without them, the release gets the debug APK.

## Contributing

Issues and pull requests are welcome. When reporting missing cells, please include the phone model, Android version and operator.

## License

MIT. See [LICENSE](LICENSE.txt).

**EzuraArc** · hello@ezuraarc.com · +91 95002 64291 · [ezuraarc.com](https://www.ezuraarc.com) · Maintainer: Akash MG ([@Akash-2176](https://github.com/Akash-2176))
