"""Build the Four Winds website. Python 3.11+, see wiki/README.md."""
import argparse
from bs4 import BeautifulSoup
import json
import os
import re
import shutil
from pathlib import Path
from xml.etree import ElementTree as ET
from jinja2 import Environment, FileSystemLoader, StrictUndefined, select_autoescape

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
GAME = ROOT / "src/main/resources/assets/fourwindsroadworks"
PROJECT = "https://github.com/grodionn/four-winds-roadworks"
CURSE = "https://www.curseforge.com/minecraft/mc-mods/grodions-four-winds-roadworks"
LANG = {
    "en": ("English", "en_us"), "ru": ("Русский", "ru_ru"),
    "de": ("Deutsch", "de_de"), "es": ("Español", "es_es"),
    "fr": ("Français", "fr_fr"), "it": ("Italiano", "it_it"),
    "nl": ("Nederlands", "nl_nl"), "pl": ("Polski", "pl_pl"),
    "pt-BR": ("Português (Brasil)", "pt_br"), "tr": ("Türkçe", "tr_tr"),
    "uk": ("Українська", "uk_ua"), "ja": ("日本語", "ja_jp"),
    "ko": ("한국어", "ko_kr"), "zh-Hans": ("简体中文", "zh_cn"),
    "zh-Hant": ("繁體中文", "zh_tw"),
}
PAGES = {"home": "", "tools": "rammers/", "roads": "roads/", "mods": "compatibility/",
         "editor": "editor/", "install": "install/"}
SHOTS = {"bridge":"shared.jpg", "gate":"village-gate.jpg", "walk":"cobbles.jpg", "inn":"inn.jpg"}
PHOTOS = {"home":"arch.jpg","tools":"track.jpg","roads":"forest-road.jpg",
          "mods":"tfc.jpg","editor":"river.jpg","install":"village-gate.jpg"}
TOOLS = [("wooden","dirt","roadbed",3), ("stone","gravel","roadbed",4),
         ("iron","stone","setts",5), ("diamond","bricks","paving_bricks",5)]
LOADERS = {"neoforge":"NeoForge","forge":"Forge","fabric":"Fabric","legacy-fabric":"Legacy Fabric"}

def read(path):
    return json.loads(path.read_text("utf-8"))

def write(p, text):
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(text.strip()+"\n", encoding="utf-8", newline="\n")

def route(lang, page):
    return ("" if lang == "en" else lang.lower()+"/") + PAGES[page]

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("output", nargs="?", type=Path, default=ROOT/"build/wiki")
    ap.add_argument("--base", default=os.getenv("SITE_URL") or "https://grodionn.github.io/four-winds-roadworks")
    args = ap.parse_args()
    base = args.base.rstrip("/") + "/"
    assert re.fullmatch(r"https://[a-zA-Z0-9.-]+/([a-zA-Z0-9._-]+/)*",base)
    verification = os.getenv("GOOGLE_SITE_VERIFICATION", "").strip()
    if verification and not re.fullmatch(r"[A-Za-z0-9_-]+", verification):
        raise ValueError("Use only the content of the Google verification meta tag")
    out = args.output.resolve()
    assert out not in (ROOT, HERE) and HERE not in out.parents
    assets = out/"assets"
    assets.mkdir(parents=True,exist_ok=True)
    shutil.copytree(HERE/"assets",assets,dirs_exist_ok=True)
    for name in set(SHOTS.values()) | set(PHOTOS.values()) | {"fork.jpg","crossroads.jpg","paving.jpg"}:
        if not (HERE/"assets"/name).is_file():
            shutil.copyfile(ROOT/"docs/gallery"/name, assets/name)
    for item in ("wooden_rammer","stone_rammer","iron_rammer","diamond_rammer","roadbed","setts","paving_bricks","paving_pack"):
        shutil.copyfile(GAME/"textures/item"/(item+".png"), assets/(item+".png"))
    shutil.copyfile(ROOT/"art/four-winds-preview.png", assets/"logo.png")
    shutil.copyfile(ROOT/"LICENSE", assets/"LICENSE.txt")
    release=read(HERE/"release.json")
    version=release["version"]
    assert f"modVersion={version}" in (ROOT/"gradle.properties").read_text().splitlines()
    jars={}
    for fn in release["files"]:
        mc,loader=re.fullmatch(r"four-winds-roadworks-([0-9.]+)-([a-z-]+)-"+re.escape(version)+r"\.jar", fn).groups()
        jars.setdefault(mc,{})[LOADERS[loader]]=PROJECT+"/releases/download/v"+version+"/"+fn
    versions=sorted(jars,key=lambda s:tuple(map(int,s.split("."))),reverse=True)
    env=Environment(loader=FileSystemLoader(HERE), autoescape=select_autoescape(["html"]),
                    undefined=StrictUndefined, trim_blocks=True, lstrip_blocks=True)
    view=env.get_template("page.html")
    sitemap=ET.Element("urlset",xmlns="http://www.sitemaps.org/schemas/sitemap/0.9")
    reference=read(HERE/"i18n/en.json")
    assert set(LANG)=={f.stem for f in (HERE/"i18n").glob("*.json")}
    assert {item[1] for item in LANG.values()}=={f.stem for f in (GAME/"lang").glob("*.json")}
    for lang,(native,game_id) in LANG.items():
        t=read(HERE/f"i18n/{lang}.json")
        assert t.keys()==reference.keys() and all(d.keys()==reference[k].keys() for k,d in t.items()),lang
        assert all(v.strip() for d in t.values() for v in d.values()),lang
        strings=read(GAME/f"lang/{game_id}.json")
        def item(name):
            return strings["item.fourwindsroadworks."+name]
        tools=[dict(id=tool+"_rammer",name=item(tool+"_rammer"),finish=t["story"][finish],
                    surface=t["story"][finish]+" · "+str(width)+" "+t["field"]["blocks"],
                    supply=item(supply),width=width,material=supply) for tool,finish,supply,width in TOOLS]
        search=[]
        for page in PAGES:
            path=route(lang,page)
            canonical=base+path
            langs={k:base+route(k,page) for k in LANG}
            local={k:base+route(lang,k) for k in PAGES}
            title=t["search"].get(page,t["title"][page])
            if "Four Winds Roadworks" not in title:
                title += (" — " if page=="home" else " · ") + "Four Winds Roadworks"
            desc=t["search"]["description"] if page=="home" else t["lead"][page]
            ET.SubElement(ET.SubElement(sitemap,"url"),"loc").text=canonical
            graph={"@context":"https://schema.org","@graph":[
                {"@type":"WebSite","@id":base+"#site","name":"Four Winds Roadworks","url":base,
                 "inLanguage":list(LANG)},
                {"@type":"WebPage","url":canonical,"name":title,"description":desc,"inLanguage":lang,
                 "isPartOf":{"@id":base+"#site"},"about":{"@id":base+"#mod"},
                 "primaryImageOfPage":{"@type":"ImageObject","url":base+"assets/"+PHOTOS[page]}},
                {"@type":"SoftwareApplication","@id":base+"#mod","name":"Grodion's Four Winds Roadworks",
                 "url":base,"applicationCategory":"GameApplication","operatingSystem":"Windows, macOS, Linux",
                 "softwareVersion":version,"description":t["search"]["description"],
                 "alternateName":"Four Winds Roadworks","softwareRequirements":"Minecraft Java Edition",
                 "inLanguage":list(LANG),
                 "author":{"@type":"Person","name":"Grodion"},
                 "downloadUrl":local["install"],"sameAs":[PROJECT,CURSE],"license":PROJECT+"/blob/main/LICENSE",
                 "offers":{"@type":"Offer","price":"0","priceCurrency":"USD"}}
            ]}
            if page!="home":
                graph["@graph"].append({"@type":"BreadcrumbList","itemListElement":[
                    {"@type":"ListItem","position":1,"name":t["nav"]["home"],"item":local["home"]},
                    {"@type":"ListItem","position":2,"name":t["nav"][page],"item":canonical}]})
            write(out/path/"index.html",view.render(t=t, lang=lang, native=native, locales=LANG, canonical=canonical,
                  verification=verification if not path else "",
                  links=local, languages=langs, p=page, title=title, desc=desc, graph=graph, a=base+"assets/",
                  base=base, shots=SHOTS, hero=PHOTOS[page], tools=tools, item=item, jars=jars,
                  versions=versions, v=version, game=strings, repo=PROJECT, cf=CURSE, gameid=game_id))
            main_content=BeautifulSoup((out/path/"index.html").read_text("utf-8"),"html.parser").main
            for overlay in main_content.select("dialog"):
                overlay.decompose()
            label=t["title"][page]
            search.append([label,canonical,main_content.get_text(" ",strip=True)])
        write(assets/f"search-{lang}.js","window.roadIndex = "+json.dumps(search,ensure_ascii=False)+";")
    ET.indent(sitemap)
    ET.ElementTree(sitemap).write(out/"sitemap.xml",encoding="utf-8",xml_declaration=True)
    write(out/".nojekyll","")
    write(out/"404.html",env.get_template("404.html").render(base=base,locales=LANG,route=route))
    print(f"{len(LANG)} locales, {len(LANG)*len(PAGES)} pages, {len(sitemap)} sitemap entries")

if __name__ == "__main__":
    main()
