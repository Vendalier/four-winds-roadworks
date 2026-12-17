"""Check the published directory including hreflang return links and downloads."""
import json
from pathlib import Path
import sys
from urllib.parse import urldefrag, urlparse
import xml.etree.ElementTree as ET

from bs4 import BeautifulSoup
from build import HERE, LANG, PAGES, PROJECT, read, route

out = Path(sys.argv[1])
release = read(HERE / "release.json")
version = release["version"]
files = {f"{PROJECT}/releases/download/v{version}/{name}" for name in release["files"]}
assert len(files) == len(release["files"]) > 0
index = ET.parse(out / "sitemap.xml").findall("{*}url/{*}loc")
base = BeautifulSoup((out/"index.html").read_text("utf8"), "html.parser").find(rel="canonical")["href"]
assert base.startswith("https://") and base.endswith("/")
pages = {}
anchors = []
visible = set()
for lang in LANG:
    search = (out / f"assets/search-{lang}.js").read_text("utf8")
    entries = json.loads(search.split(" = ",1)[1].strip().removesuffix(";"))
    assert [row[1] for row in entries] == [base + route(lang,p) for p in PAGES]
    for page in PAGES:
        path = route(lang,page)
        url = base + path
        raw = (out / path / "index.html").read_text("utf8")
        assert all(x not in raw for x in ["built-in method","127.0.0.1","<undefined","�","{{ ", "{% "]), path
        doc = BeautifulSoup(raw,"html.parser")
        assert doc.html["lang"] == lang and len(doc.select("h1")) == 1
        assert doc.select_one("link[rel=canonical]")["href"] == url
        alternates = {k:base + route(k,page) for k in LANG}
        alternates["x-default"] = alternates["en"]
        assert {e["hreflang"]:e["href"] for e in doc.select("link[hreflang]")} == alternates
        assert doc.select_one('meta[property="og:url"]')["content"] == url
        assert doc.select_one("meta[name=description]")["content"].strip()
        assert doc.title.string and "Four Winds Roadworks" in doc.title.string
        graph = json.loads(doc.select_one('script[type="application/ld+json"]').string)["@graph"]
        assert graph[1]["url"] == url and graph[1]["inLanguage"] == lang
        assert graph[2]["softwareVersion"] == version
        assert "noindex" not in doc.select_one("meta[name=robots]")["content"]
        visible.add(url)
        copy = read(HERE / "i18n" / f"{lang}.json")
        if page == "home":
            assert doc.select_one(".benchText p").get_text(strip=True) == copy["story"]["tools"]
            assert doc.select_one(".crossing p").get_text(strip=True) == copy["story"]["roads"]
            assert doc.select_one(".planning p").get_text(strip=True) == copy["story"]["editor"]
            assert copy["build"]["use"] not in doc.main.get_text(" ",strip=True)
            assert doc.select_one(".calc-link")["href"] == base + route(lang,"tools") + "#materials"
            assert len(doc.select("#supplies .tile")) == 4
            movies = doc.select("main video")
            assert len(movies) == 3 and all(v.has_attr("playsinline") for v in movies)
            assert movies[2]["src"].endswith("Road-editor-" + ("RU" if lang == "ru" else "EN") + "-web.mp4")
        if page == "tools":
            assert len(doc.select(".matrix tbody tr")) == 4
            assert copy["build"]["use"] in doc.article.get_text(" ",strip=True)
            assert doc.select_one(".jump a[href='#recipes']") and doc.select_one(".jump a[href='#materials']")
        if page == "install":
            assert {a["href"] for a in doc.select(".options a")} == files
        if page == "editor":
            assert doc.select_one("article img[src*='editor-']")["src"].endswith(f"editor-{lang.lower()}.png")
            assert "1.16.5" in doc.select_one(".advice").text and version in doc.select_one(".advice").text
        ids = [x["id"] for x in doc.select("[id]")]
        assert len(ids)==len(set(ids)), path
        pages[url] = set(ids)
        for el in doc.select("[src],[href],[poster]"):
            for name in ("src","href","poster"):
                if name not in el.attrs:
                    continue
                value = el[name]
                if value.startswith("#"):
                    value = url + value
                assert value.startswith("https://"), value
                if value.startswith(base):
                    link,fragment = urldefrag(value)
                    if link.endswith("/"):
                        anchors.append((link,fragment))
                    else:
                        assert (out/link[len(base):]).is_file(), link
                else:
                    assert urlparse(value).hostname in {"github.com","www.curseforge.com","discord.gg"}, value
for link,fragment in anchors:
    assert link in pages and (not fragment or fragment in pages[link]), (link,fragment)
assert len(index)==len(visible) and {e.text for e in index}==visible
assert len(pages)==90 and len(visible)==90
assert (out/"404.html").is_file()
print(f"Validated {len(pages)} pages, {len(anchors)} internal links and {len(files)} release files.")
