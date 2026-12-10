"""WTY optional local RAM cache for complete, identified recordings only.
No audio files, transcript, offsets, fragment API, network discovery or background installation.
Exit the visible process to drop the cache. Requires Python standard library only.
"""
import hmac
import os
import re
from http.server import HTTPServer, BaseHTTPRequestHandler

SLOTS = 6
MAX_WORLDS = 4
MAX_BYTES = 192000
MIN_BYTES = 6400
PATH = re.compile(r"/v1/([0-9a-f]{64})(?:/([0-5]))?")

class CacheServer(HTTPServer):
    def __init__(self, address, key):
        self.key = "Bearer " + key
        self.worlds = {}
        super().__init__(address, Handler)

    def get_request(self):
        connection, address = super().get_request()
        connection.settimeout(1.0)
        return connection, address

class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def reply(self, status, body=b""):
        self.send_response(status)
        self.send_header("Content-Type", "application/octet-stream")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Connection", "close")
        self.end_headers()
        if body:
            self.wfile.write(body)
        self.close_connection = True

    def target(self):
        if not hmac.compare_digest(self.headers.get("Authorization", "").encode("utf-8"),
                                   self.server.key.encode("ascii")):
            self.reply(403)
            return None
        match = PATH.fullmatch(self.path)
        if not match:
            self.reply(404)
            return None
        world, slot = match.groups()
        return world, None if slot is None else int(slot)

    def do_GET(self):
        target = self.target()
        if target is None:
            return
        world, slot = target
        clips = self.server.worlds.get(world, {})
        if slot is None:
            self.reply(200, bytes(49 if i in clips else 48 for i in range(SLOTS)))
        elif slot in clips:
            self.reply(200, clips[slot])
        else:
            self.reply(404)

    def do_PUT(self):
        target = self.target()
        if target is None:
            return
        world, slot = target
        try:
            length = int(self.headers.get("Content-Length", "-1"))
        except ValueError:
            length = -1
        if slot is None or length < MIN_BYTES or length > MAX_BYTES or length % 2:
            self.reply(400)
            return
        if world not in self.server.worlds and len(self.server.worlds) >= MAX_WORLDS:
            self.reply(409)
            return
        body = self.rfile.read(length)
        if len(body) != length:
            self.reply(400)
            return
        clips = self.server.worlds.setdefault(world, {})
        # Preserve the first accepted whole recording for each category.
        # Do not optimize selection or combine parts of recordings.
        if slot in clips:
            self.reply(204)
            return
        clips[slot] = body
        self.reply(201)

    def do_DELETE(self):
        target = self.target()
        if target is None:
            return
        world, slot = target
        if slot is not None:
            self.reply(400)
            return
        self.server.worlds.pop(world, None)
        self.reply(204)

def main():
    key = os.environ.get("WTY_RAM_KEY", "")
    if not re.fullmatch(r"[a-fA-F0-9]{32,64}", key):
        raise SystemExit("Set WTY_RAM_KEY to a random session key before starting.")
    with CacheServer(("127.0.0.1", 37651), key) as server:
        print("WTY RAM cache active (local only). Ctrl+C to clear all audio and exit.", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
        finally:
            server.worlds.clear()

if __name__ == "__main__":
    main()
