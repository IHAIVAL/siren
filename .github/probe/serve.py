import http.server, ssl, sys, time
T0 = time.time()
SONG = """<!DOCTYPE html><meta charset="utf-8"><title>song</title><a href="/second" target="_blank">a new window</a><input type="file"><div id="words"></div><div id="to-app"></div><script>
fetch('/s1'); document.cookie = 'mark=1; Secure; Max-Age=86400'; localStorage.setItem('mark', 'mark'); fetch('/s2');
let bridge = [];
if (window.ipc) bridge.push('ipc');
try { chrome.webview.postMessage('mark'); bridge.push('postMessage'); } catch (e) { bridge.push('pm:' + e.message) }
fetch('/s3');
HOST
fetch('/s4');
document.getElementById('to-app').textContent = bridge.join(' ') || 'none';
setTimeout(() => { document.getElementById('words').innerHTML = 'words'; fetch('/ready'); }, 400);
</script>"""
class H(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        print('%.3f %s' % (time.time() - T0, self.path), flush=True)
        host = "" if 'nohost' in self.path else "try { if (chrome.webview.hostObjects.sync.x) bridge.push('objects'); } catch (e) { bridge.push('ho:' + e.message) }"
        body = SONG.replace('HOST', host).encode() if self.path.startswith('/song') else b''
        self.send_response(200); self.send_header('Content-Type', 'text/html; charset=utf-8'); self.send_header('Content-Length', str(len(body))); self.end_headers(); self.wfile.write(body)
    def log_message(self, *a): pass
s = http.server.ThreadingHTTPServer(('127.0.0.1', 8443), H)
c = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); c.load_cert_chain(sys.argv[1], sys.argv[2])
s.socket = c.wrap_socket(s.socket, server_side=True)
s.serve_forever()
