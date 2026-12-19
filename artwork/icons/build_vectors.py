"""Convert Haps path-only SVG sources into the APK's Android drawables."""

import argparse
from pathlib import Path
from xml.etree import ElementTree as ET

SVG = "{http://www.w3.org/2000/svg}"
ANDROID = "http://schemas.android.com/apk/res/android"
PATH_ATTRS = {
    "d": "pathData",
    "fill": "fillColor",
    "stroke": "strokeColor",
    "stroke-width": "strokeWidth",
    "stroke-linecap": "strokeLineCap",
    "stroke-linejoin": "strokeLineJoin",
    "fill-opacity": "fillAlpha",
    "stroke-opacity": "strokeAlpha",
    "fill-rule": "fillType",
}


def convert(source: Path) -> str:
    root = ET.parse(source).getroot()
    x, y, width, height = root.attrib["viewBox"].split()
    if root.tag != SVG + "svg" or (x, y) != ("0", "0"):
        raise ValueError(f"{source.name}: expected an SVG with a zero-origin viewBox")

    vector = ET.Element("vector", {
        "xmlns:android": ANDROID,
        "android:width": f"{width}dp",
        "android:height": f"{height}dp",
        "android:viewportWidth": width,
        "android:viewportHeight": height,
    })
    for child in root:
        if child.tag != SVG + "path":
            raise ValueError(f"{source.name}: only path elements are supported")
        attrs = {}
        for attr, value in child.attrib.items():
            if attr not in PATH_ATTRS:
                raise ValueError(f"{source.name}: unsupported path attribute {attr}")
            if value == "none" and attr in {"stroke", "fill"}:
                if attr == "stroke":
                    continue
                value = "#00000000"
            if attr == "fill-rule":
                value = {"nonzero": "nonZero", "evenodd": "evenOdd"}[value]
            attrs[f"android:{PATH_ATTRS[attr]}"] = value
        ET.SubElement(vector, "path", attrs)

    ET.indent(vector, space="    ")
    return "<!-- Generated from artwork/icons. Edit the SVG source, then run build_vectors.py. -->\n" + ET.tostring(
        vector, encoding="unicode"
    ) + "\n"


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="verify the checked-in drawables")
    args = parser.parse_args()
    sources = Path(__file__).resolve().parent
    destination = sources.parents[1] / "app" / "src" / "main" / "res" / "drawable"
    for source in sorted(sources.glob("*.svg")):
        target = destination / (source.stem + ".xml")
        output = convert(source)
        if args.check:
            if not target.is_file() or target.read_text(encoding="utf-8") != output:
                raise SystemExit(f"Out-of-date Android drawable: {target.name}")
        else:
            target.write_text(output, encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()