#!/usr/bin/env python3
"""Regenerate the prepared checklist index from local Markdown files.

Set the prepared order with a JSON array in Checklists/order.json.

[
  "C172-Hebrew-Normal.md",
  "C172-Hebrew-Emergency.md",
  "Example1.md",
  "Example2.md"
]

The listed checklists appear first, in that order. Unlisted files follow
alphabetically.
"""

import json
from pathlib import Path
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
                raise ValueError(f"{path.name} must start with a nonempty # title.")
            entry = {"filename": path.name, "title": title}
            first_line = next((line.strip() for line in markdown if line.strip()), "")
            if first_line == INFO_START:
                lines = []
                for line in markdown:
                    if line.strip() == INFO_END:
                        break
                    lines.append(line.rstrip("\n"))
                else:
                    raise ValueError(f"{path.name} has an unclosed Info block.")
                info = "\n".join(lines)
                if info:
                    entry["info"] = info
            return entry
    except UnicodeDecodeError as error:
        raise ValueError(f"{path.name} must contain UTF-8 Markdown.") from error


def apply_preferred_order(entries, order_file):
    if not order_file.exists():
        return entries
    try:
        names = json.loads(order_file.read_text(encoding="utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as error:
        raise ValueError(f"{order_file.name} must contain a JSON list of filenames.") from error
    if not isinstance(names, list) or not all(isinstance(name, str) and name for name in names):
        raise ValueError(f"{order_file.name} must contain a JSON list of filenames.")

    remaining = {entry["filename"]: entry for entry in entries}
    ordered = []
    for name in names:
        entry = remaining.pop(name, None)
        if entry is None:
            print(f"Ignoring missing or repeated filename {name!r} in {order_file.name}.",
                  file=sys.stderr)
        else:
            ordered.append(entry)
    ordered.extend(remaining.values())
    return ordered


def main():
    directory = Path(__file__).resolve().parent / "Checklists"
    index = directory / "index.json"
    entries = []
    for path in sorted(directory.iterdir(), key=lambda file: (file.name.casefold(), file.name)):
        if not path.is_file() or not path.name.lower().endswith(CHECKLIST_EXTENSIONS):
            continue
        if path.is_symlink() or "\\" in path.name:
            raise ValueError(f"{path.name} must be a regular file with a valid checklist name.")
        entries.append(read_metadata(path))
    entries = apply_preferred_order(entries, directory / "order.json")

    data = (json.dumps(entries, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    if not index.exists() or index.read_bytes() != data:
        with TemporaryDirectory(dir=directory, prefix=".index-") as temporary:
            replacement = Path(temporary) / index.name
            replacement.write_bytes(data)
            replacement.replace(index)
    filename_width = max((len(entry["filename"]) for entry in entries), default=0)
    print("Generation")
    for entry in entries:
        print(f"    {entry['filename']:<{filename_width}}    {entry['title']}")
    total = len(entries)
    unit = "checklist" if total == 1 else "checklists"
    print(f"Total {total} {unit}")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError) as error:
        sys.exit(str(error))
