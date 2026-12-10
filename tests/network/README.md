WebSocket compressor teardown regression
=======================================

The reported 0.20.25 crash enters Okio's DeflaterSink from
RealWebSocket.failWebSocket. OkHttp 4.12.0 closes its writer immediately on
that thread, potentially concurrently with the writer task. OkHttp 5.x
queues disposal on the writer queue (upstream fix released in 5.0.0-alpha.12).
Vokio pins 5.3.2, including that fix.

Run scripts/check-websocket-race.py with --okhttp, --okio, --kotlin and
--output pointing to the actual resolved artifacts and an external evidence
directory. Use the JVM artifact for host checks, or Android classes.jar with
--android to prepare a dex jar. Run that jar via app_process only inside
projekt-emulator. Use --baseline with 4.12.0 to assert the old unsafe behavior.

The peer performs a real TCP upgrade and verifies a compressed frame. A test
Deflater then holds the writer during compression. Invoking the actual
failWebSocket method from the other thread deterministically exposes disposal
ownership, checks exactly one failure callback and rejects late writes.
The baseline deliberately throws on overlapping compressor access; this is
not a claim to reproduce the exact Motorola NullPointerException or a real
provider outage. The replacement must dispose on its writer thread without
an uncaught exception. No authentication, recordings or provider requests
are involved.
