#!/usr/bin/env python3
"""Check independently recorded client/server/TCP evidence, including orderly disconnect."""
import json
from pathlib import Path
import sys

smoke = Path(sys.argv[1]).resolve()
cleanup = json.loads((smoke / 'cleanup.json').read_text())
server = (smoke / 'server.log').read_text()
client = (smoke / 'client.log').read_text()
play = dict(line.split('=', 1) for line in (smoke / 'output/client-play.properties').read_text().splitlines())
assert play['pid'] != play['serverPid'], 'client and dedicated server must have different JVM PIDs'
assert play['protocol'] == 'PLAY' and play['memory'] == 'false', 'integrated connection cannot satisfy network smoke'
assert int(play['sourceProgressSamples']) > 0
assert f"127.0.0.1:{cleanup['port']}" in play['remote']
assert f"127.0.0.1:{cleanup['port']}" in (smoke / 'listeners-ready.txt').read_text()
assert 'sin_addr=inet_addr("127.0.0.1")' in (smoke / 'client-network.strace').read_text()
assert not (smoke / 'denied-network.log').exists(), 'unexpected external request blocked'
assert 'IMMPTL_LOOPBACK_CLIENT_PLAY' in client and 'IMMPTL_LOOPBACK_SERVER_PLAY' in server
assert 'IMMPTL_LOOPBACK_PORTAL_PACKET_ACCEPTED' in server and 'IMMPTL_LOOPBACK_INACTIVE_WATCH_UPDATE' in client
assert 'lost connection: Disconnected' in server and 'lost connection: Timed out' not in server, \
    'loopback TCP connection did not close orderly; server waited for timeout'
assert 'IMMPTL_LOOPBACK_CLIENT_DISCONNECT' in client and 'IMMPTL_LOOPBACK_SERVER_DISCONNECT' in server
assert not cleanup['listenerRemaining'] and not cleanup['javaXvfbProcesses'] and not cleanup['cleanupErrors']
assert cleanup['failure'] is None
commands = json.loads((smoke / 'commands.json').read_text())
assert all(command['exit'] == 0 for command in commands)
print('PASS: 14 independent loopback evidence assertions; genuine separate JVMs/TCP/PLAY, portal packets, orderly disconnect and cleanup')
