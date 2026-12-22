"""Public web page reader. It runs only when an operator enables it and the user approves the URL."""
import http.client
import ipaddress
import socket
import ssl
from html.parser import HTMLParser
from urllib.parse import urlsplit

LIMIT = 2 * 1024 * 1024


class Reader(HTMLParser):
    def __init__(self):
        super().__init__()
        self.parts, self.hidden = [], 0

    def handle_starttag(self, tag, attrs):
        self.hidden += tag in ("script", "style", "noscript")

    def handle_endtag(self, tag):
        if tag in ("script", "style", "noscript") and self.hidden:
            self.hidden -= 1

    def handle_data(self, data):
        if not self.hidden and data.strip():
            self.parts.append(" ".join(data.split()))


def public_address(host, port):
    found = {i[4][0] for i in socket.getaddrinfo(host, port, type=socket.SOCK_STREAM)}
    if not found or any(not ipaddress.ip_address(a).is_global for a in found):
        raise ValueError("Only public web addresses are allowed")
    return sorted(found)[0]


def fetch(url, resolve=public_address):
    parts = urlsplit(url)
    if parts.scheme not in ("http", "https") or not parts.hostname or parts.username:
        raise ValueError("Enter a plain http or https address")
    port = parts.port or (443 if parts.scheme == "https" else 80)
    # Connect to the address that was checked, so DNS cannot change in between.
    raw = socket.create_connection((resolve(parts.hostname, port), port), timeout=20)
    try:
        if parts.scheme == "https":
            raw = ssl.create_default_context().wrap_socket(raw, server_hostname=parts.hostname)
        link = http.client.HTTPConnection(parts.hostname, port, timeout=20)
        link.sock = raw
        link.request("GET", (parts.path or "/") + ("?" + parts.query if parts.query else ""),
                     headers={"User-Agent": "Mozilla/5.0 (compatible; page-reader)", "Accept": "text/html,text/plain"})
        reply = link.getresponse()
        if 300 <= reply.status < 400:
            return "Redirects to " + str(reply.getheader("Location")) + ". Request that address separately."
        if reply.status != 200:
            raise ValueError(f"The site answered {reply.status}")
        kind = reply.getheader("Content-Type", "")
        if not kind.startswith("text/"):
            raise ValueError("Not a text page")
        body = reply.read(LIMIT).decode("utf-8", "replace")
    finally:
        raw.close()
    if "html" not in kind:
        return body
    reader = Reader()
    reader.feed(body)
    return "\n".join(reader.parts)
