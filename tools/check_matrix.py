"""Run the packaged two-player Cinematic regression for the requested Minecraft matrix.

Build Living Lobby with `gradlew build release`. The check uses the matching
CueLib JARs in dependencies/cuelib and a sibling Cinematic Arrival checkout.
Results, logs and artifact hashes are kept in build/verification. Uses disposable test
worlds only. Run one copy at a time: the clients deliberately share a local LAN port.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'build/verification'
OUT.mkdir(parents=True, exist_ok=True)
MATRIX = [('26.4', 'fabric'), ('26.2', 'fabric'), ('26.1.2', 'fabric'),
          ('26.1.1', 'fabric'), ('1.21.11', 'fabric'), ('1.21.1', 'fabric'),
          ('1.21.1', 'neoforge'), ('1.20.1', 'fabric'), ('1.20.1', 'forge'), ('26.3', 'fabric')]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('targets', nargs='*', help='Optional runtime nodes to check, e.g. 26.1.1-fabric')
args = parser.parse_args()
test_env = os.environ.copy()
# two clients only, never alongside the single-client matrix.
test_env['JAVA_TOOL_OPTIONS'] = (test_env.get('JAVA_TOOL_OPTIONS', '') + ' -Xmx2G').strip()
unknown = set(args.targets) - {mc + '-' + loader for mc, loader in MATRIX}
if unknown:
    parser.error('unknown matrix targets: ' + ', '.join(sorted(unknown)))
results = {}
result_file = OUT / 'matrix.json'
if result_file.exists():
    results = json.loads(result_file.read_text(encoding='utf-8'))


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def require_idle_test_clients():
    if os.name != 'nt':
        return
    # Neo/Forge put VM properties in an argument file rather than the visible command line.
    query = ("Get-CimInstance Win32_Process | Where-Object { $_.Name -match '^javaw?\\.exe$' -and "
             "$_.CommandLine -match '(-D(livinglobby|cuelib)\\.autotest=|autotest\\w*RunVmArgs\\.txt)' } "
             "| Select-Object -ExpandProperty ProcessId")
    running = subprocess.check_output(['powershell', '-NoProfile', '-NonInteractive', '-Command', query],
                                      text=True, encoding='utf-8', errors='replace').strip()
    if running:
        sys.exit('Finish the other Minecraft autotests before starting a two-client pair. Running PIDs: ' + running)


for minecraft, loader in MATRIX:
    runtime = minecraft + '-' + loader
    if args.targets and runtime not in args.targets:
        continue
    require_idle_test_clients()
    node = ('26.1.2' if minecraft == '26.1.1' else minecraft) + '-' + loader
    lobby = f'livinglobby-0.1.1+{node}.jar'
    cue = f'cuelib-0.2.1+{node}.jar'
    artifacts = {'livinglobby': sha(ROOT / 'release' / lobby),
                 'cuelib': sha(ROOT / 'dependencies/cuelib' / cue),
                 'cinematic': sha(ROOT.parent / f'Cinematic Arrival/release/cinematic-beginning-1.0.0+{node}.jar')}
    print(time.strftime('%H:%M:%S'), 'starting', runtime, flush=True)
    for attempt in range(1, 7):
        paths = {who: OUT / f'{runtime}-{who.lower()}.log' for who in ('Alice', 'Bob')}
        for path in paths.values():
            if path.exists():
                path.replace(path.with_stem(path.stem + '-previous-' + str(time.time_ns())))
        processes, handles = {}, []

        def launch(who):
            if loader == 'fabric':
                command = ['.\\gradlew.bat', '--offline', '--configure-on-demand',
                           '-Dorg.gradle.jvmargs=-Xmx1G', '--max-workers=2',
                           f':{node}:runJar{who}', '-PcinematicTest=true']
                if minecraft == '26.1.1':
                    command.append('-PtestMinecraft=26.1.1')
            else:
                command = [sys.executable, 'tools/run_packaged.py', node, who, '--cinematic']
            handle = paths[who].open('w', encoding='utf-8')
            handles.append(handle)
            processes[who] = subprocess.Popen(command, cwd=ROOT, env=test_env, stdout=handle, stderr=subprocess.STDOUT)

        sync = (ROOT / f'run-autotest/{runtime}-cinematic').resolve()
        assert sync.is_relative_to(ROOT / 'run-autotest')
        if sync.exists():
            shutil.rmtree(sync)
        sync.mkdir(parents=True)
        # The paired scenario needs the nearby lobby and film, not two 12-chunk views in RAM.
        for who in ('alice', 'bob'):
            game = ROOT / f'run-autotest/{runtime}-jar-{who}'
            game.mkdir(parents=True, exist_ok=True)
            options = game / 'options.txt'
            kept = [line for line in options.read_text(encoding='utf-8').splitlines()
                    if not line.startswith(('renderDistance:', 'simulationDistance:', 'maxFps:'))] if options.exists() else []
            options.write_text('\n'.join(kept + ['renderDistance:6', 'simulationDistance:6', 'maxFps:60']) + '\n', encoding='utf-8')
        launch('Alice')
        if minecraft != '26.3':
            launch('Bob') # the guest waits for port.txt; both games can load their resources together
        else: # don't start a guest until the host has survived this PC's 26.3 driver crash
            start = time.monotonic()
            while processes['Alice'].poll() is None and time.monotonic() - start < 600:
                text = paths['Alice'].read_text(encoding='utf-8', errors='replace')
                if 'ok: open cinematic lan' in text:
                    launch('Bob')
                    break
                time.sleep(2)
        # A driver crash on the guest needn't throw away a healthy host and wait for its lobby timeout.
        guest_restarts = 0
        while 'Bob' in processes and processes['Alice'].poll() is None:
            guest = processes['Bob']
            if guest.poll() is None:
                time.sleep(2)
                continue
            guest_log = paths['Bob'].read_text(encoding='utf-8', errors='replace')
            native_guest = '0xC0000005' in guest_log or 'exit value -1073741819' in guest_log
            if not native_guest or guest_restarts >= 3:
                break
            handles[-1].close()
            guest_restarts += 1
            paths['Bob'].replace(OUT / f'{runtime}-bob-native-{attempt}-{guest_restarts}.log')
            print('Intel OpenGL native crash; restarting guest', runtime, flush=True)
            launch('Bob')
        for process in processes.values():
            process.wait(timeout=650)
        for handle in handles:
            handle.close()
        logs = {who: path.read_text(encoding='utf-8', errors='replace') if path.exists() else '' for who, path in paths.items()}
        native_failure = any('0xC0000005' in log or 'exit value -1073741819' in log for log in logs.values())
        if native_failure and attempt < 6:
            print('Intel OpenGL native crash; retrying', runtime, flush=True)
            continue
        ok = len(processes) == 2 and all(process.returncode == 0 for process in processes.values())
        ok = ok and all('[livinglobby autotest] all ok' in log and '[livinglobby autotest] FAILED' not in log for log in logs.values())
        ok = ok and 'ok: Start.Post fired' in logs['Alice'] and all('ok: shared cinematic has both players' in log for log in logs.values())
        for who in ('Alice', 'Bob'):
            folder = ROOT / f'run-autotest/{runtime}-jar-{who.lower()}' / ('tested-mods' if loader == 'fabric' else 'mods')
            ok = ok and (folder / lobby).is_file() and (folder / cue).is_file()
            if (folder / lobby).is_file() and (folder / cue).is_file():
                ok = ok and sha(folder / lobby) == artifacts['livinglobby'] and sha(folder / cue) == artifacts['cuelib']
        results[runtime] = dict(node=node, status='PASS' if ok else 'FAIL', hashes=artifacts, attempts=attempt, guest_native_restarts=guest_restarts,
                                checked_at=time.strftime('%Y-%m-%d %H:%M:%S'), logs={who: path.name for who, path in paths.items()})
        result_file.write_text(json.dumps(results, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
        print(time.strftime('%H:%M:%S'), runtime, results[runtime]['status'], flush=True)
        if not ok:
            sys.exit(1)
        break
