#!/usr/bin/env python3
"""Regenerate the prepared checklist index from local Markdown titles."""

import json
from pathlib import Path
import sys
from tempfile import TemporaryDirectory


CHECKLIST_EXTENSIONS = (".md", ".markdown", ".txt")


def read_title(path):
    try:
        with path.open(encoding="utf-8-sig") as markdown:
            heading = next((line for line in markdown if line.strip()), "")
    except UnicodeDecodeError as error:
        raise ValueError(f"{path.name} must contain UTF-8 Markdown.") from error

    title = heading[2:].strip()
    if not heading.startswith("# ") or not title:
        raise ValueError(f"{path.name} must start with a nonempty # title.")
    return title


def main():
    directory = Path(__file__).resolve().parent / "Checklists"
    index = directory / "index.json"
    entries = []
    for path in sorted(directory.iterdir(), key=lambda file: (file.name.casefold(), file.name)):
        if not path.is_file() or not path.name.lower().endswith(CHECKLIST_EXTENSIONS):
            continue
        if path.is_symlink() or "\\" in path.name:
            raise ValueError(f"{path.name} must be a regular file with a valid checklist name.")
        entries.append({"filename": path.name, "title": read_title(path)})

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
