#!/usr/bin/env bash
# Starts the real servers of README.md on this machine. Root (Samba and the FTP servers want it). ./up.sh <dir>
set -euo pipefail
LAB=$(realpath -m "${1:?a folder}"); HERE=$(cd "$(dirname "$0")" && pwd); BIG=${BIG:-5000}
mkdir -p "$LAB"/{run,log,cert,conf,deb}; M=$LAB/music
export DEBIAN_FRONTEND=noninteractive
if ! command -v smbd >/dev/null || ! command -v apache2 >/dev/null || ! command -v pure-ftpd >/dev/null || ! command -v nginx >/dev/null || ! command -v ffmpeg >/dev/null; then
  apt-get update -qq
  apt-get install -y -qq --no-install-recommends samba apache2 nginx pure-ftpd ffmpeg >"$LAB/log/apt.log" 2>&1
fi
# (the FTP servers' packages exclude each other: unpacked, not installed)
if [ ! -x "$LAB/deb/usr/sbin/vsftpd" ]; then
  (cd "$LAB/deb" && chmod 777 . && apt-get download -qq vsftpd proftpd-core proftpd-mod-crypto libnginx-mod-http-dav-ext 2>/dev/null && for d in *.deb; do dpkg -x "$d" .; done)
fi
# (ProFTPD's own libraries, which unpacking does not bring)
if ldd "$LAB/deb/usr/sbin/proftpd" | grep -q 'not found'; then
  apt-get install -y -qq --no-install-recommends libmemcached11t64 libmemcachedutil2t64 libhiredis1.1.0 libpcre2-posix3 >>"$LAB/log/apt.log" 2>&1
fi
[ -x "$LAB/py/bin/python" ] || { python3 -m venv "$LAB/py" && "$LAB/py/bin/pip" -q install wsgidav==4.3.3 cheroot pyftpdlib==2.0.1 pyopenssl; }
[ -d "$M/Flat" ] || python3 "$HERE/music.py" "$M" "$BIG"
id siren >/dev/null 2>&1 || useradd -M -d "$M" -s /bin/bash siren
echo 'siren:siren-pass' | chpasswd
chmod 755 "$LAB" "$M"; chmod -R a+rX "$M"
C=$LAB/cert
[ -f "$C/key.pem" ] || openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -subj "/CN=nas.lab" -addext "subjectAltName=DNS:nas.lab" -keyout "$C/key.pem" -out "$C/cert.pem" 2>/dev/null
cat "$C/key.pem" "$C/cert.pem" > "$C/both.pem"; chmod 600 "$C"/*.pem
start() { local n=$1; shift; setsid "$@" >"$LAB/log/$n.log" 2>&1 </dev/null & echo $! > "$LAB/run/$n.pid"; }

# Samba
cat > "$LAB/conf/smb.conf" <<X
[global]
  server role = standalone server
  smb ports = 4445
  bind interfaces only = yes
  interfaces = lo
  private dir = $LAB/run/samba
  lock directory = $LAB/run/samba
  state directory = $LAB/run/samba
  cache directory = $LAB/run/samba
  pid directory = $LAB/run/samba
  ncalrpc dir = $LAB/run/samba/ncalrpc
  log file = $LAB/log/samba.%m
  disable netbios = yes
  server min protocol = SMB2_02
  load printers = no
  passdb backend = tdbsam:$LAB/run/samba/passdb.tdb
[music]
  path = $M
  read only = yes
[sealed]
  path = $M
  read only = yes
  smb encrypt = required
X
mkdir -p "$LAB/run/samba/ncalrpc"
printf 'siren-pass\nsiren-pass\n' | smbpasswd -c "$LAB/conf/smb.conf" -s -a siren >/dev/null
start smbd smbd -F --no-process-group -s "$LAB/conf/smb.conf"

# Apache
printf 'siren:%s\n' "$(openssl passwd -apr1 siren-pass)" > "$LAB/conf/basic"
printf 'siren:lab:%s\n' "$(printf 'siren:lab:siren-pass' | md5sum | cut -d' ' -f1)" > "$LAB/conf/digest"
AM=/usr/lib/apache2/modules
cat > "$LAB/conf/apache.conf" <<X
ServerRoot $LAB/run
ServerName nas.lab
PidFile $LAB/run/apache.real.pid
ErrorLog $LAB/log/apache.err
Listen 127.0.0.1:8443
User www-data
Group www-data
$(for m in mpm_event authn_core authn_file authz_core authz_user auth_basic auth_digest dav dav_fs setenvif ssl socache_shmcb alias dir mime; do [ -f $AM/mod_$m.so ] && echo "LoadModule ${m}_module $AM/mod_$m.so"; done)
TypesConfig /etc/mime.types
DAVLockDB $LAB/run/davlock
DavDepthInfinity off
SSLEngine on
SSLCertificateFile $C/cert.pem
SSLCertificateKeyFile $C/key.pem
Alias /dav $M
Alias /digest $M
Alias /plain $M
DirectorySlash Off
<Directory $M>
  Options FollowSymLinks
  AllowOverride None
  Require all denied
</Directory>
<Location /dav>
  Dav On
  AuthType Basic
  AuthName lab
  AuthUserFile $LAB/conf/basic
  Require valid-user
</Location>
<Location /digest>
  Dav On
  AuthType Digest
  AuthName lab
  AuthUserFile $LAB/conf/digest
  Require valid-user
</Location>
<Location /plain>
  Require all granted
</Location>
Redirect 302 /away https://localhost:8444/
Redirect 301 /moved https://nas.lab:8443/dav
X
chmod 644 "$LAB/conf/basic" "$LAB/conf/digest"
start apache /usr/sbin/apache2 -f "$LAB/conf/apache.conf" -DFOREGROUND

# nginx
cat > "$LAB/conf/nginx.conf" <<X
load_module $LAB/deb/usr/lib/nginx/modules/ngx_http_dav_ext_module.so;
daemon off;
pid $LAB/run/nginx.real.pid;
error_log $LAB/log/nginx.err;
events {}
http {
  access_log off;
  server {
    listen 127.0.0.1:8444 ssl;
    ssl_certificate $C/cert.pem;
    ssl_certificate_key $C/key.pem;
    root $M;
    location / {
      dav_ext_methods PROPFIND OPTIONS;
      auth_basic lab;
      auth_basic_user_file $LAB/conf/basic;
    }
  }
}
X
start nginx nginx -c "$LAB/conf/nginx.conf"

# WsgiDAV
cat > "$LAB/conf/wsgidav.yaml" <<X
host: 127.0.0.1
port: 8445
ssl_certificate: $C/cert.pem
ssl_private_key: $C/key.pem
ssl_adapter: builtin
provider_mapping:
  /: {root: $M, readonly: true}
http_authenticator: {domain_controller: null, accept_basic: true, accept_digest: false, default_to_digest: false}
simple_dc: {user_mapping: {"*": {siren: {password: siren-pass}}}}
logging: {enable: true}
X
start wsgidav "$LAB/py/bin/wsgidav" -c "$LAB/conf/wsgidav.yaml"

# vsftpd: plain, FTPS with session reuse, implicit FTPS
mkdir -p "$LAB/run/empty"
cat > /etc/pam.d/siren-lab <<X
auth required pam_unix.so
account required pam_unix.so
X
vs() { cat > "$LAB/conf/$1" <<X
listen=YES
listen_address=127.0.0.1
listen_port=$2
background=NO
anonymous_enable=NO
local_enable=YES
write_enable=NO
chroot_local_user=YES
allow_writeable_chroot=YES
local_root=$M
pam_service_name=siren-lab
secure_chroot_dir=$LAB/run/empty
seccomp_sandbox=NO
pasv_min_port=$3
pasv_max_port=$(($3 + 90))
utf8_filesystem=YES
rsa_cert_file=$C/cert.pem
rsa_private_key_file=$C/key.pem
$4
X
chmod 600 "$LAB/conf/$1"; start "$1" "$LAB/deb/usr/sbin/vsftpd" "$LAB/conf/$1"; }
vs vsftpd-plain 2121 30000 "ssl_enable=NO"
vs vsftpd-tls 2122 30100 $'ssl_enable=YES\nforce_local_logins_ssl=YES\nforce_local_data_ssl=YES\nrequire_ssl_reuse=YES\nssl_ciphers=HIGH'
vs vsftpd-implicit 990 30200 $'ssl_enable=YES\nimplicit_ssl=YES\nforce_local_logins_ssl=YES\nforce_local_data_ssl=YES\nrequire_ssl_reuse=YES\nssl_ciphers=HIGH'

# ProFTPD
PM=$LAB/deb/usr/lib/proftpd
# (1.3.9 has listing and file transfer as modules of their own; 1.3.8 has them built in)
PL=""; for m in ls xfer; do [ -e "$PM/mod_$m.so" ] && PL="$PL"$'\n'"LoadModule mod_$m.c"; done
cat > "$LAB/conf/proftpd.conf" <<X
ServerType standalone
ServerName lab
ModulePath $PM$PL
LoadModule mod_tls.c
Port 2123
DefaultAddress 127.0.0.1
User nobody
Group nogroup
PidFile $LAB/run/proftpd.real.pid
ScoreboardFile $LAB/run/proftpd.score
DefaultRoot $M
RequireValidShell off
AuthOrder mod_auth_unix.c
PassivePorts 30300 30390
UseIPv6 off
UseReverseDNS off
TLSEngine on
TLSLog $LAB/log/proftpd.tls.log
TLSRequired off
TLSRSACertificateFile $C/cert.pem
TLSRSACertificateKeyFile $C/key.pem
TLSProtocol TLSv1.2 TLSv1.3
X
start proftpd "$LAB/deb/usr/sbin/proftpd" -n -c "$LAB/conf/proftpd.conf"

# Pure-FTPd (its certificate has a fixed place)
mkdir -p /etc/ssl/private; cp "$C/both.pem" "$LAB/cert/pure.pem"
start pureftpd /usr/sbin/pure-ftpd -S 127.0.0.1,2124 -l unix -A -E -p 30400:30490 -Y 1 -2 "$LAB/cert/pure.pem" -u 100 -g "$LAB/run/pure.real.pid"

# old FTP servers without UTF-8
start old-cp949 "$LAB/py/bin/python" "$HERE/oldftp.py" "$M" 2125 cp949
start old-sjis "$LAB/py/bin/python" "$HERE/oldftp.py" "$M" 2126 cp932

for p in 4445 8443 8444 8445 2121 2122 2123 2124 2125 2126 990; do
  for i in $(seq 1 40); do (exec 3<>/dev/tcp/127.0.0.1/$p) 2>/dev/null && { echo "up $p"; break; }; [ "$i" = 40 ] && echo "NOT UP $p"; sleep 0.25; done
done
