import unittest
from service_auth import ServiceAuth


class AuthTests(unittest.TestCase):
    def test_health_and_access_control(self):
        seen = []
        statuses = []
        key = "test-service-key-01234567890123456"
        app = ServiceAuth(lambda env, start: seen.append(env) or [b"result"], key)
        start = lambda status, headers: statuses.append(status)
        app({"PATH_INFO": "/healthz"}, start)
        self.assertEqual(statuses[-1], "200 OK")
        for supplied in ("", "wrong"):
            app({"PATH_INFO": "/search", "HTTP_X_MUNDI_SERVICE_KEY": supplied}, start)
            self.assertEqual(statuses[-1], "401 Unauthorized")
        self.assertEqual(seen, [])
        result = app({"PATH_INFO": "/search", "HTTP_X_MUNDI_SERVICE_KEY": key}, start)
        self.assertEqual(result, [b"result"])
        with self.assertRaises(RuntimeError):
            ServiceAuth(None, "")


if __name__ == "__main__":
    unittest.main()
