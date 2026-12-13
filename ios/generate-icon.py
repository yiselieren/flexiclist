#!/usr/bin/env python3
"""Render the Android launcher artwork as an opaque iOS app icon."""

import json
from pathlib import Path
import subprocess
import tempfile
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parent.parent
ANDROID = ROOT / "app/src/main/res"
ASSETS = ROOT / "ios/FlexiCList/Assets.xcassets"
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
SVG_NS = "http://www.w3.org/2000/svg"


def android_color(value):
    if len(value) == 9:  # Android uses #AARRGGBB; SVG separates opacity.
        return "#" + value[3:], str(int(value[1:3], 16) / 255)
    if len(value) == 7:
        return value, "1"
    raise ValueError(f"Unsupported color: {value}")


def main():
    vector = ET.parse(ANDROID / "drawable/ic_launcher_artwork.xml").getroot()
    colors = {node.attrib["name"]: node.text for node in
              ET.parse(ANDROID / "values/colors.xml").getroot()}
    background = ET.parse(ANDROID / "drawable/ic_launcher_background.xml").getroot()
    background_color = background.find("solid").attrib[ANDROID_NS + "color"]
    if background_color.startswith("@color/"):
        background_color = colors[background_color.removeprefix("@color/")]

    ET.register_namespace("", SVG_NS)
    svg = ET.Element("{" + SVG_NS + "}svg", {
        "viewBox": "0 0 " + vector.attrib[ANDROID_NS + "viewportWidth"] + " "
                   + vector.attrib[ANDROID_NS + "viewportHeight"],
        "width": "1024", "height": "1024",
    })
    ET.SubElement(svg, "{" + SVG_NS + "}rect", {
        "width": "100%", "height": "100%", "fill": background_color,
    })
    for path in vector:
        if path.tag != "path":
            raise ValueError(f"Unsupported vector element: {path.tag}")
        attributes = {"d": path.attrib[ANDROID_NS + "pathData"], "fill": "none"}
        for source, target in [("fillColor", "fill"), ("strokeColor", "stroke")]:
            if ANDROID_NS + source in path.attrib:
                color, opacity = android_color(path.attrib[ANDROID_NS + source])
                attributes[target] = color
                attributes[target + "-opacity"] = opacity
        for source, target in [("strokeWidth", "stroke-width"),
                               ("strokeLineCap", "stroke-linecap"),
                               ("strokeLineJoin", "stroke-linejoin")]:
            if ANDROID_NS + source in path.attrib:
                attributes[target] = path.attrib[ANDROID_NS + source]
        ET.SubElement(svg, "{" + SVG_NS + "}path", attributes)

    icon_set = ASSETS / "AppIcon.appiconset"
    icon_set.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="flexiclist-icon-") as directory:
        svg_file = Path(directory) / "icon.svg"
        png_file = Path(directory) / "icon.png"
        ET.ElementTree(svg).write(svg_file, encoding="utf-8", xml_declaration=True)
        subprocess.run(["rsvg-convert", "--output", str(png_file), str(svg_file)], check=True)
        subprocess.run(["magick", str(png_file), "-alpha", "off",
                        "PNG24:" + str(icon_set / "AppIcon.png")], check=True)

    (icon_set / "Contents.json").write_text(json.dumps({
        "images": [{"filename": "AppIcon.png", "idiom": "universal",
                    "platform": "ios", "size": "1024x1024"}],
        "info": {"author": "xcode", "version": 1},
    }, indent=2) + "\n")
    (ASSETS / "Contents.json").write_text(json.dumps({
        "info": {"author": "xcode", "version": 1},
    }, indent=2) + "\n")
    print("Rendered Android launcher paths and background into AppIcon.png (1024x1024 RGB).")


if __name__ == "__main__":
    main()
