"""Build the iOS import file with Python 3, without third-party packages."""
import io
import json
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parent

def data(name):
    return json.loads((ROOT / name).read_text(encoding="utf-8"))

def archive(entries):
    buf = io.BytesIO()
    with ZipFile(buf, "w") as z:
        for name, contents in entries:
            z.writestr(ZipInfo(name), contents, compress_type=ZIP_DEFLATED)
    with ZipFile(buf) as z:
        assert z.testzip() is None
    return buf.getvalue()

def pack(folder):
    base = ROOT / folder
    files = sorted(f for f in base.rglob("*") if f.is_file() and not f.name.startswith("."))
    for f in files:
        if f.suffix == ".json":
            data(f)
    return archive((f.relative_to(base).as_posix(), f.read_bytes()) for f in files)

bp, rp = data("BP/manifest.json"), data("RP/manifest.json")
assert (ROOT / "BP" / bp["modules"][1]["entry"]).is_file()
assert all(bp["dependencies"][0][k] == rp["header"][k] for k in ("uuid","version"))
server = data("BP/entities/stalker.json")["minecraft:entity"]["description"]
client = data("RP/entity/stalker.entity.json")["minecraft:client_entity"]["description"]
assert server["identifier"] == client["identifier"]
for path in client["textures"].values():
    assert (ROOT / "RP" / (path+".png")).is_file()
geo = data("RP/models/entity/stalker.geo.json")["minecraft:geometry"][0]
assert geo["description"]["identifier"] == client["geometry"]["default"]
bones = {bone["name"] for bone in geo["bones"]}
animations = data("RP/animations/stalker.animation.json")["animations"]
for anim in client["animations"].values():
    assert set(animations[anim]["bones"]) <= bones
rc = data("RP/render_controllers/stalker.render_controllers.json")["render_controllers"]
textures = rc[client["render_controllers"][0]]["arrays"]["textures"]["Array.looks"]
assert textures == ["Texture."+key for key in client["textures"]]
assert len(textures) == server["properties"]["ys:look"]["range"][1]+1
(ROOT / "YandereStalker.mcaddon").write_bytes(archive(
    ("YandereStalker_"+folder+".mcpack", pack(folder)) for folder in ("RP","BP")
))
