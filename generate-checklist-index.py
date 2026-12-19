#!/usr/bin/env python3
"""Generate the prepared checklist index from Checklists/.

Set the prepared order with a JSON array in Checklists/order.json.

[
  "C172-Hebrew-Normal.md",
  "C172-Hebrew-Emergency.md",
  "Example1.md",
  "Example2.md"
]

An order.json applies to the files and subfolders in its own directory.
The listed names appear first. Unlisted names follow alphabetically.
"""

import argparse
import json
from pathlib import Path
import shutil
import sys
from tempfile import TemporaryDirectory


CHECKLIST_EXTENSIONS = (".md", ".markdown", ".txt")
INFO_START = "<!-- flexiclist-info"
INFO_END = "-->"


def read_metadata(path):
    try:
        with path.open(encoding="utf-8-sig") as markdown:
            heading = next((line for line in markdown if line.strip()), "")
            title = heading[2:].strip()
            if not heading.startswith("# ") or not title:
                raise ValueError(f"{path} must start with a nonempty # title.")
            entry = {"filename": path.name, "title": title}
            first_line = next((line.strip() for line in markdown if line.strip()), "")
            if first_line == INFO_START:
                lines = []
                for line in markdown:
                    if line.strip() == INFO_END:
                        break
                    lines.append(line.rstrip("\n"))
                else:
                    raise ValueError(f"{path} has an unclosed Info block.")
                info = "\n".join(lines)
                if info:
                    entry["info"] = info
            return entry
    except UnicodeDecodeError as error:
        raise ValueError(f"{path} must contain UTF-8 Markdown.") from error


def apply_preferred_order(entries, order_file):
    if order_file.is_symlink():
        raise ValueError(f"{order_file} cannot be a symbolic link.")
    if not order_file.exists():
        return list(entries.values())
    try:
        names = json.loads(order_file.read_text(encoding="utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as error:
        raise ValueError(f"{order_file} must contain a JSON list of names.") from error
    if not isinstance(names, list) or not all(isinstance(name, str) and name for name in names):
        raise ValueError(f"{order_file} must contain a JSON list of names.")

    ordered = []
    for name in names:
        entry = entries.pop(name, None)
        if entry is None:
            print(f"Ignoring missing or repeated name {name!r} in {order_file}.",
                  file=sys.stderr)
        else:
            ordered.append(entry)
    ordered.extend(entries.values())
    return ordered


def read_directory(directory):
    entries = {}
    for path in sorted(directory.iterdir(), key=lambda path: (path.name.casefold(), path.name)):
        is_directory = path.is_dir()
        is_checklist = path.name.lower().endswith(CHECKLIST_EXTENSIONS)
        if not is_directory and not is_checklist:
            continue
        if path.is_symlink() or "\\" in path.name:
            raise ValueError(f"{path} must have a valid name and cannot be a symbolic link.")
        if is_directory:
            entries[path.name] = {"name": path.name, **read_directory(path)}
        elif path.is_file():
            entries[path.name] = read_metadata(path)

    folder = {"entries": apply_preferred_order(entries, directory / "order.json")}
    info_file = directory / "INFO"
    if info_file.is_symlink():
        raise ValueError(f"{info_file} cannot be a symbolic link.")
    if info_file.is_file():
        try:
            info = info_file.read_text(encoding="utf-8-sig").strip()
        except UnicodeDecodeError as error:
            raise ValueError(f"{info_file} must contain UTF-8 text.") from error
        if info:
            folder["info"] = info
    return folder


def checklist_paths(folder, directory=Path()):
    for entry in folder["entries"]:
        if "name" in entry:
            yield from checklist_paths(entry, directory / entry["name"])
        else:
            yield directory / entry["filename"], entry["title"]


def write_index(index, contents):
    index.parent.mkdir(parents=True, exist_ok=True)
    data = (json.dumps(contents, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    if not index.exists() or index.read_bytes() != data:
        with TemporaryDirectory(dir=index.parent, prefix=".index-") as temporary:
            replacement = Path(temporary) / index.name
            replacement.write_bytes(data)
            replacement.replace(index)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--publish-to", type=Path, metavar="DIRECTORY",
                        help="write the indexes and checklist files into a publication worktree")
    args = parser.parse_args()
    root = Path(__file__).resolve().parent
    source = root / "Checklists"
    catalog = read_directory(source)
    files = list(checklist_paths(catalog))
    output = args.publish_to or root / "build/prepared-checklists"
    write_index(output / "index.json", catalog)
    if args.publish_to is not None:
        destination = output / "Checklists"
        for relative_path, _ in files:
            target = destination / relative_path
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(source / relative_path, target)
        # Older app versions can open files directly under Checklists/.
        legacy_entries = [entry for entry in catalog["entries"] if "filename" in entry]
        write_index(destination / "index.json", legacy_entries)

    filename_width = max((len(str(path)) for path, _ in files), default=0)
    print("Generation")
    for path, title in files:
        print(f"    {str(path):<{filename_width}}    {title}")
    total = len(files)
    unit = "checklist" if total == 1 else "checklists"
    print(f"Total {total} {unit}")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError) as error:
        sys.exit(str(error))
