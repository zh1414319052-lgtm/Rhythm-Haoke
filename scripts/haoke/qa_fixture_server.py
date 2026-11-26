"""Local-only Subsonic download fixture. No real account, catalog or credentials required."""
import json
import socket
import threading
from collections import Counter
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlparse, parse_qs

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / 'app/src/androidTest/assets/haoke'
counts = Counter()
lock = threading.Lock()

class Fixture(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def log_message(self, *_):
        pass  # Never log an Authorization header or credential-bearing URL.
    def do_GET(self):
        path = urlparse(self.path)
        if path.path.endswith(('download.view', 'stream.view')):
            ident = parse_qs(path.query).get('id', [''])[0]
            with lock:
                counts[ident] += 1
                attempt = counts[ident]
            payload = (ASSETS / ('light.mp3' if 'mp3' in ident else 'calm.flac')).read_bytes()
            self.send_response(200)
            self.send_header('Content-Type', 'audio/mpeg' if 'mp3' in ident else 'audio/flac')
            self.send_header('Content-Length', str(len(payload)))
            self.end_headers()
            if ident.startswith('retry-') and attempt == 1 or ident.startswith('broken-'):
                self.wfile.write(payload[:128])
                self.wfile.flush()
                self.close_connection = True
                self.connection.shutdown(socket.SHUT_WR)
            else:
                self.wfile.write(payload)
        elif path.path.endswith('getCoverArt.view'):
            self.send_response(404)
            self.send_header('Content-Length', '0')
            self.end_headers()
        else:
            payload = json.dumps({'subsonic-response': {'status':'ok','version':'1.16.1','type':'qa-fixture','serverVersion':'1'}}).encode()
            self.send_response(200)
            self.send_header('Content-Type','application/json')
            self.send_header('Content-Length',str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)

if __name__ == '__main__':
    print('Local QA fixture listening on 127.0.0.1:19894',flush=True)
    ThreadingHTTPServer(('127.0.0.1',19894),Fixture).serve_forever()
