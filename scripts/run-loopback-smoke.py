#!/usr/bin/env python3
"""Disposable dedicated server + separate client JVM. No account, external server or reused world."""
import argparse
import datetime
import json
import os
from pathlib import Path
import signal
import socket
import subprocess
import time

ROOT = Path(__file__).resolve().parents[1]
JAVA = Path(os.environ["JAVA_HOME"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--drop-update', action='store_true', help='negative control: withhold the ordinary server mutation')
    args = parser.parse_args()
    stamp = datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%S%fZ')
    smoke = ROOT / 'build/client-loopback-smoke' / stamp
    smoke.mkdir(parents=True)  # never reuse or delete a world/EULA/output
    for name in ('server', 'client', 'output'):
        (smoke / name).mkdir()
    for side in ('server', 'client'):
        config = smoke / side / 'config'
        config.mkdir()
        (config / 'immersive_portals.json').write_text(json.dumps({
            'checkModInfoFromInternet': False, 'enableUpdateNotification': False
        }) + '\n')
    # Probe one unused high TCP port. The server is the only subsequent listener;
    # fail rather than connect if another process wins the bind race.
    with socket.socket() as probe:
        probe.bind(('127.0.0.1', 0))
        port = probe.getsockname()[1]
    if port < 49152:
        for port in range(49152, 65536):
            try:
                with socket.socket() as probe:
                    probe.bind(('127.0.0.1', port))
                break
            except OSError:
                continue
        else:
            raise AssertionError('no unused high loopback port')
    (smoke / 'server/eula.txt').write_text('# Explicit user agreement for this disposable smoke only.\neula=true\n')
    (smoke / 'server/server.properties').write_text(
        f'server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\n'
        'level-name=disposable-world\nlevel-type=minecraft:flat\nlevel-seed=1\ngenerate-structures=false\n'
        'spawn-protection=0\nview-distance=3\nsimulation-distance=3\nmax-players=1\n'
        'enable-query=false\nenable-rcon=false\nmanagement-server-enabled=false\naccepts-transfers=false\n'
        'sync-chunk-writes=true\n')
    env = os.environ.copy()
    env.update(JAVA_HOME=str(JAVA), PATH=str(JAVA / 'bin') + ':' + env['PATH'])
    records = []

    def run(label, argv, **kwargs):
        started = time.monotonic()
        with (smoke / f'{label}.log').open('w') as log:
            result = subprocess.run(argv, cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, **kwargs)
        records.append(dict(label=label, argv=argv, exit=result.returncode, seconds=round(time.monotonic()-started, 2)))
        (smoke / 'commands.json').write_text(json.dumps(records, indent=2) + '\n')
        if result.returncode:
            raise AssertionError(f'{label} exited {result.returncode}; see {smoke}')

    run('guard-compile', ['cc', '-shared', '-fPIC', '-Wall', '-Wextra', '-Werror', '-o', str(smoke / 'guard.so'),
                          str(ROOT / 'scripts/loopback-network-guard.c'), '-ldl'])
    prepare = ['./gradlew', '--no-daemon', '--offline', '--max-workers=1', '-Pclient_smoke',
               f'-Ploopback_smoke_dir={smoke}', f'-Ploopback_smoke_port={port}']
    if args.drop_update:
        prepare.append('-Ploopback_drop_update')
    run('prepare', prepare + ['prepareLoopbackSmoke'], timeout=180)
    launches = json.loads((smoke / 'launch.json').read_text())
    env.update(LD_PRELOAD=str(smoke / 'guard.so'), IMMPTL_LOOPBACK_DENIALS=str(smoke / 'denied-network.log'))
    processes = {}
    handles = []
    failure = None
    started = time.monotonic()
    try:
        for side in ('server', 'client'):
            launch = launches[side]
            assert Path(launch['cwd']).resolve() == smoke / side
            argv = ['strace', '-f', '-e', 'trace=network', '-o', str(smoke / f'{side}-network.strace')] + launch['argv']
            if side == 'client':
                argv = ['xvfb-run', '-a', '-s', '-screen 0 1280x720x24'] + argv
            log = (smoke / f'{side}.log').open('w'); handles.append(log)
            process = subprocess.Popen(argv, cwd=launch['cwd'], env=env, stdin=subprocess.PIPE,
                                       stdout=log, stderr=subprocess.STDOUT, text=True, start_new_session=True)
            processes[side] = process
            records.append(dict(label=side, argv=argv, cwd=launch['cwd'], launcherPid=process.pid))
            (smoke / 'commands.json').write_text(json.dumps(records, indent=2) + '\n')
            if side == 'server':
                deadline = time.monotonic() + 100
                while 'Done (' not in (smoke / 'server.log').read_text(errors='replace'):
                    if process.poll() is not None or time.monotonic() > deadline:
                        raise AssertionError('dedicated server never became ready')
                    if (smoke / 'denied-network.log').exists():
                        raise AssertionError('unexpected network request blocked; stopping within authorized scope')
                    time.sleep(0.2)
                snapshot = subprocess.check_output(['ss', '-ltnp'], text=True)
                (smoke / 'listeners-ready.txt').write_text(snapshot)
                selected = [line for line in snapshot.splitlines() if f':{port} ' in line]
                assert len(selected) == 1 and f'127.0.0.1:{port} ' in selected[0], selected
        deadline = time.monotonic() + 180
        while processes['client'].poll() is None:
            if (smoke / 'denied-network.log').exists():
                raise AssertionError('unexpected network request blocked; stopping within authorized scope')
            if time.monotonic() > deadline:
                raise AssertionError('client exceeded its runtime bound')
            time.sleep(0.2)
        client_exit = processes['client'].returncode
        records[-1]['exit'] = client_exit
        if client_exit:
            raise AssertionError(f'separate client exited {client_exit}')
        assert (smoke / 'output/loopback-report.txt').read_text().startswith('PASS: separate client JVM')
        assert 'IMMPTL_LOOPBACK_SERVER_DISCONNECT' in (smoke / 'server.log').read_text()
        assert not (smoke / 'denied-network.log').exists(), 'unexpected network was blocked'
    except BaseException as error:
        failure = error
    finally:
        # Always attempt both process cleanups independently, preserving failures.
        cleanup_errors = []
        for side in ('client', 'server'):
            process = processes.get(side)
            if process is None:
                continue
            try:
                if process.poll() is None:
                    if side == 'server':
                        process.stdin.write('stop\n'); process.stdin.flush()
                        process.wait(timeout=40)
                    else:
                        raise AssertionError('client did not finish within its bound')
            except BaseException as error:
                cleanup_errors.append(repr(error))
            finally:
                if process.poll() is None:
                    os.killpg(process.pid, signal.SIGTERM)
                    try:
                        process.wait(timeout=10)
                    except subprocess.TimeoutExpired:
                        os.killpg(process.pid, signal.SIGKILL); process.wait(timeout=5)
                for record in records:
                    if record.get('label') == side:
                        record['exit'] = process.returncode
        for handle in handles:
            handle.close()
        snapshot = subprocess.check_output(['ss', '-ltnp'], text=True)
        (smoke / 'listeners-final.txt').write_text(snapshot)
        # Each side was started in its own session; other Java programs on this machine are not ours.
        sessions = {str(process.pid) for process in processes.values()}
        process_rows = subprocess.check_output(['ps', '-eo', 'pid,sid,comm,args'], text=True).splitlines()
        minecraft = [row for row in process_rows if len(row.split()) >= 3
                     and row.split()[1] in sessions and row.split()[2] in ('java', 'Xvfb')]
        cleanup = dict(port=port, listenerRemaining=any(f':{port} ' in line for line in snapshot.splitlines()),
                       javaXvfbProcesses=minecraft, cleanupErrors=cleanup_errors,
                       failure=repr(failure) if failure else None, seconds=round(time.monotonic()-started, 2))
        (smoke / 'cleanup.json').write_text(json.dumps(cleanup, indent=2) + '\n')
        (smoke / 'commands.json').write_text(json.dumps(records, indent=2) + '\n')
        print(json.dumps(dict(smoke=str(smoke), **cleanup), indent=2), flush=True)
        if cleanup_errors or cleanup['listenerRemaining'] or minecraft:
            raise AssertionError(f'JVM/listener cleanup failed: {cleanup}') from failure
    if failure:
        raise failure
    run('evidence-audit', ['python3', str(ROOT / 'scripts/check-loopback-evidence.py'), str(smoke)], timeout=10)


if __name__ == '__main__':
    main()
