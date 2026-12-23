#!/bin/bash
# Run as root inside a verified copy of server/, on the dedicated private host.
# Arguments: code revision, the server tailnet IPv4, comma-separated client IPv4s.
set -euo pipefail
umask 077
revision=${1:?}
bind=${2:?}
clients=${3:?}
[[ $EUID = 0 && $revision =~ ^[0-9a-f]{12,40}$ ]]
[[ "$bind" == "$(tailscale ip -4)" ]]
python3 -B - "$bind" "$clients" <<'PY'
from ipaddress import ip_address, ip_network
from sys import argv
pool = ip_network("100.64.0.0/10")
admitted = argv[2].split(",")
if not 1 <= len(admitted) <= 4 or any(ip_address(ip) not in pool for ip in [argv[1], *admitted]):
    raise SystemExit("Private endpoint and client list required")
PY

root=/opt/arpet-pose
conf=/etc/arpet-pose
unit=/etc/systemd/system/arpet-pose.service
for folder in "$root" "$conf" "$unit" "$unit.d"; do
    [[ ! -L "$folder" ]]
    if [[ -e "$folder" && ! -f "$conf/installed-by-arpet" ]]; then
        echo 'Path already occupied' >&2
        exit 1
    fi
done
if [[ ! -f "$conf/installed-by-arpet" && -n $(ss -H -ltn 'sport = :17443') ]]; then
    echo 'Port already occupied' >&2
    exit 1
fi
install -d -m 755 "$root" "$root/versions" "$unit.d"
install -d -m 700 "$conf"
touch "$conf/installed-by-arpet"
target="$root/versions/$revision"
if [[ ! -e "$target" ]]; then
    install -d -m 755 "$target"
    install -m 644 service.py refine.py arpet-pose.service "$target/"
fi
for file in service.py refine.py arpet-pose.service; do
    cmp "$file" "$target/$file"
done
if [[ ! -e "$conf/service.key" && ! -e "$conf/service.crt" ]]; then
    openssl req -new -x509 -nodes -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 \
        -days 730 -subj '/CN=AR Pet' -addext "subjectAltName=IP:$bind" \
        -addext "extendedKeyUsage=serverAuth" -keyout "$conf/service.key" -out "$conf/service.crt"
fi
openssl x509 -in "$conf/service.crt" -noout -checkend 604800 >/dev/null
openssl x509 -in "$conf/service.crt" -noout -checkip "$bind" | grep -q 'does match'
printf 'ARPET_BIND=%s\nARPET_CLIENTS=%s\n' "$bind" "$clients" > "$conf/endpoint.conf"
printf '[Service]\nIPAddressDeny=any\nIPAddressAllow=%s\n' "${clients//,/ }" > "$unit.d/private.conf"
install -m 644 "$target/arpet-pose.service" "$unit"
ln -sfn "$target" "$root/next"
mv -Tf "$root/next" "$root/active"
systemctl daemon-reload
systemctl enable --no-reload arpet-pose.service
systemctl restart arpet-pose.service
systemctl is-active --quiet arpet-pose.service
echo 'AR Pet started'
