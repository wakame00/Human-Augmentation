#!/usr/bin/env python3
"""Check checked-in Minecraft 1.21.1 recipes and model resources without Gradle."""
import json
from pathlib import Path
import struct


def unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"duplicate JSON key: {key}")
        result[key] = value
    return result


def locations(node, key):
    if isinstance(node, dict):
        for k, value in node.items():
            if k == key and isinstance(value, str):
                yield value
            yield from locations(value, key)
    elif isinstance(node, list):
        for value in node:
            yield from locations(value, key)


root = Path(__file__).resolve().parents[1] / "src/main/resources"
assets = root / "assets/humanaugmentation"
data = root / "data/humanaugmentation"
all_json = {
    file: json.loads(file.read_text(encoding="utf-8"), object_pairs_hook=unique)
    for file in root.rglob("*.json")
}
assert not (data / "recipes").exists(), "1.21.1 uses data/<namespace>/recipe, singular"
recipe_paths = {path.stem for path in (data / "recipe").rglob("*.json")}
for base in ("surgery_table", "medical_frame", "surgical_arm"):
    for tier in range(1, 6):
        name = base if tier == 1 else f"{base}_t{tier}"
        assert name in recipe_paths, f"Missing recipe: {name}"
        assert (data / "loot_table/blocks" / f"{name}.json").exists(), f"Missing drop: {name}"

for path, doc in all_json.items():
    if path.is_relative_to(assets / "models"):
        for texture in doc.get("textures", {}).values():
            if not texture.startswith("humanaugmentation:"):
                continue
            png = assets / "textures" / (texture.split(":", 1)[1] + ".png")
            head = png.read_bytes()[:24]
            assert head[:8] == b"\x89PNG\r\n\x1a\n", f"Not a PNG: {png.name}"
            width, height = struct.unpack(">II", head[16:24])
            assert width > 0 and height > 0, f"Invalid texture size: {png.name}"
    for model in set(locations(doc, "model")) | set(locations(doc, "parent")):
        if model.startswith("humanaugmentation:"):
            resource = assets / "models" / (model.split(":", 1)[1] + ".json")
            assert resource in all_json, f"Missing model {model} from {path.name}"
    if path.is_relative_to(data / "recipe"):
        result = doc["result"]["id"]
        if result.startswith("humanaugmentation:"):
            model = assets / "models/item" / (result.split(":", 1)[1] + ".json")
            assert model in all_json, f"Recipe result has no item model: {result}"
        if doc["type"] == "minecraft:crafting_shaped":
            pattern = doc["pattern"]
            assert 1 <= len(pattern) <= 3 and 1 <= len(pattern[0]) <= 3
            assert all(len(row) == len(pattern[0]) for row in pattern), path
            assert set("".join(pattern)) - {" "} == set(doc["key"]), path

print(f"Checked {len(all_json)} JSON resources and {len(recipe_paths)} recipes.")
