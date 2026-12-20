"""Run packaged Forge/NeoForge mods in an installed launcher runtime, without account credentials.

Usage: python tools/run_packaged.py 1.20.1-forge Alice --cinematic
The Modrinth metadata, libraries and natives must already be installed. Only disposable
folders under this project's run-autotest are changed; installed profiles are never used.
"""
import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import uuid

ROOT = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('node', choices=['1.20.1-forge', '1.21.1-neoforge', '1.20.1-fabric', '1.21.1-fabric', '1.21.11-fabric', '26.1.2-fabric', '26.2-fabric', '26.3-fabric', '26.4-fabric'])
parser.add_argument('who', choices=['Alice', 'Bob'])
parser.add_argument('--cinematic', action='store_true')
parser.add_argument('--minecraft', choices=['26.1.1'])
parser.add_argument('--meta', type=Path, default=Path(os.environ['APPDATA']) / 'ModrinthApp/meta')
args = parser.parse_args()
meta = args.meta.resolve()
node_props = dict(line.split('=', 1) for line in (ROOT / f'versions/{args.node}/gradle.properties').read_text(encoding='utf-8').splitlines() if '=' in line and not line.startswith('#'))
mc = args.minecraft or node_props['mcVersion']
if args.minecraft and args.node != '26.1.2-fabric':
    parser.error('26.1.1 uses only the 26.1.2-fabric artifact')
fabric = args.node.endswith('-fabric')
if fabric:
    runtime = mc + '-' + node_props['deps.fabric_loader']
    if not (meta / 'versions' / runtime).exists():
        runtime = sorted(p.name for p in (meta / 'versions').glob(mc + '-0.*'))[-1]
else:
    runtime = {'1.20.1-forge': '1.20.1-47.4.20', '1.21.1-neoforge': '1.21.1-21.1.267'}[args.node]
test_node = mc + '-' + ('fabric' if fabric else args.node.split('-')[-1])
manifest = json.loads((meta / f'versions/{runtime}/{runtime}.json').read_text(encoding='utf-8'))
game = ROOT / f'run-autotest/{test_node}-jar-{args.who.lower()}'
sync = ROOT / f'run-autotest/{test_node}-cinematic'
game.mkdir(parents=True, exist_ok=True)


def remove_test_folder(path):
    assert path.resolve().is_relative_to(ROOT / 'run-autotest')
    if path.exists():
        shutil.rmtree(path)


remove_test_folder(game / 'mods')
(game / 'mods').mkdir()
if args.who != 'Bob':
    remove_test_folder(game / 'saves')
    remove_test_folder(sync)
    sync.mkdir(parents=True)
(game / 'options.txt').write_text('soundCategory_master:0.0\npauseOnLostFocus:false\n' +
                                ('renderDistance:6\nsimulationDistance:6\nmaxFps:60\n' if args.cinematic else ''), encoding='utf-8')


def copy_mod(path):
    if not path.is_file():
        raise FileNotFoundError(path)
    shutil.copy2(path, game / 'mods' / path.name)


def property_value(project, name):
    text = (project / 'gradle.properties').read_text(encoding='utf-8')
    return re.search(r'^' + re.escape(name) + r'=(.+)$', text, re.M)[1].strip()


copy_mod(ROOT / f'release/livinglobby-{property_value(ROOT, "mod_version")}+{args.node}.jar')
copy_mod(ROOT / f'dependencies/cuelib/cuelib-{property_value(ROOT, "cuelib_version")}+{args.node}.jar')


def dependency_jar(coordinate):
    group, name, version = coordinate.split(':')
    jars = list((Path.home() / '.gradle/caches/modules-2/files-2.1' / group / name / version).glob('*/*.jar'))
    return next(p for p in jars if not p.name.endswith(('-sources.jar', '-javadoc.jar')))


if fabric:
    for coordinate in ['net.fabricmc.fabric-api:fabric-api:' + node_props['deps.fabric_api'], node_props['deps.fcap'], node_props['deps.yacl']]:
        copy_mod(dependency_jar(coordinate))
elif args.node == '1.20.1-forge':
    copy_mod(dependency_jar(node_props['deps.yacl']))
else:
    copy_mod(ROOT / 'libs/yet_another_config_lib_v3-3.8.2+1.21.1-neoforge.jar')
if args.cinematic:
    copy_mod(ROOT.parent / f'Cinematic Arrival/release/cinematic-beginning-1.0.0+{args.node}.jar')


def allowed(rules):
    if not rules:
        return True
    result = False
    for rule in rules:
        platform = rule.get('os', {})
        if platform.get('name', 'windows') != 'windows' or platform.get('arch', 'x86_64') not in ('x86_64', 'amd64'):
            continue
        if any(value is True for value in rule.get('features', {}).values()):
            continue
        result = rule['action'] == 'allow'
    return result


classpath = []
for library in manifest['libraries']:
    if not library.get('include_in_classpath', True) or not allowed(library.get('rules')):
        continue
    artifact = library.get('downloads', {}).get('artifact', {})
    path = artifact.get('path')
    if not path:
        group, name, version, *classifier = library['name'].split(':')
        path = f'{group.replace(".", "/")}/{name}/{version}/{name}-{version}' + ('-' + classifier[0] if classifier else '') + '.jar'
    file = meta / 'libraries' / path
    if not file.exists():
        raise FileNotFoundError(file)
    classpath.append(str(file))
classpath.append(str(meta / f'versions/{runtime}/{runtime}.jar'))
name = 'Dev' if args.who == 'Single' else args.who
player_id = uuid.UUID(bytes=__import__('hashlib').md5(('OfflinePlayer:' + name).encode()).digest(), version=3)
values = dict(auth_player_name=name, version_name=runtime, game_directory=str(game),
              assets_root=str(meta / 'assets'), assets_index_name=manifest['assetIndex']['id'],
              auth_uuid=player_id.hex, auth_access_token='0', clientid='0', auth_xuid='0',
              user_type='legacy', version_type='release', natives_directory=str(meta / 'natives' / runtime),
              launcher_name='livinglobby-test', launcher_version='1', classpath=';'.join(classpath),
              library_directory=str(meta / 'libraries'), classpath_separator=';')


def expand(items):
    result = []
    for item in items:
        if isinstance(item, dict):
            if not allowed(item.get('rules')):
                continue
            item = item['value']
        for value in ([item] if isinstance(item, str) else item):
            value = re.sub(r'\$\{([^}]+)}', lambda match: values[match[1]], value)
            result.append(value)
    return result


major = manifest['javaVersion']['majorVersion']
java = next((Path.home() / '.gradle/jdks').glob(f'eclipse_adoptium-{major}-*/bin/java.exe'))
case = 'single' if args.who == 'Single' else 'cinematic' + args.who
command = [str(java), '-Xmx2G', '-Djava.awt.headless=true', '-Dlivinglobby.autotest=' + case,
           '-Dlivinglobby.autotest.dir=' + str(sync)] + expand(manifest['arguments']['jvm'])
command += ['-Djava.net.preferIPv4Stack=true', '-Djava.net.preferIPv6Addresses=false']
command += [manifest['mainClass']] + expand(manifest['arguments']['game']) + ['--width', '960', '--height', '540']
print(f'Packaged runtime {runtime}, {case}, {len(classpath)} libraries', flush=True)
result = subprocess.run(command, cwd=game, timeout=600)
log = (game / 'logs/latest.log').read_text(encoding='utf-8', errors='replace')
sys.exit(result.returncode if result.returncode else (0 if '[livinglobby autotest] all ok' in log else 1))
