"""WSGI authentication boundary for a SearXNG service on public hosting."""
import hmac
import logging
import os


class ServiceAuth:
    def __init__(self, application, key):
        if len(key) < 32:
            raise RuntimeError("A service key of at least 32 characters is required")
        self.application = application
        self.key = key.encode()

    def __call__(self, environ, start_response):
        path = environ.get("PATH_INFO", "")
        if path == "/healthz":
            start_response("200 OK", [("Content-Type", "application/json")])
            return [b'{"status":"up"}']
        supplied = environ.get("HTTP_X_MUNDI_SERVICE_KEY", "").encode()
        if path != "/search" or not hmac.compare_digest(self.key, supplied):
            logging.getLogger("mundi.search").warning("Search access refused for path %s", path)
            start_response("401 Unauthorized", [("Content-Type", "application/json")])
            return [b'{"error":"Unauthorized"}']
        def observed_start(status, headers, exc_info=None):
            logging.getLogger("mundi.search").warning("Authenticated search response: %s", status)
            return start_response(status, headers, exc_info) if exc_info else start_response(status, headers)
        return self.application(environ, observed_start)


def create_app():
    from searx.webapp import app as search_app
    return ServiceAuth(search_app, os.environ.get("MUNDI_SERVICE_KEY", ""))
