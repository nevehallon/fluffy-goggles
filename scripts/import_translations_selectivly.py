from __future__ import annotations

import argparse
import shutil
import sys
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path
from typing import Dict, Tuple, Optional

import xml.etree.ElementTree as ET
from xml.dom import minidom

# ---- Types ----
ResourceMap = Dict[str, ET.Element]


@dataclass
class MergeResult:
    file: Path
    strings_added: int = 0
    strings_updated: int = 0
    plurals_added: int = 0
    plurals_updated: int = 0
    arrays_added: int = 0
    arrays_updated: int = 0


# ---- Helpers ----
def pretty_xml(tree: ET.ElementTree) -> str:
    """Return pretty-printed XML string (with XML declaration)."""
    raw = ET.tostring(tree.getroot(), encoding="utf-8")
    parsed = minidom.parseString(raw)
    return parsed.toprettyxml(indent="    ", encoding="utf-8").decode("utf-8")


def backup_file(p: Path) -> Path:
    """Backup path p to p.<timestamp>.bak and return backup path."""
    stamp = datetime.utcnow().strftime("%Y%m%dT%H%M%SZ")
    backup = p.with_name(f"{p.name}.{stamp}.bak")
    shutil.copy2(p, backup)
    return backup


def load_tree(p: Path) -> ET.ElementTree:
    parser = ET.XMLParser(encoding="utf-8")
    return ET.parse(p, parser=parser)


def ensure_dir(p: Path) -> None:
    p.mkdir(parents=True, exist_ok=True)


def map_children_by_name(parent: ET.Element, tag: str) -> ResourceMap:
    """Map resource children by @name attribute for a given tag name or tag base (string/plurals/string-array)."""
    out: ResourceMap = {}
    for el in parent.findall(tag):
        name = el.get("name")
        if not name:
            continue
        out[name] = el
    return out


def merge_strings(src_root: ET.Element, tgt_root: ET.Element) -> Tuple[int, int]:
    src_map = map_children_by_name(src_root, "string")
    tgt_map = map_children_by_name(tgt_root, "string")

    updated = 0
    added = 0

    for name, src_el in src_map.items():
        tgt_el = tgt_map.get(name)
        if tgt_el is not None:
            # Replace text and attributes except name
            if (tgt_el.text or "").strip() != (src_el.text or "").strip() or tgt_el.attrib != src_el.attrib:
                tgt_el.text = src_el.text
                # copy attributes except name
                for k, v in src_el.attrib.items():
                    if k == "name":
                        continue
                    tgt_el.set(k, v)
                updated += 1
        else:
            # append a copy of element
            tgt_root.append(src_el)
            added += 1

    return added, updated


def merge_plurals(src_root: ET.Element, tgt_root: ET.Element) -> Tuple[int, int]:
    src_map = map_children_by_name(src_root, "plurals")
    tgt_map = map_children_by_name(tgt_root, "plurals")

    added = 0
    updated = 0

    for name, src_el in src_map.items():
        tgt_el = tgt_map.get(name)
        if tgt_el is None:
            tgt_root.append(src_el)
            added += 1
            continue

        # merge child <item quantity="...">
        src_items = {it.get("quantity"): it for it in src_el.findall("item")}
        tgt_items = {it.get("quantity"): it for it in tgt_el.findall("item")}

        changed = False
        for q, src_item in src_items.items():
            t_item = tgt_items.get(q)
            if t_item is not None:
                if (t_item.text or "").strip() != (src_item.text or "").strip():
                    t_item.text = src_item.text
                    changed = True
            else:
                tgt_el.append(src_item)
                changed = True
        if changed:
            updated += 1

    return added, updated


def merge_string_arrays(src_root: ET.Element, tgt_root: ET.Element) -> Tuple[int, int]:
    src_map = map_children_by_name(src_root, "string-array")
    tgt_map = map_children_by_name(tgt_root, "string-array")

    added = 0
    updated = 0

    for name, src_el in src_map.items():
        tgt_el = tgt_map.get(name)
        if tgt_el is None:
            tgt_root.append(src_el)
            added += 1
            continue

        # Merge by index: update existing items, append extras
        src_items = src_el.findall("item")
        tgt_items = tgt_el.findall("item")
        changed = False

        for idx, src_item in enumerate(src_items):
            if idx < len(tgt_items):
                if (tgt_items[idx].text or "").strip() != (src_item.text or "").strip():
                    tgt_items[idx].text = src_item.text
                    changed = True
            else:
                tgt_el.append(src_item)
                changed = True

        if changed:
            updated += 1

    return added, updated


# ---- Core merge logic ----
def merge_file(src_file: Path, tgt_file: Path, dry_run: bool = False) -> Optional[MergeResult]:
    if not src_file.exists():
        print(f"source file not found: {src_file}", file=sys.stderr)
        return None

    if not tgt_file.exists():
        # target missing: copy source as new file (safe behavior)
        print(f"Target missing; copying {src_file} -> {tgt_file}")
        if not dry_run:
            ensure_dir(tgt_file.parent)
            shutil.copy2(src_file, tgt_file)
        return MergeResult(file=tgt_file, strings_added=len(list(load_tree(src_file).getroot().findall("string"))))

    # Both exist: merge
    src_tree = load_tree(src_file)
    tgt_tree = load_tree(tgt_file)
    src_root = src_tree.getroot()
    tgt_root = tgt_tree.getroot()

    res = MergeResult(file=tgt_file)

    # merge strings
    s_added, s_updated = merge_strings(src_root, tgt_root)
    res.strings_added += s_added
    res.strings_updated += s_updated

    # merge plurals
    p_added, p_updated = merge_plurals(src_root, tgt_root)
    res.plurals_added += p_added
    res.plurals_updated += p_updated

    # merge arrays
    a_added, a_updated = merge_string_arrays(src_root, tgt_root)
    res.arrays_added += a_added
    res.arrays_updated += a_updated

    if dry_run:
        return res

    # backup then write file
    backup = backup_file(tgt_file)
    print(f"Backed up {tgt_file} -> {backup}")
    pretty = pretty_xml(tgt_tree)
    tgt_file.write_text(pretty, encoding="utf-8")
    return res


# ---- CLI ----
def find_values_dirs(base: Path) -> Dict[str, Path]:
    """Return mapping of folder name -> Path for directories that start with 'values'."""
    out: Dict[str, Path] = {}
    if not base.exists():
        return out
    for child in base.iterdir():
        if child.is_dir() and child.name.startswith("values"):
            out[child.name] = child
    return out


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Merge translations from source res/values* into module res/values* without replacing whole files."
    )
    parser.add_argument(
        "--source-res",
        "-s",
        type=Path,
        default=Path("src/main/res"),
        help="Source res directory (where plugin wrote translations). Default: src/main/res",
    )
    parser.add_argument(
        "--target-res",
        "-t",
        type=Path,
        default=Path("app/src/main/res"),
        help="Target module res directory. Default: app/src/main/res",
    )
    parser.add_argument("--dry-run", action="store_true", help="Show what would change without writing files.")
    args = parser.parse_args(argv)

    src_base = args.source_res
    tgt_base = args.target_res

    src_dirs = find_values_dirs(src_base)
    if not src_dirs:
        print(f"No values* directories found in {src_base}", file=sys.stderr)
        return 2

    total = MergeResult(file=Path("<summary>"))
    for dir_name, src_dir in src_dirs.items():
        src_file = src_dir / "strings.xml"
        tgt_dir = tgt_base / dir_name
        tgt_file = tgt_dir / "strings.xml"

        print(f"Processing {src_file} -> {tgt_file}")
        res = merge_file(src_file, tgt_file, dry_run=args.dry_run)
        if res is None:
            continue
        total.strings_added += res.strings_added
        total.strings_updated += res.strings_updated
        total.plurals_added += res.plurals_added
        total.plurals_updated += res.plurals_updated
        total.arrays_added += res.arrays_added
        total.arrays_updated += res.arrays_updated

    # summary
    print("Merge summary:")
    print(f"  strings added:   {total.strings_added}")
    print(f"  strings updated: {total.strings_updated}")
    print(f"  plurals added:   {total.plurals_added}")
    print(f"  plurals updated: {total.plurals_updated}")
    print(f"  arrays added:    {total.arrays_added}")
    print(f"  arrays updated:  {total.arrays_updated}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
