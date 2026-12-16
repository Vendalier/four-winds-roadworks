# Four Winds Roadworks website

[English](https://grodionn.github.io/four-winds-roadworks/) · [Русский](https://grodionn.github.io/four-winds-roadworks/ru/) · [Sitemap](https://grodionn.github.io/four-winds-roadworks/sitemap.xml)

The site is built from the website branch `codex/road-atlas`. The Pages workflow builds, checks and publishes only `build/wiki`. Changes to the game on `main` do not trigger a deployment. Bring across the relevant release files, translations and changes to the documentation on the website branch when a new build ships.

## Build and verify

Use Python 3.11 or newer from the repository root. Always use a fresh output directory to avoid retaining files from an older build.

```sh
python -m pip install -r wiki/requirements.txt
python wiki/build.py
python wiki/test_site.py build/wiki
```

The default URL includes the repository path. Use `--base https://your.host/project` when building for a different HTTPS host. For a local preview, put a disposable build in a directory named `four-winds-roadworks`, replace the site origin in that copy with your local HTTP origin, and serve its parent directory. Keep the production base URL in the sources.

## Content

- `i18n/` contains six pages per language. Keep the keys in step with English. The renderer checks the language list against the mod and reads rammer and paving item names from the game language files. The surface labels are short translations for the comparison table.
- Keep the home page copy in `story` separate from the instructions in `build`, `trip` and `preview`. Show what someone might build or find on a journey. Put controls, file paths and recipe grids in the relevant guide. When changing an item name, check how it appears in game.
- `page.html` contains the home page and navigation. `guide.html` contains the guides. Language links point to the same guide. All text, recipes, FAQs and release links are in the HTML. Search uses the generated local index. JavaScript adds a calculator, language and media dialogs, and release filtering.
- `release.json` records official release assets. Refresh the list from GitHub Releases, check every game version and loader, then review the instructions in all languages. The calculator assumes default survival costs and a straight path.
- Each published guide has a self-canonical URL and reciprocal language links with an English fallback. The 0.7.0 editor preview stays out of the sitemap with `noindex`. At release, check the supported ports, remove the preview notices, update the sitemap rules, structured data and tests together.
- Check the published sitemap in Google Search Console under the site URL prefix. Track impressions and clicks by query, page and country. Eligibility for search does not guarantee rankings or citations.

## Media

The home bridge and inn were captured on Fabric 1.21.1 with Four Winds 0.6.1, seed `-8631096647508339464`, Iris and Complementary Reimagined r5.9.3. The rider is staged. The older gallery and rammer footage have their own version and seed notes in [the gallery](../docs/gallery/README.md). The muted MP4 is a conversion of the rammer GIF. The map depicts a saved road network. The editor captures are development builds in Russian and English. Languages other than Russian use the English capture. Ruda is served locally under [OFL](assets/ruda-OFL.txt).
