#!/usr/bin/env python3
"""Puts load on a throwaway Sammich stack. NEVER use it with real data.

It stores thousands of invented meals and products, and does not remove them. Afterwards delete the
stack with its volume. Requests with a wrong password also block logins from this computer for 15
minutes. Only localhost is accepted as address.

Usage: SAMMICH_TOKEN=... scripts/load-test.py [load] [flood] [logins] [slow]

  load    1200 tool calls from 20 clients in parallel, a third of them log_meal with 30 items (default)
  flood   20,000 requests without a credential on 200 connections
  logins  2,000 logins with a wrong password and a body of 64 KB on 200 connections
  slow    200 connections that send their body very slowly for 30 seconds

During the last three, a client with the token calls a tool every half second. Each call must
succeed within 5 seconds. The exit code is 1 if anything failed.

Environment:
  SAMMICH_TOKEN  token of the kind ASSISTANT, see scripts/create-token.sh
  SAMMICH_URL    default http://127.0.0.1:8080
"""

import http.client
import json
import os
import random
import socket
import sys
import threading
import time
import urllib.parse
import uuid
from collections import Counter
from datetime import datetime, timedelta, timezone

CLIENTS = 20
CALLS = 1200
ITEMS = 30
PRODUCTS = 20
# The meals are spread over this many days, so that a day has hundreds of entries and not thousands.
DAYS = 30

CONNECTIONS = 200
FLOOD_REQUESTS = 20_000
LOGINS = 2_000
BODY_BYTES = 65_536
SLOW_SECONDS = 30

PROBE_INTERVAL = 0.5
PROBE_LIMIT = 5.0
TIMEOUT = 60

HOSTS = ("localhost", "127.0.0.1", "::1")
MCP_HEADERS = {"Content-Type": "application/json", "Accept": "application/json, text/event-stream"}


def fail(message):
    sys.exit(message)


def read_address():
    url = urllib.parse.urlsplit(os.environ.get("SAMMICH_URL", "http://127.0.0.1:8080"))
    if url.scheme != "http" or url.hostname not in HOSTS or url.username or url.path not in ("", "/"):
        fail("Refused: SAMMICH_URL must be http://localhost, http://127.0.0.1 or http://[::1], with a port.")
    return url.hostname, url.port or 80


class Client:
    """One connection. http.client ignores proxies and does not follow redirects."""

    def __init__(self, address, token=None, timeout=TIMEOUT):
        self.connection = http.client.HTTPConnection(*address, timeout=timeout)
        self.token = token

    def post(self, path, body, headers=MCP_HEADERS):
        """Returns the status and the body. A lost connection is reported as status 0."""
        if self.token:
            headers = {**headers, "Authorization": "Bearer " + self.token}
        try:
            self.connection.request("POST", path, body, headers)
            response = self.connection.getresponse()
            return response.status, response.read()
        except (OSError, http.client.HTTPException):
            self.connection.close()
            return 0, b""

    def call(self, tool, arguments):
        """Returns the result of a tool, or raises an error without any content of the answer."""
        request = {"jsonrpc": "2.0", "id": 1, "method": "tools/call",
                   "params": {"name": tool, "arguments": arguments}}
        status, body = self.post("/mcp", json.dumps(request))
        if status != 200:
            raise RuntimeError(f"{tool}: " + (f"status {status}" if status else "connection lost or timeout"))
        result = json.loads(body).get("result")
        if result is None:
            raise RuntimeError(f"{tool}: protocol error")
        content = json.loads(result["content"][0]["text"])
        if result.get("isError"):
            raise RuntimeError(f"{tool}: {content.get('code')}")
        return content


def in_parallel(clients, count, action):
    """Runs action(worker, i) for every i below count, on this many threads."""
    numbers = iter(range(count))
    lock = threading.Lock()

    def work(worker):
        while True:
            with lock:
                i = next(numbers, None)
            if i is None:
                return
            action(worker, i)

    threads = [threading.Thread(target=work, args=(n,), daemon=True) for n in range(clients)]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()


def create_products(address, token):
    client = Client(address, token)
    ids = [product["id"] for product in client.call("search_products", {
        "query": "Load test product", "limit": PRODUCTS})["candidates"]]
    # From the second run on, they exist already.
    if len(ids) < PRODUCTS:
        ids = [client.call("save_product", {
            "name": f"Load test product {i}", "brand": "Invented", "basis": "G", "kcal": 100 + i, "protein": 10,
            "carbs": 10, "fat": 2.2, "servingSize": 50})["product"]["id"] for i in range(PRODUCTS)]
    return ids


def tool_call(i, products):
    """A third of the calls each log a meal, read a day and search products."""
    date = datetime.now(timezone.utc) - timedelta(days=random.randrange(DAYS), minutes=5)
    if i % 3 == 0:
        items = []
        for n in range(ITEMS):
            if n % 2:
                items.append({"productId": random.choice(products), "amount": random.randint(1, 500)})
            else:
                items.append({"estimate": {"description": f"Invented food {n} " + "x" * 100, "kcal": 100, "protein": 5,
                                           "carbs": 10, "fat": 4}})
        return "log_meal", {"idempotencyKey": str(uuid.uuid4()), "eatenAt": date.isoformat(), "items": items}
    if i % 3 == 1:
        return "get_day", {"date": date.date().isoformat()}
    return "search_products", {"query": f"load product {i % PRODUCTS}", "limit": 20}


def report(name, count, failures, seconds, durations):
    durations = sorted(durations) or [0]
    print(f"{name}: {count - sum(failures.values())} of {count} succeeded in {seconds:.1f} s, "
          f"median {durations[len(durations) // 2] * 1000:.0f} ms, "
          f"95% {durations[int(len(durations) * 0.95)] * 1000:.0f} ms, longest {durations[-1] * 1000:.0f} ms")
    for reason, number in failures.most_common():
        print(f"  failed {number} times: {reason}")
    return not failures


def load(address, token):
    products = create_products(address, token)
    clients = [Client(address, token) for _ in range(CLIENTS)]
    failures = Counter()
    durations = []

    def action(worker, i):
        tool, arguments = tool_call(i, products)
        start = time.monotonic()
        try:
            clients[worker].call(tool, arguments)
        except RuntimeError as ex:
            failures[str(ex)] += 1
        durations.append(time.monotonic() - start)

    start = time.monotonic()
    in_parallel(CLIENTS, CALLS, action)
    return report("load", CALLS, failures, time.monotonic() - start, durations)


def unauthorized(address, path, body, headers, count, expected):
    clients = [Client(address) for _ in range(CONNECTIONS)]
    statuses = Counter()

    def action(worker, _):
        statuses[clients[worker].post(path, body, headers)[0]] += 1

    in_parallel(CONNECTIONS, count, action)
    print("  answers: " + ", ".join(f"{number} x {status or 'connection lost'}"
                                    for status, number in sorted(statuses.items())))
    # Refusing a connection is allowed. Letting one in is not.
    return all(status in expected for status in statuses)


def flood(address):
    return unauthorized(address, "/mcp", "{}", MCP_HEADERS, FLOOD_REQUESTS, (0, 401))


def logins(address):
    start, end = b'{"password":"', b'"}'
    body = start + b"x" * (BODY_BYTES - len(start) - len(end)) + end
    return unauthorized(address, "/api/v1/auth/login", body, {"Content-Type": "application/json"}, LOGINS,
                        (0, 401, 429))


def slow(address):
    """Half of the connections go to the login, which reads the body, and half to /mcp, which refuses it."""
    sockets = []
    for i in range(CONNECTIONS):
        path = "/mcp" if i % 2 else "/api/v1/auth/login"
        connection = socket.create_connection(address, TIMEOUT)
        connection.sendall((f"POST {path} HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/json\r\n"
                            f"Content-Length: {BODY_BYTES}\r\n\r\n").encode())
        sockets.append(connection)
    end = time.monotonic() + SLOW_SECONDS
    closed = set()
    while time.monotonic() < end:
        for connection in sockets:
            if connection not in closed:
                try:
                    connection.sendall(b" ")
                except OSError:
                    closed.add(connection)
        time.sleep(1)
    print(f"  {len(sockets) - len(closed)} of {len(sockets)} connections were still open after {SLOW_SECONDS} s")
    for connection in sockets:
        connection.close()
    return True


def probe(address, token, failures, durations):
    """Every call uses a new connection, as a client would that comes during the attack."""
    client = Client(address, token, PROBE_LIMIT)
    start = time.monotonic()
    try:
        client.call("get_day", {})
        if time.monotonic() - start > PROBE_LIMIT:
            failures[f"longer than {PROBE_LIMIT:.0f} s"] += 1
    except RuntimeError as ex:
        failures[str(ex)] += 1
    client.connection.close()
    durations.append(time.monotonic() - start)


def attacked(name, attack, address, token):
    """Runs the attack while a client with a valid token calls a tool, and once more afterwards."""
    failures = Counter()
    durations = []
    finished = threading.Event()

    def probes():
        while not finished.is_set():
            probe(address, token, failures, durations)
            finished.wait(PROBE_INTERVAL)

    thread = threading.Thread(target=probes)
    print(f"{name}:")
    start = time.monotonic()
    thread.start()
    try:
        passed = attack(address)
    except OSError as ex:
        print(f"  the attack could not connect: {type(ex).__name__}")
        passed = False
    finally:
        finished.set()
        thread.join()
    seconds = time.monotonic() - start
    probe(address, token, failures, durations)
    return report("  valid calls during and after", len(durations), failures, seconds, durations) and passed


def main():
    attacks = {"flood": flood, "logins": logins, "slow": slow}
    phases = sys.argv[1:] or ["load"]
    if any(phase != "load" and phase not in attacks for phase in phases):
        print(__doc__)
        sys.exit(2)
    address = read_address()
    token = os.environ.get("SAMMICH_TOKEN", "").strip()
    if not token:
        fail("Set SAMMICH_TOKEN to a token of a throwaway stack. The test stores thousands of invented meals.")
    print("For throwaway stacks only: this stores thousands of invented meals and does not remove them.")
    passed = True
    for phase in phases:
        try:
            if phase == "load":
                passed &= load(address, token)
            else:
                passed &= attacked(phase, attacks[phase], address, token)
        except RuntimeError as ex:
            fail(f"{phase} could not start: {ex}")
    sys.exit(0 if passed else 1)


if __name__ == "__main__":
    main()
