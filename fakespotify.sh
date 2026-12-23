#!/usr/bin/env bash
# Points the emulator, and nothing else, to the local stand-in for Spotify.
set -euo pipefail
hosts="open.spotify.com accounts.spotify.com clienttoken.spotify.com api-partner.spotify.com"
mkdir -p tls && cd tls
openssl req -x509 -newkey rsa:2048 -nodes -sha256 -days 30 -subj "/CN=Lanfy test CA" -keyout ca.key -out ca.pem \
  -addext "basicConstraints=critical,CA:TRUE" -addext "keyUsage=critical,keyCertSign,cRLSign" 2> /dev/null
openssl req -newkey rsa:2048 -nodes -subj "/CN=open.spotify.com" -keyout server.key -out server.csr 2> /dev/null
printf 'basicConstraints=CA:FALSE\nkeyUsage=digitalSignature,keyEncipherment\nextendedKeyUsage=serverAuth\nsubjectAltName=%s\n' \
  "$(for h in $hosts; do printf 'DNS:%s,' "$h"; done | sed 's/,$//')" > ext
openssl x509 -req -sha256 -days 30 -in server.csr -CA ca.pem -CAkey ca.key -CAcreateserial -extfile ext -out server.pem 2> /dev/null
hash=$(openssl x509 -subject_hash_old -noout -in ca.pem)
cd ..
adb push tls/ca.pem "/data/local/tmp/$hash.0" > /dev/null
{ echo "127.0.0.1 localhost"; for h in $hosts; do echo "127.0.0.1 $h"; done; } > tls/hosts
adb push tls/hosts /data/local/tmp/hosts > /dev/null
cat > tls/device.sh <<DEVICE
setenforce 0
chmod 644 /data/local/tmp/hosts
mount --bind /data/local/tmp/hosts /system/etc/hosts
certs=/apex/com.android.conscrypt/cacerts
[ -d \$certs ] || certs=/system/etc/security/cacerts
mkdir -p /data/local/tmp/cacerts
cp \$certs/* /data/local/tmp/cacerts/
cp /data/local/tmp/$hash.0 /data/local/tmp/cacerts/
chmod 755 /data/local/tmp/cacerts; chmod 644 /data/local/tmp/cacerts/*
chcon -R u:object_r:system_file:s0 /data/local/tmp/cacerts
mount --bind /data/local/tmp/cacerts /system/etc/security/cacerts
for pid in 1 \$(pidof zygote) \$(pidof zygote64) \$(pidof netd); do
  nsenter --mount=/proc/\$pid/ns/mnt -- mount --bind /data/local/tmp/cacerts \$certs
  nsenter --mount=/proc/\$pid/ns/mnt -- mount --bind /data/local/tmp/hosts /system/etc/hosts
done
ls -l \$certs/$hash.0; cat /system/etc/hosts
DEVICE
adb push tls/device.sh /data/local/tmp/device.sh > /dev/null
adb shell sh /data/local/tmp/device.sh
adb reverse tcp:443 tcp:8443
adb reverse --list
