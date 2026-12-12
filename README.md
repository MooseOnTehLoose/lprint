About this fork: Westinghouse WHTP203e support
==============================================

This is a fork of [LPrint](https://github.com/michaelrsweet/lprint) with
fixes for the **Westinghouse WHTP203e** 4x6 thermal label printer, and
likely other ZPL-compatible printers with little memory. It seems to share
hardware and firmware with the Arkscan 2054A (both report command set
`CEZD`). Everything below the next heading is the upstream LPrint README.

To print from an Android phone without a computer, see
[android/README.md](android/README.md).


Why this fork exists
--------------------

CUPS is deprecating classic printer drivers (PPD files and filters) in favor
of Printer Applications such as LPrint. LPrint is the recommended
replacement for Zebra ZPL printers, but stock LPrint does not work reliably
with the WHTP203e:

- **Labels overflow the printer's memory.** The ZPL driver uploads each label
  to printer RAM (`~DGR:`) and then prints it (`^XGR:`). A 4x6 label at
  203 dpi is about 124 KB, and the WHTP203e has 128 KB of RAM. The result is
  garbled output (two labels overlapping on one sheet) and printer hangs.
  This fork sends each label inline with `^GFA` instead, so nothing is stored
  on the printer. A typical shipping label is about 27 KB.
- **Jobs from Chrome are rejected.** Chrome asks for color even on
  black-and-white printers, LPrint refuses the job, and CUPS silently
  cancels it. This fork accepts color jobs and prints them in grayscale.

The changes are in `lprint-zpl.c`, `lprint.c` and `lprint-common.c`, based
on the LPrint v1.4.0 release.


Installing the WHTP203e driver
------------------------------

These steps are for Debian and Ubuntu with CUPS and systemd. The printer
must be on your network (USB did not work on the tested printer).

1. Install the build dependencies:

       sudo apt install build-essential libpappl-dev libcups2-dev

2. Clone this branch. The fork's default branch is upstream's, so pass `-b`:

       git clone -b whtp203e-inline-gfa https://github.com/MooseOnTehLoose/lprint.git
       cd lprint

3. Build, install and add the printer, using your printer's IP address:

       sudo scripts/install-whtp203e.sh socket://PRINTER-IP:9100

   This installs LPrint to `/usr/local`, enables the `lprint` systemd
   service, and adds the printer to LPrint as `WHTP203e`.

4. Add a CUPS queue so ordinary applications can print to it:

       lpadmin -p WHTP203e_LPrint -E -v ipp://localhost:8000/ipp/print/WHTP203e -m everywhere
       lpadmin -p WHTP203e_LPrint -o print-scaling-default=fit

   The second command scales every job to fit the label. If you are not in
   the `lpadmin` group, run both with `sudo`.

5. Print a test page from any application to `WHTP203e_LPrint`. LPrint's
   web interface is at <http://localhost:8000>.

If `cups-browsed` also creates `WHTP203e` or `WHTP203e@...` queues
automatically, you can hide them by adding this line to
`/etc/cups/cups-browsed.conf` and restarting `cups-browsed`:

    BrowseFilter NOT name ^WHTP203e

Labels print rotated 180 degrees compared to some other drivers, because
LPrint uses `^POI` for all ZPL printers. Each label still prints on its own
sheet.


Printer tips
------------

- **Do not calibrate over the network.** The printer drops off the network
  for about 40 seconds, or hangs. Use the feed button or the printer's own
  web page instead.
- **Leave large SD cards out.** A 4 GB card made the printer hang.
- After a hang, power cycle the printer, then recalibrate if labels print
  across the gaps.

More detail is in [scripts/WHTP203E.md](scripts/WHTP203E.md). These changes
are not part of upstream LPrint, so please do not report problems with them
on the upstream issue tracker.

---


LPrint - A Label Printer Application
====================================

> **Note:** Current master branch has several known issues and is *not* suitable
> for packaging!  Please do not package Git snapshots and wait for a proper
> release...

LPrint implements printing for a variety of common label and receipt printers
connected via network or USB.  Features include:

- A single executable handles spooling, status, and server functionality.
- Multiple printer support.
- Each printer implements an IPP Everywhere™ print service and is compatible
  with the driverless printing support in Android™, Chrome OS™, iOS®, Linux®,
  macOS®, and Windows® 10/11 clients.
- Each printer can support options such as label modes, tear-off offsets,
  media tracking, media offset, print darkness, resolution, roll selection,
  and speed.
- Each printer can directly print "raw", Apple/PWG Raster, and/or PNG files.
- Each printer automatically recovers from out-of-media, power loss, and
  disconnected/bad cable issues.

For more information, see the file "DOCUMENTATION.md", the man pages in the
"man" directory, and/or the LPrint project page at
<https://www.msweet.org/lprint>.

> Note: Please use the Github issue tracker to report issues or request
> features/improvements in LPrint:
>
> <https://github.com/michaelrsweet/lprint/issues>


Requirements
------------

LPrint depends on:

- A POSIX-compliant "make" program (both GNU and BSD make are known to work),
- A C99 compiler (both Clang and GCC are known to work),
- [PAPPL](https://www.msweet.org/pappl) 1.2 or later.
- [CUPS](https://openprinting.github.io/cups) 2.4 or later or
  [libcups](https://github.com/OpenPrinting/libcups) 3.0 or later.


Supported Printers
------------------

The following printers are currently supported:

- DYMO LabelWriter printers
- ESC/POS receipt printers such as the EPSON TM-series
- Seiko Instruments SLP printers
- TSPL/TSPL2 printers such as the Rollo X1038
- Zebra/Eltron EPL2 printers
- Zebra ZPL printers

Additional drivers for Brother PT/QL, and Zebra CPCL printers can be enabled
using the `--enable-experimental` configure option, however they are untested
and/or not fully functional.  Other label and receipt printers will be added as
time and access to printers permits.


Standards
---------

Through PAPPL, LPrint implements PWG 5100.14-2020: IPP Everywhere™ v1.1 and the
IPP Label Printing Extensions v1.0 for each printer, and has a partial
implementation of PWG 5100.22-2025: IPP System Service v1.1 for managing the
print queues and default printer.


Legal Stuff
-----------

LPrint is Copyright © 2019-2026 by Michael R Sweet.

LPrint is licensed under the Apache License Version 2.0.  See the files
"LICENSE" and "NOTICE" for more information.

LPrint is based loosely on the "rastertolabel.c" code from CUPS.
