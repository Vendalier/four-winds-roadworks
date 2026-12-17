"""Run every built JAR on a real server of its loader and Minecraft version, one build after another.

Each build is set against the last release and against the same server without Roadworks:

- with --rammers, the rammer check runs on the server and must print PASSED (1.16.5 and later);
- with --walk, a new world is made on a fixed seed without the mod, with the last release and with the new build.
  The script times the spawn area, then loads 20 strips of 8 by 12 chunks one after another eastward from the
  spawn, as a player walking that way would. Each strip is timed until all its chunks are loaded. After each run
  it reads the saved world (road blocks and the mod's signposts in finished chunks) and the server log;
- the classes in each new JAR are compared with the last release, so a build whose code should not have changed
  (a frozen version) shows it.

A server folder is a clean server for one build, named server-<loader>-<minecraft>, or
server-<loader>-tfc-<minecraft> with TerraFirmaCraft and its world type. Loaders are fabric, forge, neo and
legacy-fabric. Put the loader's own API mods in its mods folder (Fabric API). The script never changes those
folders: it works in copies under --work.

    python tools/check_servers.py --servers D:/qa/servers --new build/distributions/v0.6.2 \\
        --base D:/qa/release-0.6.1 --work D:/qa/check-0.6.2 --rammers --walk \\
        --jdk 8="C:/Program Files/Java/jdk8" --jdk 17=... --jdk 21=... --jdk 25=...

It writes report.md and results.jsonl in --work and exits with 1 when a build fails. Minecraft 1.12.2 has no
command that loads chunks without a player, so its builds are checked on the spawn area alone. Requires
Python 3.11+ and nbtlib.
"""
import argparse
import io
import json
import os
import re
import shutil
import socket
import struct
import subprocess
import sys
import time
import zipfile
import zlib
from pathlib import Path

import nbtlib

from saved_world import palette_entry

SEED = '38473917'
STRIPS = 20
JAVA = {'1.12.2': 8, '1.16.5': 8, '1.18.2': 17, '1.19.2': 17, '1.20.1': 17, '1.21.1': 21}
LOADER_JAR = {'fabric': 'fabric', 'forge': 'forge', 'neo': 'neoforge', 'legacy-fabric': 'legacy-fabric'}
ROAD = {'minecraft:' + b for b in (
    'dirt_path', 'grass_path', 'coarse_dirt', 'cobblestone_slab', 'stone_brick_slab', 'stone_bricks', 'polished_andesite',
    'spruce_slab', 'cobblestone_stairs', 'stone_brick_stairs', 'mud_brick_slab', 'mud_bricks', 'mossy_cobblestone_slab')}
# TerraFirmaCraft paves with its own blocks, one for each rock or soil. Its rock piles are whole cobblestone blocks,
# so of the cobblestone only slabs and stairs count.
TFC_ROAD = tuple('tfc:' + b for b in ('grass_path/', 'mud_bricks/', 'rock/bricks/', 'rock/smooth/'))
TFC_COBBLE = tuple('tfc:' + b for b in ('rock/cobble/', 'rock/mossy_cobble/'))


def road(name):
    return name in ROAD or name.startswith(TFC_ROAD) or name.startswith(TFC_COBBLE) and name.endswith(('_slab', '_stairs'))
SLOWER = 1.15    # a walk this much slower than the last release is run again, and reported if it stays slower
PROBLEM = re.compile(r'/ERROR\]|/FATAL\]|Exception|^\s+at |Caused by|Mixin apply failed|Error loading')


def java_for(mc, jdks):
    major = 25 if mc.startswith('26') else JAVA[mc]
    home = jdks.get(major)
    if not home:
        raise SystemExit(f'no --jdk {major}= given for Minecraft {mc}')
    return str(Path(home) / 'bin' / ('java.exe' if os.name == 'nt' else 'java'))


def servers(roots, only):
    found = {}
    for root in roots:
        for folder in sorted(Path(root).glob('server-*')):
            match = re.fullmatch(r'server-(fabric|forge|neo|legacy-fabric)(-tfc)?-(\d+\.\d+(?:\.\d+)?)', folder.name)
            if match and folder.name not in found and (not only or any(o in folder.name for o in only)):
                found[folder.name] = (folder, match.group(1), bool(match.group(2)), match.group(3))
    return sorted(found.values(), key=lambda s: (version_key(s[3]), s[1], s[2]))


def version_key(mc):
    return tuple(int(part) for part in mc.split('.'))


def jar(folder, mc, loader):
    if folder is None:
        return None
    hits = sorted(Path(folder).glob(f'four-winds-roadworks-{mc}-{LOADER_JAR[loader]}-*.jar'))
    return hits[-1] if hits else None


def link(target, name):
    if os.name == 'nt':
        subprocess.run(['cmd', '/c', 'mklink', '/J', str(name), str(target)], check=True, capture_output=True)
    else:
        os.symlink(target, name)


def prepare(source, work):
    """A copy of the clean server to run in; the libraries are linked, not copied."""
    srv = work / ('srv-' + source.name[len('server-'):])
    if not srv.exists():
        srv.mkdir(parents=True)
        for p in source.iterdir():
            if p.name in ('world', 'logs', 'mods', 'crash-reports', 'config') or p.name.startswith('qa-'):
                continue
            if p.name in ('libraries', 'versions', '.fabric'):
                link(p.resolve(), srv / p.name)
            elif p.is_dir():
                shutil.copytree(p, srv / p.name)
            else:
                shutil.copy2(p, srv / p.name)
    for d in ('world', 'logs', 'crash-reports', 'mods', 'config'):
        if (srv / d).exists():
            shutil.rmtree(srv / d)
    (srv / 'mods').mkdir()
    for m in (source / 'mods').glob('*.jar') if (source / 'mods').is_dir() else []:
        if 'four-winds' not in m.name and 'fourwinds' not in m.name:
            shutil.copy2(m, srv / 'mods' / m.name)
    return srv


def launch(srv, loader, mc):
    if loader in ('fabric', 'legacy-fabric'):
        return ['-jar', 'fabric-server.jar', 'nogui']
    if loader == 'forge' and mc in ('1.12.2', '1.16.5'):
        return ['-jar', next(srv.glob(f'forge-{mc}-*.jar')).name, 'nogui']
    family = 'net/neoforged/neoforge' if loader == 'neo' else 'net/minecraftforge/forge'
    args = sorted((srv / 'libraries' / family).glob('*/' + ('win_args.txt' if os.name == 'nt' else 'unix_args.txt')))[-1]
    return ['@' + args.relative_to(srv).as_posix(), 'nogui']


def free_ports(n):
    socks = [socket.socket() for _ in range(n)]
    try:
        for sock in socks:
            sock.bind(('127.0.0.1', 0))
        return [sock.getsockname()[1] for sock in socks]
    finally:
        for sock in socks:
            sock.close()


class Rcon:
    def __init__(self, port, password, proc, deadline):
        while True:
            if proc.poll() is not None:
                raise StartFailed(f'the server stopped with code {proc.returncode} before it was ready')
            if time.time() > deadline:
                raise RuntimeError('the server was not ready in time')
            try:
                self.sock = socket.create_connection(('127.0.0.1', port), timeout=900)
                break
            except OSError:
                time.sleep(0.5)
        self.send(3, password)

    def send(self, kind, body):
        data = struct.pack('<ii', 1, kind) + body.encode() + b'\x00\x00'
        self.sock.sendall(struct.pack('<i', len(data)) + data)
        size = struct.unpack('<i', self.read(4))[0]
        return self.read(size)[8:-2].decode(errors='replace')

    def read(self, n):
        data = b''
        while len(data) < n:
            part = self.sock.recv(n - len(data))
            if not part:
                raise RuntimeError('the server closed the console connection')
            data += part
        return data

    def run(self, command):
        return self.send(2, command)


class StartFailed(RuntimeError):
    pass


def run_twice(row, source, work, loader, mc, mod, java, log, **options):
    """Some loaders now and then fail while writing their first config (Forge 1.18.2 does): one more try."""
    try:
        return run_server(source, prepare(source, work), loader, mc, mod, java, log, **options)
    except StartFailed as error:
        first = next((line for line in log.read_text(encoding='utf8', errors='replace').splitlines() if 'Exception' in line), str(error))
        row['warn'].append(f'{log.stem}: the server failed to start once ({first.strip()[:160]})')
        return run_server(source, prepare(source, work), loader, mc, mod, java, log, **options)


def run_server(source, srv, loader, mc, mod, java, log, extra_args=(), walk=False, strips=STRIPS, timeout=1800):
    """Starts the server with the mod (or none), walks if asked, stops it. Returns what was measured."""
    if mod:
        shutil.copy2(mod, srv / 'mods' / mod.name)
    port, rcon = free_ports(2)
    props = {'level-seed': SEED, 'level-name': 'world', 'online-mode': 'false', 'server-ip': '127.0.0.1',
             'server-port': str(port), 'view-distance': '6', 'simulation-distance': '4', 'spawn-monsters': 'false',
             'max-tick-time': '-1', 'spawn-protection': '0', 'pause-when-empty-seconds': '0',
             'enable-rcon': 'true', 'rcon.port': str(rcon), 'rcon.password': 'fourwinds', 'broadcast-rcon-to-ops': 'false'}
    for line in (source / 'server.properties').read_text(errors='replace').splitlines() if (source / 'server.properties').exists() else []:
        if line.startswith('level-type=') and line[11:] not in ('', 'DEFAULT', 'default', 'minecraft:normal', 'minecraft\\:normal'):
            props['level-type'] = line[11:]
    (srv / 'server.properties').write_text(''.join(f'{k}={v}\n' for k, v in props.items()))
    (srv / 'eula.txt').write_text('eula=true\n')
    result = {'strips': []}
    walked = set()
    start = time.time()
    with log.open('w', encoding='utf8') as out:
        proc = subprocess.Popen([java, '-Xmx4g', '-Djava.awt.headless=true', *extra_args, *launch(srv, loader, mc)], cwd=srv,
                                stdout=out, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL,
                                creationflags=subprocess.CREATE_NO_WINDOW if os.name == 'nt' else 0)
        try:
            if not walk:   # the rammer check stops the server itself
                proc.wait(timeout=timeout)
                if 'Done (' not in log.read_text(encoding='utf8', errors='replace'):
                    raise StartFailed(f'the server stopped with code {proc.returncode} before it was ready')
                result['seconds'] = round(time.time() - start, 1)
                return result
            console = Rcon(rcon, 'fourwinds', proc, start + timeout)
            console.run('save-all flush')
            done = re.search(r'Done \(([\d.,]+)s\)', log.read_text(encoding='utf8', errors='replace'))
            result['spawn'] = float(done.group(1).replace(',', '.')) if done else None
            data = nbtlib.load(srv / 'world' / 'level.dat')['Data']
            if 'SpawnX' in data:
                sx, sz = int(data['SpawnX']), int(data['SpawnZ'])
            else:
                sx, sz = int(data['spawn']['pos'][0]), int(data['spawn']['pos'][2])
            result['at'] = [sx, sz]
            if mc != '1.12.2':
                x0, z0 = (sx >> 4) + 13, (sz >> 4) - 6   # past the spawn chunks and their border
                for n in range(strips):
                    cx0 = x0 + 8 * n
                    began = time.time()
                    console.run(f'forceload add {cx0 * 16} {z0 * 16} {cx0 * 16 + 127} {z0 * 16 + 191}')
                    left = [(cx, cz) for cx in range(cx0, cx0 + 8) for cz in range(z0, z0 + 12)]
                    walked.update(left)
                    while left:
                        cx, cz = left[0]
                        answer = console.run(f'setblock {cx * 16 + 8} 255 {cz * 16 + 8} minecraft:air')
                        if 'not loaded' in answer:
                            if proc.poll() is not None:
                                raise RuntimeError(f'the server stopped with code {proc.returncode} during the walk')
                            if time.time() - began > 900:
                                raise RuntimeError(f'strip {n + 1} was not loaded after 900 s')
                            time.sleep(0.1)
                        else:
                            left.pop(0)
                    result['strips'].append(round(time.time() - began, 2))
                    console.run('forceload remove all')
                result['walk'] = round(sum(result['strips']), 1)
            try:
                console.run('stop')
            except (OSError, RuntimeError):
                pass
            proc.wait(timeout=300)
        finally:
            if proc.poll() is None:
                proc.kill()
                proc.wait()
    result.update(scan(srv / 'world', walked))
    return result


def region_files(world):
    regions = world / 'region'
    if (world / 'dimensions/minecraft/overworld/region').is_dir():
        regions = world / 'dimensions/minecraft/overworld/region'
    return sorted(regions.glob('*.mca'))


def scan(world, walked):
    """Finished chunks, road blocks and the mod's signposts in a saved world. Only the walked chunks count when there
    are any: the chunks round them are finished or not depending on timing."""
    chunks = roads = signs = 0
    for region in region_files(world):
        with region.open('rb') as stream:
            table = stream.read(4096)
            for start in range(0, len(table), 4):
                sector = int.from_bytes(table[start:start + 3], 'big')
                if not sector:
                    continue
                stream.seek(sector * 4096)
                size, compression = struct.unpack('>IB', stream.read(5))
                if compression != 2:
                    continue
                root = nbtlib.File.parse(io.BytesIO(zlib.decompress(stream.read(size - 1))))
                level = root['Level'] if 'Level' in root else root
                if 'Status' in level:
                    if not str(level['Status']).endswith('full'):
                        continue
                elif not level.get('TerrainPopulated'):   # 1.12.2
                    continue
                if walked and (int(level['xPos']), int(level['zPos'])) not in walked:
                    continue
                chunks += 1
                for entity in level.get('block_entities', level.get('TileEntities', [])):
                    if 'fourwinds' in str(entity).lower():
                        signs += 1
                for section in level.get('sections', level.get('Sections', [])):
                    roads += count_roads(section)
    return {'chunks': chunks, 'roads': roads, 'signs': signs}


def count_roads(section):
    if 'block_states' in section:
        palette, data = section['block_states'].get('palette', []), section['block_states'].get('data')
    elif 'Palette' in section:
        palette, data = section['Palette'], section.get('BlockStates')
    else:
        return 0   # 1.12.2 keeps numeric ids: only its signposts are counted
    names = [palette_entry(entry)[0] for entry in palette]
    wanted = {i for i, n in enumerate(names) if road(n)}
    if not wanted:
        return 0
    if len(names) == 1 or data is None:
        return 4096
    bits = max(4, (len(names) - 1).bit_length())
    per, mask, found = 64 // bits, (1 << bits) - 1, 0
    # Padding in the last word looks like palette entry zero, which may itself be a road.
    for i, word in enumerate(data):
        word = int(word) & 0xFFFFFFFFFFFFFFFF
        for slot in range(min(per, 4096 - i * per)):
            if (word >> (slot * bits)) & mask in wanted:
                found += 1
    return found


def problems(log):
    """Error lines of a server log, without times and numbers, so two runs can be compared."""
    lines = set()
    for line in log.read_text(encoding='utf8', errors='replace').splitlines():
        if PROBLEM.search(line):
            line = re.sub(r'^\[[^\]]*\] ?', '', line)
            lines.add(re.sub(r'\d+', '#', line.strip())[:240])
    return lines


def classes(path):
    with zipfile.ZipFile(path) as archive:
        return {i.filename: archive.read(i.filename) for i in archive.infolist() if i.filename.endswith('.class')}


def compare_classes(new, base):
    if base is None:
        return 'no last release'
    a, b = classes(base), classes(new)
    changed = sum(1 for name in a.keys() & b.keys() if a[name] != b[name])
    return f'{changed} changed, {len(b.keys() - a.keys())} new, {len(a.keys() - b.keys())} gone of {len(b)}'


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n\n')[0])
    parser.add_argument('--servers', nargs='+', required=True, help='folders holding server-<loader>-<minecraft> folders')
    parser.add_argument('--new', required=True, help='folder of the JARs to check, as package_release.py stages them')
    parser.add_argument('--base', help='folder of the last release JARs')
    parser.add_argument('--work', required=True, help='folder for server copies, logs and the report')
    parser.add_argument('--jdk', action='append', default=[], help='MAJOR=JAVA_HOME, for 8, 17, 21 and 25')
    parser.add_argument('--only', nargs='*', help='only servers whose folder name holds one of these, such as 1.16.5 or neo-tfc')
    parser.add_argument('--strips', type=int, default=STRIPS, help='strips to walk (default 20; fewer only to try the script)')
    parser.add_argument('--rammers', action='store_true', help='run the rammer check')
    parser.add_argument('--walk', action='store_true', help='time a walk without the mod, with the last release and with the new build')
    args = parser.parse_args()
    sys.stdout.reconfigure(errors='replace', line_buffering=True)
    jdks = {int(k): v for k, v in (item.split('=', 1) for item in args.jdk)}
    work = Path(args.work)
    (work / 'logs').mkdir(parents=True, exist_ok=True)
    results = work / 'results.jsonl'
    rows, failed = [], False
    for source, loader, tfc, mc in servers(args.servers, args.only):
        name = source.name[len('server-'):]
        new, base = jar(args.new, mc, loader), jar(args.base, mc, loader)
        row = {'server': name, 'jar': new.name if new else None, 'fail': [], 'warn': []}
        if new is None:
            continue
        print(f'== {name}: {new.name}', flush=True)
        row['classes'] = compare_classes(new, base)
        java = java_for(mc, jdks)
        try:
            if args.rammers and mc != '1.12.2':
                log = work / 'logs' / f'{name}-rammers.log'
                at = ['-Dfourwinds.rammerCheck.at=448,112'] if mc.startswith('26') else []
                run_twice(row, source, work, loader, mc, new, java, log,
                          extra_args=['-Dfourwinds.rammerCheck=true', '-Dfourwinds.rammerCheck.exit=true', *at])
                text = log.read_text(encoding='utf8', errors='replace')
                row['rammers'] = 'PASSED' if 'Rammer check: PASSED' in text else 'FAILED'
                if row['rammers'] != 'PASSED':
                    row['fail'].append('rammer check did not pass, see ' + log.name)
            if args.walk:
                runs = {}
                order = [('bare', None), ('base', base), ('new', new)] if base else [('bare', None), ('new', new)]
                for rnd in (1, 2):
                    for label, mod in order if rnd == 1 else [o for o in order if o[0] != 'bare'][::-1]:
                        log = work / 'logs' / f'{name}-{label}-{rnd}.log'
                        measured = run_twice(row, source, work, loader, mc, mod, java, log, walk=True, strips=args.strips)
                        measured['problems'] = problems(log)
                        print(f'   {label}: spawn {measured.get("spawn")} s, walk {measured.get("walk")} s, '
                              f'slowest strip {max(measured["strips"], default=None)} s, {measured["chunks"]} chunks, '
                              f'{measured["roads"]} road blocks, {measured["signs"]} signposts', flush=True)
                        runs.setdefault(label, []).append(measured)
                    if rnd == 1 and not (base and mc != '1.12.2' and runs['new'][0]['walk'] > SLOWER * runs['base'][0]['walk']):
                        break
                best = {label: min(found, key=lambda m: m.get('walk') or m.get('spawn') or 0) for label, found in runs.items()}
                for label, m in best.items():
                    row[label] = {k: v for k, v in m.items() if k != 'problems'}
                quiet = set().union(*(m['problems'] for m in runs['bare']))
                if base:
                    quiet |= set().union(*(m['problems'] for m in runs['base']))
                fresh = sorted(set().union(*(m['problems'] for m in runs['new'])) - quiet)
                ours = [line for line in fresh if re.search(r'fourwinds|four winds|roadworks', line, re.I)]
                if ours:
                    row['fail'].append(f'{len(ours)} new error lines from the mod: ' + ours[0])
                elif fresh:
                    row['warn'].append(f'{len(fresh)} new error lines: ' + fresh[0])
                n, b = best['new'], best.get('base')
                if b and n.get('walk') and b.get('walk') and n['walk'] > SLOWER * b['walk']:
                    row['warn'].append(f'walk {n["walk"]} s against {b["walk"]} s for the last release')
                if mc != '1.12.2' and n['roads'] <= best['bare']['roads'] and n['signs'] == 0:
                    row['warn'].append('no roads or signposts on the walk')
                if b and b['roads'] and abs(n['roads'] - b['roads']) > 0.05 * b['roads']:
                    row['warn'].append(f'{n["roads"]} road blocks against {b["roads"]} for the last release')
        except Exception as error:   # one broken server must not hide the others
            row['fail'].append(f'{type(error).__name__}: {error}')
        failed |= bool(row['fail'])
        verdict = 'FAIL' if row['fail'] else 'WARN' if row['warn'] else 'OK'
        row['verdict'] = verdict
        print(f'   {verdict}', *row['fail'], *row['warn'], sep='\n   ', flush=True)
        with results.open('a', encoding='utf8') as out:
            out.write(json.dumps(row, ensure_ascii=False) + '\n')
        rows.append(row)
    report(work / 'report.md', rows)
    sys.exit(1 if failed else 0)


def report(path, rows):
    def cell(row, label, key):
        value = row.get(label, {}).get(key)
        return '' if value is None else str(value)
    lines = ['| Server | Verdict | Rammers | Spawn s (none / last / new) | Walk s (none / last / new) | Slowest strip s (last / new) '
             '| Road blocks (none / last / new) | Signposts (last / new) | Classes against the last release |',
             '| --- | --- | --- | --- | --- | --- | --- | --- | --- |']
    for row in rows:
        slowest = ' / '.join(str(max(row.get(k, {}).get('strips') or [0]) or '') for k in ('base', 'new'))
        lines.append(f"| {row['server']} | {row['verdict']} | {row.get('rammers', '')} | "
                     f"{cell(row, 'bare', 'spawn')} / {cell(row, 'base', 'spawn')} / {cell(row, 'new', 'spawn')} | "
                     f"{cell(row, 'bare', 'walk')} / {cell(row, 'base', 'walk')} / {cell(row, 'new', 'walk')} | {slowest} | "
                     f"{cell(row, 'bare', 'roads')} / {cell(row, 'base', 'roads')} / {cell(row, 'new', 'roads')} | "
                     f"{cell(row, 'base', 'signs')} / {cell(row, 'new', 'signs')} | {row.get('classes', '')} |")
    notes = [f"- **{row['server']}**: " + '; '.join(row['fail'] + row['warn']) for row in rows if row['fail'] or row['warn']]
    path.write_text('\n'.join(lines + [''] + notes) + '\n', encoding='utf8')


if __name__ == '__main__':
    main()
