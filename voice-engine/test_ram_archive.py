import http.client
import threading
import unittest
from ram_archive import CacheServer, MAX_BYTES

class RamArchiveTests(unittest.TestCase):
    def setUp(self):
        self.key = "a" * 32
        self.server = CacheServer(("127.0.0.1", 0), self.key)
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        self.world = "/v1/" + "b" * 64

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join()

    def request(self, method, path, body=None, key=None):
        c = http.client.HTTPConnection("127.0.0.1", self.server.server_port, timeout=2)
        try:
            c.request(method, path, body=body, headers={"Authorization": "Bearer " + (key or self.key)})
            r = c.getresponse()
            return r.status, r.read()
        finally:
            c.close()

    def test_reconnection_keeps_complete_first_clip(self):
        clip = b"\x01\x02" * 3200
        self.assertEqual(201, self.request("PUT", self.world + "/0", clip)[0])
        self.assertEqual(204, self.request("PUT", self.world + "/0", b"\x03\x04" * 3200)[0])
        self.assertEqual((200, clip), self.request("GET", self.world + "/0"))
        self.assertEqual((200, b"100000"), self.request("GET", self.world))
        self.assertEqual(204, self.request("DELETE", self.world)[0])
        self.assertEqual(404, self.request("GET", self.world + "/0")[0])

    def test_auth_and_bounds(self):
        self.assertEqual(403, self.request("GET", self.world, key="wrong")[0])
        self.assertEqual(404, self.request("GET", self.world + "/6")[0])
        self.assertEqual(400, self.request("PUT", self.world + "/1", b"x")[0])
        self.assertEqual(400, self.request("PUT", self.world + "/1", b"x" * (MAX_BYTES + 2))[0])

if __name__ == "__main__":
    unittest.main()
