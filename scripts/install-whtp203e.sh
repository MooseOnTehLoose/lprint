#!/bin/sh
#
# Build and install this LPrint fork as a system service, then add a
# Westinghouse WHTP203e (or other small-RAM ZPL printer) to it.
#
# Usage: sudo scripts/install-whtp203e.sh DEVICE-URI
#
#   DEVICE-URI  the printer's device URI, e.g. socket://PRINTER-IP:9100
#               (or set $WHTP203E_DEVICE)
#
# Environment:
#   WHTP203E_NAME    LPrint printer name (default WHTP203e)
#   WHTP203E_DRIVER  LPrint driver (default zpl_4inch-203dpi-dt)
#   PREFIX           install prefix (default /usr/local)
#
# The build runs as the user who invoked sudo, so the source tree does not
# end up owned by root.  See scripts/WHTP203E.md for printer notes.

set -eu

DEVICE="${1:-${WHTP203E_DEVICE:-}}"
if [ -z "$DEVICE" ]; then
    echo "Usage: sudo $0 DEVICE-URI   (e.g. socket://PRINTER-IP:9100)" >&2
    exit 1
fi

if [ "$(id -u)" != 0 ]; then
    echo "Run this with sudo: sudo $0 $*" >&2
    exit 1
fi

SRC="$(cd "$(dirname "$0")/.." && pwd)"
PRINTER="${WHTP203E_NAME:-WHTP203e}"
DRIVER="${WHTP203E_DRIVER:-zpl_4inch-203dpi-dt}"
PREFIX="${PREFIX:-/usr/local}"
LPRINT="$PREFIX/bin/lprint"

# Run build steps as the invoking user when possible...
as_user() {
    if [ -n "${SUDO_USER:-}" ] && [ "$SUDO_USER" != root ]; then
        sudo -u "$SUDO_USER" "$@"
    else
        "$@"
    fi
}

echo "==> Building LPrint in $SRC"
cd "$SRC"
if [ ! -f Makefile ] || ! grep -q "^prefix[[:space:]]*=[[:space:]]*$PREFIX\$" Makefile; then
    as_user ./configure --prefix="$PREFIX"
fi
as_user make -j"$(nproc 2>/dev/null || echo 2)"

echo "==> Installing to $PREFIX"
make install

if command -v systemctl >/dev/null 2>&1; then
    echo "==> Enabling lprint.service"
    systemctl daemon-reload
    systemctl enable lprint.service
    systemctl restart lprint.service
else
    echo "systemd not found; start '$LPRINT server' yourself, then re-run." >&2
    exit 1
fi

# Wait for the server...
i=0
until "$LPRINT" printers >/dev/null 2>&1; do
    i=$((i + 1))
    if [ $i -gt 20 ]; then
        echo "LPrint server did not start; see: journalctl -u lprint" >&2
        exit 1
    fi
    sleep 1
done

if "$LPRINT" printers | grep -qx "$PRINTER"; then
    echo "==> Printer $PRINTER already exists; updating device and driver"
    "$LPRINT" modify -d "$PRINTER" -v "$DEVICE" -m "$DRIVER"
else
    echo "==> Adding printer $PRINTER ($DEVICE, $DRIVER)"
    "$LPRINT" add -d "$PRINTER" -v "$DEVICE" -m "$DRIVER"
fi
"$LPRINT" default -d "$PRINTER"

cat <<EOF

Done.  LPrint is serving $PRINTER at ipp://localhost:8000/ipp/print/$PRINTER
Web interface: http://localhost:8000

To print from CUPS applications, add a driverless queue (no sudo needed if
you are in the lpadmin group):

  lpadmin -p ${PRINTER}_LPrint -E -v ipp://localhost:8000/ipp/print/$PRINTER -m everywhere
  lpadmin -p ${PRINTER}_LPrint -o print-scaling-default=fit
EOF
