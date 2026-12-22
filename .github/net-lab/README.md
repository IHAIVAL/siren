# net-lab: real music servers to check Settings > 네트워크 폴더 against

`sudo ./up.sh <dir>` makes a small music folder (Korean and Japanese names, tags in old encodings, covers, `.lrc` files, a
folder of 5,000 songs) and serves it, read-only for Siren, from real server software on this machine only:

| port | server | how |
|---|---|---|
| 4445 | Samba | SMB 2/3, share `music` |
| 8443 | Apache mod_dav | WebDAV over TLS (its own self-signed certificate); `/dav/` Basic, `/digest/` Digest |
| 8444 | nginx dav + dav-ext | WebDAV over TLS |
| 8445 | WsgiDAV | WebDAV over TLS |
| 2121 | vsftpd | plain FTP, no MLSD |
| 2122 | vsftpd | FTPS only (explicit), data connections must reuse the TLS session |
| 2123 | ProFTPD | FTPS or plain, MLSD, session reuse asked for |
| 2124 | Pure-FTPd | FTPS or plain, one listing at a time |
| 2125 / 2126 | pyftpdlib | plain, no UTF-8: names in CP949 / Shift_JIS |
| 990 | vsftpd | implicit FTPS |

Account `siren` / `siren-pass` (made up for this folder). `./down.sh <dir>` stops only what `up.sh` started.
The checks: `LC_ALL=C.UTF-8 NET_LAB=<dir> ./gradlew :next:testDebugUnitTest --tests '*NetLab*'` (left out when `NET_LAB` is not set;
`NET_LAB_ONLY=vsftpd` for some of the servers; the UTF-8 locale is for the test's own reading of the Korean file names).

`.github/workflows/net-lab.yml` runs the shrunk app itself against these servers on an emulator (`device.sh`, the app's side is
`ci/CiNet.kt`): Android's own tag reader and player, jumps in a song, a server that goes away while a song plays.
