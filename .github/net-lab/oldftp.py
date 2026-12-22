#!/usr/bin/env python3
"""A plain FTP server that knows no UTF-8 and no MLSD, as old NAS boxes do: oldftp.py <music> <port> <encoding>."""
import sys
from pyftpdlib.authorizers import DummyAuthorizer
from pyftpdlib.handlers import FTPHandler, DTPHandler
from pyftpdlib.servers import FTPServer
root, port, enc = sys.argv[1], int(sys.argv[2]), sys.argv[3]
class Data(DTPHandler): pass
class H(FTPHandler):
    encoding = enc
    unicode_errors = "replace"
    dtp_handler = Data
    proto_cmds = {k: v for k, v in FTPHandler.proto_cmds.items() if k not in ("MLSD", "MLST", "FEAT", "OPTS")}
a = DummyAuthorizer(); a.add_user("siren", "siren-pass", root, perm="elr"); H.authorizer = a
FTPServer(("127.0.0.1", port), H).serve_forever()
