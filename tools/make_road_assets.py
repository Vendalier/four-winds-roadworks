"""Writes the block states and models of the road blocks a rammer lays, and the models of the rammer items.

Run it after changing a look, and commit what it writes:

    python tools/make_road_assets.py

It draws nothing. The road blocks have no textures of their own: they look like the vanilla blocks the generated
roads are laid with, in the same pattern (RoadPaving). Each grade has a middle and an edge (its verge or kerb), and
three looks for each, chosen where the block is laid ("look" in the block state, RoadLaying.look): 0 the usual block,
1 and 2 the worn, mossy or mended patches. The item icons are kept by hand (art/README.md).

Tags, recipes and advancements differ between Minecraft versions and are kept by hand under src/mc*/resources and
src/main/resources/data.
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = ROOT / "assets/fourwindsroadworks"
NS = "fourwindsroadworks"

# The vanilla block each look shows: (middle looks 0, 1, 2), (edge looks 0, 1, 2). Keep in step with RoadLaying.look.
LOOKS = {
    "trodden_earth": (("dirt_path", "coarse_dirt", "gravel"), ("coarse_dirt", "dirt_path", "rooted_dirt")),
    "packed_gravel": (("gravel", "coarse_dirt", "dirt_path"), ("gravel", "coarse_dirt", "dirt_path")),
    "sett_road": (("cobblestone", "mossy_cobblestone", "andesite"), ("andesite", "mossy_cobblestone", "andesite")),
    "brick_road": (("stone_bricks", "mossy_stone_bricks", "cobblestone"), ("polished_andesite", "mossy_stone_bricks", "polished_andesite")),
}
# The textures of a vanilla block's top, side and bottom, where they differ.
VANILLA = {"dirt_path": ("dirt_path_top", "dirt_path_side", "dirt")}
# Each item's icon is textures/item/<name>.png, 16 x 16.
ITEMS = ("wooden_rammer", "stone_rammer", "iron_rammer", "diamond_rammer", "roadbed", "setts", "paving_bricks", "paving_pack")


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + "\n", encoding="utf-8", newline="\n")


def vanilla_textures(block):
    top, side, bottom = VANILLA.get(block, (block, block, block))
    return {"top": f"minecraft:block/{top}", "side": f"minecraft:block/{side}", "bottom": f"minecraft:block/{bottom}",
            "particle": f"minecraft:block/{top}"}


def write_models():
    models = ASSETS / "models/block"
    for old in list(models.glob("road_*.json")) + list((models / "road").glob("*.json")):
        old.unlink()
    # Full and half blocks whose sides start one row down for the dirt path, whose side texture has an empty top row
    # (its own block is a sixteenth lower), and at the top for everything else.
    for name, top_row, height in (("road_cube", 0, 16), ("road_slab", 0, 8), ("road_cube_path", 1, 16), ("road_slab_path", 1, 8)):
        side_uv = [0, top_row, 16, min(16, top_row + height)]
        write_json(models / f"{name}.json", {
            "parent": "minecraft:block/block",
            "elements": [{"from": [0, 0, 0], "to": [16, height, 16], "faces": {
                "down": {"uv": [0, 0, 16, 16], "texture": "#bottom", "cullface": "down"},
                "up": {"uv": [0, 0, 16, 16], "texture": "#top", **({"cullface": "up"} if height == 16 else {})},
                **{face: {"uv": side_uv, "texture": "#side", "cullface": face} for face in ("north", "south", "west", "east")}}}],
        })
    used = {block for looks in LOOKS.values() for side in looks for block in side}
    for block in sorted(used):
        textures = vanilla_textures(block)
        path = "_path" if block == "dirt_path" else ""
        write_json(models / f"road/{block}.json", {"parent": f"{NS}:block/road_cube{path}", "textures": textures})
        write_json(models / f"road/{block}_slab.json", {"parent": f"{NS}:block/road_slab{path}", "textures": textures})
    for surface, (middle, edge) in LOOKS.items():
        # Earth and gravel have no direction, so they are turned at random, as vanilla turns them.
        for slab in ("", "_slab"):
            variants = {}
            for is_edge, looks in ((False, middle), (True, edge)):
                for look, block in enumerate(looks):
                    model = f"{NS}:block/road/{block}{slab}"
                    turn = block in ("dirt_path", "coarse_dirt", "gravel", "rooted_dirt")
                    key = f"edge={'true' if is_edge else 'false'},look={look}"
                    variants[key] = [{"model": model, "y": r} if r else {"model": model} for r in (0, 90, 180, 270)] if turn else {"model": model}
            write_json(ASSETS / f"blockstates/{surface}{slab}.json", {"variants": variants})
    for name in ITEMS:
        parent = "minecraft:item/handheld" if name.endswith("_rammer") else "minecraft:item/generated"
        write_json(ASSETS / f"models/item/{name}.json", {"parent": parent, "textures": {"layer0": f"{NS}:item/{name}"}})


if __name__ == "__main__":
    write_models()
    print("Wrote the road models and block states under", ROOT)
