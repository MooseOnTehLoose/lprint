Westinghouse WHTP203e notes
===========================

This fork of [LPrint](https://github.com/michaelrsweet/lprint) adds one
change to the ZPL driver so it works with the Westinghouse WHTP203e 4x6
thermal label printer and similar ZPL-compatible printers with little RAM.
The WHTP203e appears to share hardware and firmware with the Arkscan 2054A
(both report command set `CEZD`).


The problem
-----------

Stock LPrint (and the CUPS `rastertolabel` Zebra driver it descends from)
sends each page by downloading it to printer RAM with `~DGR:LPRINT.GRF`,
then printing it with `^XGR:`. A full 4x6 label at 203 dpi is about
124 KB, but the WHTP203e reports only 128 KB of RAM (`R:`). The result is
garbled output (two labels overlapping on one sheet) and printer hangs that
need a power cycle.


The change
----------

`lprint-zpl.c` now embeds each page in the label format with
`^FO0,0^GFA,...` using LPrint's existing ASCII compression, so nothing is
stored on the printer. A typical shipping label is about 27 KB on the wire.
This is standard ZPL II and should also work on genuine Zebra printers.

A second change makes LPrint accept `print-color-mode=color` and print such
jobs in grayscale. Chrome requests color even for black-and-white printers,
and stock LPrint rejects that during CUPS's Validate-Job check, so CUPS
cancels the job without printing anything.


Installing
----------

    sudo apt install libpappl-dev libcups2-dev    # Debian/Ubuntu build deps
    sudo scripts/install-whtp203e.sh socket://PRINTER-IP:9100

The script builds LPrint, installs it to `/usr/local`, enables the
`lprint` systemd service, and adds the printer as `WHTP203e` with the
`zpl_4inch-203dpi-dt` driver. It then prints the `lpadmin` command for a
driverless CUPS queue, so ordinary applications can print to it.

Labels print rotated 180 degrees compared to some other drivers, because
LPrint uses `^POI` for all ZPL printers. Each label still lands on its own
sheet.


Printer quirks
--------------

Seen with firmware `V1.036`:

- **Do not calibrate over the network.** Sending `~JC` makes the printer
  drop off the network for about 40 seconds, and with an SD card inserted
  it may never come back. Calibrate with the feed button or the printer's
  own web page instead.
- **Leave large SD cards out.** A 4 GB card was detected but made the
  printer hang.
- **USB did not work** on the tested unit: data was accepted but ignored
  (no status replies, nothing printed), while the same commands worked over
  Ethernet port 9100.
- After a hang or power cycle the printer may lose its place on the label
  roll. If labels print across a gap, recalibrate (see above).
- The printer ignores LPrint's `~HQES` status query, which is harmless.
