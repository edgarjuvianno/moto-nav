#!/usr/bin/env python3
"""Replace the OM Indonesia mwms with per-province mwms for faster long car routes.

Steps (run in order, see README.md):
  tools      build Release generator tools and the Python venv (once)
  plan       download the OSM extract and split the OM regions into provinces (and parts)
  generate   generate the mwms of the plan
  apply      write the plan's borders, countries, names and packed polygons into data/
  apk        build the fdroid release APK with the new data/
  release    collect the mwms and the APK for a GitHub release
             --maps-only: new mwms of the same split, no APK (release maps-YYMMDD + maps/latest.json)
  clean      delete the large intermediate files
"""

import argparse
import datetime
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[2]
DATA = REPO / "data"
OM = HERE / "om"
BUILD = REPO / "build-moto-release"
TOOLS = ["generator_tool", "mwm_diff_tool", "world_roads_builder_tool"]
COUNTRY = "Indonesia"
# Next to the repo: the generator work folder, and where earlier releases were kept.
WORK_DIR = "~/Documents/private-projects/moto-nav-maps"
RELEASE_DIR = "~/Documents/private-projects/moto-nav-release"
# generate --batch: province ISO 3166-2 suffixes per island group.
ISLANDS = {
    "sumatra": ["AC", "SU", "SB", "RI", "KR", "JA", "SS", "BB", "BE", "LA"],
    "jawa": ["JK", "BT", "JB", "JT", "YO", "JI"],
    "nusa-tenggara": ["BA", "NB", "NT"],
    "kalimantan": ["KB", "KT", "KS", "KI", "KU"],
    "sulawesi": ["SA", "ST", "SN", "SG", "GO", "SR"],
    "maluku": ["MA", "MU"],
    "papua": ["PA", "PB", "PD", "PT", "PE", "PS"],
}
# Packed polygons are inflated (degrees, ~200 m): pieces cut by straight lines have bounding rects that only
# touch, and the router would not treat them as neighbours.
PACKED_INFLATE_DEG = 0.002
# Pieces overlapping by less than this (degrees², ~0.1 km²) only share a border.
MIN_OVERLAP_DEG2 = 1e-5


def run(cmd, **kw):
    print("+", " ".join(str(c) for c in cmd), flush=True)
    subprocess.run([str(c) for c in cmd], check=True, **kw)


def log(msg):
    print(msg, flush=True)


def config():
    return json.loads((HERE / "indonesia.json").read_text())


def work_dir(args):
    return Path(args.work).expanduser().resolve()


def venv_python(work):
    return work / "venv" / "bin" / "python"


def ensure_venv(work):
    """Re-runs this script with the venv interpreter (shapely, numpy, osmium)."""
    py = venv_python(work)
    if not py.exists():
        sys.exit(f"No venv in {work}. Run: {sys.argv[0]} tools")
    if Path(sys.prefix).resolve() != (work / "venv").resolve():
        os.execv(str(py), [str(py), *sys.argv])


def load_plan(work):
    path = work / "plan" / "plan.json"
    if not path.exists():
        sys.exit(f"{path} not found. Run: {sys.argv[0]} plan")
    return json.loads(path.read_text(encoding="utf-8"))


def pbf_path(work):
    return work / "pbf" / config()["pbf_url"].rsplit("/", 1)[1]


# --- .poly files --------------------------------------------------------------------------------


def read_geometry(path):
    from shapely.geometry import Polygon
    from shapely.ops import unary_union

    lines = Path(path).read_text().splitlines()
    outers, holes, i = [], [], 1
    while i < len(lines):
        header = lines[i].strip()
        i += 1
        if header in ("", "END"):
            continue
        ring = []
        while lines[i].strip() != "END":
            x, y = map(float, lines[i].split())
            ring.append((x, y))
            i += 1
        i += 1
        (holes if header.startswith("!") else outers).append(Polygon(ring))
    geom = unary_union(outers).buffer(0)
    return geom.difference(unary_union(holes)) if holes else geom


def write_poly(path, name, geom):
    from shapely.geometry import Polygon

    parts = [g for g in getattr(geom, "geoms", [geom]) if isinstance(g, Polygon) and not g.is_empty]
    lines, k = [name], 0
    for part in parts:
        for ring, hole in [(part.exterior, False)] + [(r, True) for r in part.interiors]:
            k += 1
            lines.append(f"!{k}" if hole else str(k))
            lines += [f"\t{x:.7f}\t{y:.7f}" for x, y in ring.coords]
            lines.append("END")
    lines.append("END")
    Path(path).write_text("\n".join(lines) + "\n")


PRIVATE_H = REPO / "private.h"
# Pointer the app reads to find the newest maps-only release.
LATEST_JSON = REPO / "maps" / "latest.json"
TAG_RE = re.compile(r'^#define MOTO_MAPS_TAG "([^"]*)"$', re.M)
BUILD_GRADLE = REPO / "android/app/build.gradle"
VERSION_RE = re.compile(r"findProperty\('motoVersion'\) \?: '([^']+)'")


def release_tag():
    """GitHub release tag of the app version in build.gradle, e.g. v1.7.2."""
    found = VERSION_RE.search(BUILD_GRADLE.read_text())
    if not found:
        sys.exit(f"motoVersion not found in {BUILD_GRADLE}")
    return f"v{found.group(1)}"


def maps_tag():
    """Release tag the app downloads the Indonesia maps from."""
    found = TAG_RE.search(PRIVATE_H.read_text())
    if not found:
        sys.exit(f"MOTO_MAPS_TAG not found in {PRIVATE_H}")
    return found.group(1)


def set_maps_tag(tag):
    text = PRIVATE_H.read_text()
    PRIVATE_H.write_text(TAG_RE.sub(f'#define MOTO_MAPS_TAG "{tag}"', text, count=1))


# --- data/ updates ------------------------------------------------------------------------------


def find_node(node, node_id):
    if node.get("id") == node_id:
        return node
    for child in node.get("g", []):
        found = find_node(child, node_id)
        if found:
            return found
    return None


def replaced_ids(data, plan):
    """OM regions of the plan plus pieces of a previous apply that replaced them."""
    doc = json.loads((data / "countries.json").read_text(encoding="utf-8"))
    group = find_node(doc, COUNTRY)
    ids = set(plan["om_regions"])
    ids |= {c["id"] for c in group["g"] if set(c.get("old", [])) & set(plan["om_regions"])}
    return ids


def released_pieces(data):
    """Borders of the pieces in a data/ directory: the Indonesia maps that are not OM regions."""
    om = {r["id"] for r in json.loads((OM / "regions.json").read_text(encoding="utf-8"))}
    group = find_node(json.loads((data / "countries.json").read_text(encoding="utf-8")), COUNTRY)
    pieces = {}
    for c in group["g"]:
        poly = data / "borders" / f"{c['id']}.poly"
        if c["id"] not in om and "g" not in c and poly.exists():
            pieces[c["id"]] = read_geometry(poly)
    return pieces


def old_maps(plan, previous, generated_borders):
    """For each piece, the maps it replaces: its OM region and the released pieces it overlaps, so an app
    with older maps offers all their replacements as an update (see Storage::HasObsoleteOldMap())."""
    ids = {p["id"] for p in plan["pieces"]}
    olds = {}
    for p in plan["pieces"]:
        geom = read_geometry(generated_borders / f"{p['id']}.poly")
        overlapping = sorted(pid for pid, g in previous.items()
                             if pid not in ids and g.intersection(geom).area > MIN_OVERLAP_DEG2)
        olds[p["id"]] = [p["old"]] + overlapping
    return olds


def update_data(data, plan, sizes, generated_borders):
    """Replaces the planned OM regions by the plan pieces in a data/ directory."""
    removed = replaced_ids(data, plan)
    pieces = plan["pieces"]
    olds = old_maps(plan, released_pieces(data), generated_borders)

    for rid in removed:
        poly = data / "borders" / f"{rid}.poly"
        if poly.exists():
            poly.unlink()
    for p in pieces:
        shutil.copy(generated_borders / f"{p['id']}.poly", data / "borders" / f"{p['id']}.poly")

    path = data / "hierarchy.txt"
    lines = path.read_text(encoding="utf-8").split("\n")
    at = next(i for i, l in enumerate(lines) if l.split(";")[0] == COUNTRY) + 1
    lines = [l for l in lines if l.strip().split(";")[0] not in removed]
    lines[at:at] = [f" {p['id']};{p['wikidata']}" for p in pieces]
    path.write_text("\n".join(lines), encoding="utf-8")

    path = data / "countries.json"
    doc = json.loads(path.read_text(encoding="utf-8"))
    group = find_node(doc, COUNTRY)
    kept = [c for c in group["g"] if c["id"] not in removed]
    new = []
    for p in pieces:
        size = sizes.get(p["id"], {"s": 0, "h": ""})
        new.append({"id": p["id"], "old": olds[p["id"]], "affiliations": [COUNTRY, p["province"]],
                    "s": size["s"], "h": size["h"]})
    group["g"] = kept + new
    path.write_text(json.dumps(doc, indent=1, ensure_ascii=False), encoding="utf-8")
    return removed


def update_names(plan, removed):
    """Adds display names of the pieces; OM region names stay for outdated maps."""
    om = set(plan["om_regions"])
    for lang, key in (("id", "name_id"), ("en", "name_en")):
        path = DATA / "countries-strings" / f"{lang}.json" / "localize.json"
        lines = path.read_text(encoding="utf-8").split("\n")

        def key_of(line):
            return line.split('"')[1] if line.startswith('"') else None

        drop = (removed - om) | {p["id"] for p in plan["pieces"]}
        lines = [l for l in lines if key_of(l) not in drop and (key_of(l) or "").removesuffix(" Description") not in drop]
        at = next(i for i, l in enumerate(lines) if key_of(l) == COUNTRY)
        sep = lines[at][len(COUNTRY) + 2:].split('"')[0]
        lines[at + 1:at + 1] = [f'"{p["id"]}"{sep}"{p[key]}",' for p in plan["pieces"]]
        text = "\n".join(lines)
        json.loads(text)
        path.write_text(text, encoding="utf-8")


class Container:
    """coding/files_container: uint64 offset of a table of (tag, offset, size) sorted by tag."""

    @staticmethod
    def varuint(b, i):
        r = shift = 0
        while True:
            x = b[i]
            i += 1
            r |= (x & 0x7F) << shift
            shift += 7
            if x < 0x80:
                return r, i

    @staticmethod
    def put_varuint(n):
        out = bytearray()
        while True:
            if n < 0x80:
                out.append(n)
                return bytes(out)
            out.append(n & 0x7F | 0x80)
            n >>= 7

    @classmethod
    def read(cls, path):
        b = Path(path).read_bytes()
        i = int.from_bytes(b[:8], "little")
        n, i = cls.varuint(b, i)
        sections = {}
        for _ in range(n):
            length, i = cls.varuint(b, i)
            tag = b[i:i + length].decode()
            i += length
            offset, i = cls.varuint(b, i)
            size, i = cls.varuint(b, i)
            sections[tag] = b[offset:offset + size]
        return sections

    @classmethod
    def write(cls, path, sections):
        body = bytearray(8)
        table = []
        for tag, data in sections.items():
            body += bytes(-len(body) % 8)
            table.append((tag, len(body), len(data)))
            body += data
        toc = bytearray(cls.put_varuint(len(table)))
        for tag, offset, size in sorted(table):
            name = tag.encode()
            toc += cls.put_varuint(len(name)) + name + cls.put_varuint(offset) + cls.put_varuint(size)
        body[:8] = len(body).to_bytes(8, "little")
        Path(path).write_bytes(bytes(body + toc))


def packed_regions(sections):
    """Regions of a packed_polygons.bin as (name, raw CountryDef, polygons, triangles)."""
    info = sections["info"]
    n, i = Container.varuint(info, 0)
    regions = []
    for index in range(n):
        start = i
        length, i = Container.varuint(info, i)
        name = info[i:i + length].decode()
        i += length
        for _ in range(2):  # rect corners
            _, i = Container.varuint(info, i)
        regions.append((name, info[start:i], sections[str(index)], sections.get(f"t{index}")))
    return regions


def pack_polygons(work, plan, data, removed):
    """Replaces the |removed| regions of a data/ packed_polygons.bin by the plan pieces. The other regions are
    copied as they are: the OM file has rects for regions across the antimeridian and triangles that the
    generator here doesn't produce."""
    from shapely.geometry import JOIN_STYLE

    with tempfile.TemporaryDirectory(dir=work) as tmp:
        borders = Path(tmp) / "borders"
        borders.mkdir()
        for p in plan["pieces"]:
            write_poly(borders / f"{p['id']}.poly", p["id"],
                       read_geometry(data / "borders" / f"{p['id']}.poly").buffer(PACKED_INFLATE_DEG,
                                                                                  join_style=JOIN_STYLE.mitre))
        run([BUILD / "generator_tool", f"--data_path={tmp}", f"--user_resource_path={data}",
             "--generate_packed_borders"], stdout=subprocess.DEVNULL)
        pieces = packed_regions(Container.read(Path(tmp) / "packed_polygons.bin"))

    path = data / "packed_polygons.bin"
    replaced = set(removed) | {p["id"] for p in plan["pieces"]}
    regions = [r for r in packed_regions(Container.read(path)) if r[0] not in replaced] + pieces
    if any(r[3] is None for r in regions) and any(r[3] is not None for r in regions):
        sys.exit(f"{path}: some regions have triangles and some don't")
    sections = {}
    for index, (_, _, polygons, triangles) in enumerate(regions):
        sections[str(index)] = polygons
        if triangles is not None:
            sections[f"t{index}"] = triangles
    sections["info"] = Container.put_varuint(len(regions)) + b"".join(r[1] for r in regions)
    Container.write(path, sections)


# --- commands -----------------------------------------------------------------------------------


def cmd_tools(args):
    work = work_dir(args)
    work.mkdir(parents=True, exist_ok=True)
    if not (BUILD / "build.ninja").exists():
        run(["cmake", "--preset", "release", "-B", BUILD], cwd=REPO)
    run(["cmake", "--build", BUILD, "--target", *TOOLS], cwd=REPO)
    if not venv_python(work).exists():
        run([sys.executable, "-m", "venv", work / "venv"])
    run([venv_python(work), "-m", "pip", "install", "-q", "-r",
         REPO / "tools/python/maps_generator/requirements_dev.txt", "shapely>=2.1", "osmium>=4"],
        cwd=REPO / "tools/python/maps_generator")


def fetch_pbf(work, refresh):
    pbf = pbf_path(work)
    pbf.parent.mkdir(parents=True, exist_ok=True)
    if refresh or not pbf.exists():
        run(["curl", "-L", "--fail", "-o", pbf, config()["pbf_url"]])
    return pbf


def file_hash(path, algo):
    h = hashlib.new(algo)
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 24), b""):
            h.update(chunk)
    return h.hexdigest()


def write_md5(pbf):
    """The generator checks the extract against <pbf>.md5."""
    md5 = Path(f"{pbf}.md5")
    if not md5.exists() or md5.stat().st_mtime < pbf.stat().st_mtime:
        md5.write_text(f"{file_hash(pbf, 'md5')}  {pbf.name}\n")


def cmd_plan(args):
    work = work_dir(args)
    ensure_venv(work)
    sys.path.insert(0, str(HERE))
    import plan as planner

    cfg = config()
    pbf = Path(args.pbf).resolve() if args.pbf else fetch_pbf(work, args.refresh_pbf)
    only = set(args.regions.split(",")) if args.regions else None
    limits = {k: getattr(args, k) or cfg[k] for k in ("max_mb", "min_km", "max_km", "min_mb")}
    plan = planner.make_plan(pbf, OM, work / "plan", cfg["iso_prefix"], limits, only, released_pieces(DATA),
                             read_geometry, write_poly, log)
    # A custom extract is kept by path; the downloaded one lives in the work folder, which may move.
    plan["pbf"] = str(pbf) if args.pbf else None
    (work / "plan" / "plan.json").write_text(json.dumps(plan, indent=1, ensure_ascii=False), encoding="utf-8")
    log(f"\n{'id':40} {'old':26} {'est MB':>7} {'km':>5}  name")
    for p in plan["pieces"]:
        log(f"{p['id']:40} {p['old']:26} {p['est_mb']:7.1f} {p['extent_km']:5}  {p['name_id']}")
    log(f"\n{len(plan['pieces'])} pieces. Map: {work / 'plan' / 'plan.geojson'} (e.g. geojson.io)")
    log(f"Next: {sys.argv[0]} generate")


def write_ini(work, pbf):
    ini = work / "map_generator.ini"
    ini.write_text(f"""[Developer]
OMIM_PATH: {REPO}
BUILD_PATH: {BUILD}

[Main]
DEBUG: 0
MAIN_OUT_PATH: {work / 'build'}

[Generator tool]
USER_RESOURCE_PATH: {work / 'resources'}
THREADS_COUNT_FEATURES_STAGE: 0

[Osm tools]
OSM_TOOLS_PATH: {work / 'osmctools'}
OSM_TOOLS_SRC_PATH: ${{Developer:OMIM_PATH}}/tools/osmctools

[Logging]
LOG_FILE_PATH: ${{Main:MAIN_OUT_PATH}}/generation.log

[External]
PLANET_URL: file://{pbf}
PLANET_MD5_URL: ${{External:PLANET_URL}}.md5
NEED_BUILD_WORLD_ROADS: false

[Stages]
NEED_PLANET_UPDATE: 0
DATA_ARCHIVE_DIR: ${{Generator tool:USER_RESOURCE_PATH}}
DIFF_VERSION_DEPTH: 2

[Common]
THREADS_COUNT: 0

[Stats]
STATS_TYPES_CONFIG: ${{Developer:OMIM_PATH}}/tools/python/maps_generator/var/etc/stats_types_config.txt
""")
    return ini


def latest_build(work):
    builds = sorted(p for p in (work / "build").glob("20*") if p.is_dir())
    if not builds:
        sys.exit(f"No generator build in {work / 'build'}")
    return builds[-1]


def link_or_copy(src, dst_dir, name=None):
    dst = Path(dst_dir) / (name or Path(src).name)
    if dst.exists():
        dst.unlink()
    try:
        os.link(src, dst)
    except OSError:
        shutil.copy(src, dst)


def generator_cmd(work, ini, pieces, order, skip, extra=()):
    return [venv_python(work), "-m", "maps_generator", "--config", ini,
            "--countries=" + ",".join(p["id"] for p in pieces), "--skip=" + ",".join(skip), f"--order={order}",
            *extra]


def cmd_generate(args):
    work = work_dir(args)
    ensure_venv(work)
    missing = [t for t in TOOLS if not (BUILD / t).exists()]
    if missing:
        sys.exit(f"Missing {missing} in {BUILD}. Run: {sys.argv[0]} tools")
    plan = load_plan(work)
    pieces = sorted(plan["pieces"], key=lambda p: -p["est_mb"])
    batch = pieces
    if args.batch:
        isos = ISLANDS[args.batch]
        batch = [p for p in pieces if p["iso"] in isos]
    if plan.get("pbf"):
        pbf = Path(plan["pbf"])
        if args.refresh_pbf:
            sys.exit(f"The plan uses {pbf}; replace that file yourself")
    else:
        pbf = fetch_pbf(work, args.refresh_pbf)
    if args.refresh_pbf and (work / "build").exists():
        # Features of the old extract must not be reused by the next batches.
        shutil.rmtree(work / "build")
    write_md5(pbf)
    order = work / "order.txt"
    order.write_text("".join(f"{p['id']}\t{int(p['est_mb'] * 10) + 1}\n" for p in pieces))
    ini = write_ini(work, pbf)
    skip = ["Coastline", "MwmDiffs"]
    # Marks a build whose Features stage ran for all pieces; batches then only run the per-mwm stages.
    features = work / "build" / "features_done"

    def prepare_resources():
        resources = work / "resources"
        if resources.exists():
            shutil.rmtree(resources)
        shutil.copytree(DATA, resources)
        removed = update_data(resources, plan, {}, work / "plan" / "borders")
        pack_polygons(work, plan, resources, removed)
        # A fresh Features run starts a new build: drop failed or old ones, they take several GB.
        if (work / "build").exists():
            shutil.rmtree(work / "build")

    if not args.batch:
        if not args.resume:
            prepare_resources()
        extra = ["-c", latest_build(work).name] if args.resume else []
        run(generator_cmd(work, ini, pieces, order, skip, extra), cwd=REPO / "tools/python")
    else:
        if not features.exists():
            if not args.resume:
                prepare_resources()
            extra = ["-c", latest_build(work).name] if args.resume else []
            run(generator_cmd(work, ini, pieces, order, skip + ["Mwm", "CountriesTxt", "Statistics", "Cleanup"],
                              extra), cwd=REPO / "tools/python")
            features.write_text(latest_build(work).name)
        build = features.read_text().strip()
        # Cleanup deletes intermediate files that later batches still need; "clean" removes them at the end.
        extra = ["-c", build] if args.resume else ["-c", build, "--from_stage", "Mwm"]
        run(generator_cmd(work, ini, batch, order, skip + ["Cleanup"], extra), cwd=REPO / "tools/python")

    version = next(p for p in latest_build(work).iterdir() if p.is_dir() and p.name.isdigit())
    maps = work / "maps"
    maps.mkdir(exist_ok=True)
    for p in batch:
        link_or_copy(version / f"{p['id']}.mwm", maps)
    link_or_copy(version / "countries.json", maps)
    done = {p["id"] for p in pieces if (maps / f"{p['id']}.mwm").exists()}
    size = sum((maps / f"{p['id']}.mwm").stat().st_size for p in batch)
    log(f"\nDone: {len(batch)} mwms ({size / 1e6:.0f} MB) in {maps}")
    todo = sorted({name for name, isos in ISLANDS.items() for p in pieces if p["iso"] in isos and p["id"] not in done})
    if todo:
        log(f"Batches left: {', '.join(todo)}  ({sys.argv[0]} generate --batch <name>)")
    else:
        log(f"All {len(pieces)} mwms generated. Next: {sys.argv[0]} apply   (then {sys.argv[0]} clean)")


def cmd_apply(args):
    work = work_dir(args)
    tag = release_tag()
    if subprocess.run(["git", "rev-parse", "-q", "--verify", f"refs/tags/{tag}"], cwd=REPO,
                      capture_output=True).returncode == 0:
        sys.exit(f"{tag} is already released. Bump motoVersion in {BUILD_GRADLE} first: new maps need a new release.")
    ensure_venv(work)
    plan = load_plan(work)
    generated = work / "maps" / "countries.json"
    if not generated.exists():
        sys.exit(f"{generated} not found. Run: {sys.argv[0]} generate")
    sizes = {}

    def collect(node):
        if "s" in node:
            sizes[node["id"]] = {"s": node["s"], "h": node["h"]}
        for child in node.get("g", []):
            collect(child)

    generated_doc = json.loads(generated.read_text(encoding="utf-8"))
    collect(generated_doc)
    missing = [p["id"] for p in plan["pieces"] if p["id"] not in sizes]
    if missing:
        sys.exit(f"{missing} not found in {generated}")
    removed = update_data(DATA, plan, sizes, work / "plan" / "borders")
    update_names(plan, removed)
    pack_polygons(work, plan, DATA, removed)
    # The maps ship with the next app release; older apps keep downloading the maps of their own release.
    tag = release_tag()
    set_maps_tag(tag)
    log(f"\nUpdated data/ and MOTO_MAPS_TAG ({tag}) in private.h (review: git status data/ private.h).")
    log(f"Next: {sys.argv[0]} apk")


def cmd_apk(args):
    run(["./gradlew", "assembleFdroidRelease", "-Parm64", "-q"], cwd=REPO / "android")
    apk = max((REPO / "android/app/build/outputs/apk/fdroid/release").glob("*.apk"), key=lambda p: p.stat().st_mtime)
    log(f"APK: {apk}\nNext: {sys.argv[0]} release")


def app_version():
    return release_tag()[1:]


def maps_only_release(args):
    """Publishes new mwms of the current split without an APK. The release carries countries.json with the new
    sizes and hashes, its maps version and its own tag, which the app reads to download the mwms from it.
    The data version "v" stays: a changed size already marks an Indonesia mwm as out of date, and a new "v"
    would also mark the World mwms in the APK."""
    work = work_dir(args)
    tag = args.tag or "maps-" + datetime.date.today().strftime("%y%m%d")
    generated = json.loads((work / "maps" / "countries.json").read_text(encoding="utf-8"))
    sizes = {}

    def collect(node):
        if "s" in node:
            sizes[node["id"]] = {"s": node["s"], "h": node["h"]}
        for child in node.get("g", []):
            collect(child)

    collect(generated)
    path = DATA / "countries.json"
    doc = json.loads(path.read_text(encoding="utf-8"))
    if generated["v"] <= doc.get("moto_maps_v", 0):
        sys.exit(f"Generated maps version {generated['v']} is not newer than data/countries.json "
                 f"({doc['moto_maps_v']})")
    pieces = find_node(doc, COUNTRY)["g"]
    missing = [c["id"] for c in pieces if c["id"] not in sizes]
    if missing:
        sys.exit(f"{missing} not generated: a maps-only release keeps the split, run generate for all pieces")
    for c in pieces:
        c.update(sizes[c["id"]])
    doc["moto_maps_v"] = generated["v"]
    doc["moto_maps_tag"] = tag

    out = Path(args.release_dir).expanduser().resolve() / tag
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    for c in pieces:
        link_or_copy(work / "maps" / f"{c['id']}.mwm", out)
    text = json.dumps(doc, indent=1, ensure_ascii=False)
    (out / "countries.json").write_text(text, encoding="utf-8")
    sums = [f"{file_hash(f, 'sha256')}  {f.name}" for f in sorted(out.iterdir())]
    (out / "SHA256SUMS").write_text("\n".join(sums) + "\n")

    # The next APK ships the same data; MOTO_MAPS_TAG stays only as a fallback for data without moto_maps_tag.
    path.write_text(text, encoding="utf-8")
    set_maps_tag(tag)
    LATEST_JSON.parent.mkdir(exist_ok=True)
    latest = {"version": doc["moto_maps_v"], "tag": tag, "min_app": args.min_app or app_version(),
              "countries_sha256": file_hash(out / "countries.json", "sha256")}
    LATEST_JSON.write_text(json.dumps(latest, indent=1) + "\n", encoding="utf-8")

    total = sum(f.stat().st_size for f in out.iterdir())
    log(f"Maps-only release files ({total / 1e6:.0f} MB, version {doc['moto_maps_v']}) in {out}")
    log(f"Updated data/countries.json, MOTO_MAPS_TAG and {LATEST_JSON.relative_to(REPO)}")
    # latest.json must not point at a release that is not published yet.
    log(f"1. gh release create {tag} {out}/* --latest=false --title {tag} --notes 'Indonesia maps {doc['moto_maps_v']}'")
    log(f"2. then commit and push data/countries.json private.h {LATEST_JSON.relative_to(REPO)}")


def cmd_release(args):
    if args.maps_only:
        return maps_only_release(args)
    work = work_dir(args)
    apks = list((REPO / "android/app/build/outputs/apk/fdroid/release").glob("*.apk"))
    if not apks:
        sys.exit(f"No APK. Run: {sys.argv[0]} apk")
    apk = max(apks, key=lambda p: p.stat().st_mtime)
    newest = max(p.stat().st_mtime for p in (DATA / "countries.json", PRIVATE_H, BUILD_GRADLE))
    if apk.stat().st_mtime < newest:
        sys.exit(f"{apk.name} is older than data/countries.json, private.h or build.gradle. Run: {sys.argv[0]} apk")
    tag = release_tag()
    # A release carries the maps only when this app version introduced them (MOTO_MAPS_TAG); later app-only
    # releases keep downloading them from that release.
    files = [apk]
    if maps_tag() == tag:
        plan = load_plan(work)
        files += [work / "maps" / f"{p['id']}.mwm" for p in plan["pieces"]]
    out = Path(args.release_dir).expanduser().resolve() / tag
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    link_or_copy(apk, out, f"MotoNav-{tag}-arm64.apk")
    for f in files[1:]:
        link_or_copy(f, out)
    sums = [f"{file_hash(f, 'sha256')}  {f.name}" for f in sorted(out.iterdir())]
    (out / "SHA256SUMS").write_text("\n".join(sums) + "\n")
    total = sum(f.stat().st_size for f in out.iterdir())
    maps_note = "with the Indonesia maps" if len(files) > 1 else f"APK only, maps stay in {maps_tag()}"
    log(f"Release files ({total / 1e6:.0f} MB, {maps_note}) in {out}")
    log(f"APK SHA-256 (for the release notes): {file_hash(out / f'MotoNav-{tag}-arm64.apk', 'sha256')}")
    # Never replace or delete the maps of a published release: apps built for it check the downloaded
    # size against their own countries.json.
    log(f"Publish with: gh release create {tag} {out}/*")


def cmd_clean(args):
    work = work_dir(args)
    targets = [work / "build", work / "resources"]
    if args.pbf:
        targets += [pbf_path(work), Path(f"{pbf_path(work)}.md5"), work / "osm_cache.pkl"]
    for t in targets:
        if t.is_dir():
            shutil.rmtree(t)
        elif t.exists():
            t.unlink()
        else:
            continue
        log(f"deleted {t}")
    log(f"Kept {work / 'maps'} and {work / 'plan'}")


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--work", default=os.environ.get("MOTO_MAPS_WORK", WORK_DIR),
                   help=f"Work directory for downloads and builds (default: {WORK_DIR} or $MOTO_MAPS_WORK)")
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("tools").set_defaults(fn=cmd_tools)
    pl = sub.add_parser("plan")
    pl.add_argument("--pbf", help="Use this OSM extract instead of downloading pbf_url")
    pl.add_argument("--refresh-pbf", action="store_true", help="Download the OSM extract again")
    pl.add_argument("--regions", help="Only these OM regions, comma separated (for testing)")
    pl.add_argument("--max-mb", type=float, help="Cut provinces estimated above this mwm size")
    pl.add_argument("--min-km", type=float, help="Never cut provinces smaller than this")
    pl.add_argument("--max-km", type=float, help="Cut provinces whose land is longer than this")
    pl.add_argument("--min-mb", type=float, help="...unless their estimated mwm is below this")
    pl.set_defaults(fn=cmd_plan)
    g = sub.add_parser("generate")
    g.add_argument("--batch", choices=sorted(ISLANDS), help="Only the pieces of this island group; the first "
                   "batch also prepares the OSM features of all pieces")
    g.add_argument("--resume", action="store_true", help="Continue the last build from its failed stage")
    g.add_argument("--refresh-pbf", action="store_true",
                   help="Download a fresh OSM extract first; the plan (province borders) stays the same")
    g.set_defaults(fn=cmd_generate)
    sub.add_parser("apply").set_defaults(fn=cmd_apply)
    sub.add_parser("apk").set_defaults(fn=cmd_apk)
    r = sub.add_parser("release")
    r.add_argument("--release-dir", default=os.environ.get("MOTO_RELEASE_DIR", RELEASE_DIR),
                   help=f"Where the <tag> folder is made (default: {RELEASE_DIR} or $MOTO_RELEASE_DIR)")
    r.add_argument("--maps-only", action="store_true", help="New mwms of the same split, no APK")
    r.add_argument("--tag", help="Maps-only release tag (default: maps-YYMMDD of today)")
    r.add_argument("--min-app", help="Oldest app version that may use these maps (default: motoVersion)")
    r.set_defaults(fn=cmd_release)
    c = sub.add_parser("clean")
    c.add_argument("--pbf", action="store_true", help="Also delete the downloaded OSM extract")
    c.set_defaults(fn=cmd_clean)
    args = p.parse_args()
    args.fn(args)


if __name__ == "__main__":
    main()
