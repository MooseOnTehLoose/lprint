Label Print for Android
=======================

Prints from an Android phone straight to a ZPL or TSPL label printer over the
network, such as the Phomemo D530 Pro (TSPL, 300 dpi) or the Westinghouse
WHTP203e (ZPL, 203 dpi). It needs no computer: the phone sends the same
commands as this fork of LPrint to the printer's port 9100.

- **Print from any app**: the printer appears in Android's Print dialog as
  "Label printer". This is a standard Android print service.
- **Share a PDF or image** to *Label Print* to print it as labels, one
  label per PDF page.
- White margins are trimmed and landscape pages turned, so a shipping label
  on a letter-size PDF fills the 4x6 label. Both can be turned off.
- Label sizes from 4x6 down to 2x1 in, at 203 or 300 dpi, with adjustable
  darkness.

| Printer model setting | Language | Resolution |
|-----------------------|----------|------------|
| Phomemo D530 Pro (default) | TSPL | 300 dpi |
| Westinghouse WHTP203e | ZPL | 203 dpi |
| Other ZPL / TSPL printer | ZPL or TSPL | 203 or 300 dpi |

Requires Android 11 or later. The phone must be on the same network as the
printer.


Installing
----------

1. Build the APK (see below), or use `app/build/outputs/apk/debug/app-debug.apk`.
2. Copy it to the phone and open it, allowing installs from that source when
   asked. Or, with USB debugging on: `adb install app/build/outputs/apk/debug/app-debug.apk`
3. Open **Label Print**, choose the printer model, enter the printer's IP
   address or host name (port 9100) and tap **Check printer**. The app sends
   ZPL's `~HI` identification query: a ZPL printer answers with its model,
   firmware and resolution, and a TSPL printer answers `Cmd error:~HI`
   (nothing is printed). If the answer doesn't fit the chosen model, the app
   switches to one that does. A TSPL printer doesn't report its resolution,
   so check that the model's dpi is right.
4. Tap **Turn on the print service** and switch on *Label Print*. (An
   update from version 1.0 keeps the service switched on.)
5. Tap **Print a test label** to check that the label lines up and the
   darkness is right.


Building
--------

You need a JDK (17 or later) and the Android SDK (platform 36).

    echo "sdk.dir=$HOME/Android/Sdk" > local.properties
    ./gradlew assembleDebug        # APK in app/build/outputs/apk/debug/
    ./gradlew testDebugUnitTest    # encoder, dither and detection tests


How it works
------------

| File | What it does |
|------|--------------|
| `zpl/ZplEncoder.kt` | A port of `lprint-zpl.c`: job and label commands, `^GFA` with ZPL ASCII compression |
| `tspl/TsplEncoder.kt` | A port of `lprint-tspl.c`: `SIZE`, `DIRECTION`, `GAP`, `DENSITY`, `CLS`, an uncompressed `BITMAP`, `PRINT 1,1` |
| `raster/Dither.kt` | A port of LPrint's dither (`lprint-common.c`) with PAPPL's clustered-dot matrix and gamma 1.2 at 300 dpi |
| `PrinterModel.kt` | The printer models: language and resolution |
| `LabelRenderer.kt` | Renders PDF pages (`PdfRenderer`) and images to label size: trim, rotate, fit |
| `PrinterClient.kt` | Raw TCP to port 9100, and language detection with `~HI` |
| `LabelPrintService.kt` | The Android print service |
| `MainActivity.kt` | Settings, test label, and printing shared files |

`LPrintCompatibilityTest` checks the ZPL encoder against real output from
this fork's LPrint (`src/test/resources/lprint-sample-label.zpl`). The app's
bytes are identical, except for LPrint's `~HQES` status queries, which the
WHTP203e ignores. `TsplEncoderTest` checks the TSPL encoder against the
bytes `lprint-tspl.c` produces with the settings LPrint uses for the D530 Pro
(`tspl_300dpi`, gap labels, darkness 50 %, which is `DENSITY 8`).

`DitherTest` checks the dither against what LPrint's own
`lprintDitherLine()` produced for a test image at gamma 1.0 and 1.2
(`src/test/resources/dither-*`), so grays print dot for dot as LPrint
prints them.

Print speed is saved per printer model and sent as LPrint does (`SPEED n`
after `DENSITY` for TSPL, `^PRn,n,n` after `^MTD` for ZPL). The D530 Pro
defaults to 2 in/s: at its own default speed it leaves white flecks in
grays, and 2 in/s clears them without the heavy blacks of extra darkness.
Other models leave the speed to the printer, like LPrint's default.

Darkness is a percentage, as in LPrint: 50 % is ZPL `~SD15` and TSPL
`DENSITY 8`. Upside-down printing is saved separately for each language,
because LPrint prints ZPL upside down (`^POI`) and TSPL the right way up
(`DIRECTION 0,0`).

For ZPL the app sends the same setup commands as LPrint: `^MMT` (tear-off), `~SD`
darkness, `^POI` (printed upside down, which you can turn off), `^MTD`
(direct thermal) and `^MNM`. Note that LPrint sends `^MNM` (black-mark
sensing) for gap labels, and the app copies it because that is what is known
to work on the WHTP203e. The usual gap-sensing command would be `^MNY`.
