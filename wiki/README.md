# Four Winds Roadworks website

[English](https://grodionn.github.io/four-winds-roadworks/) · [Русский](https://grodionn.github.io/four-winds-roadworks/ru/) · [Sitemap](https://grodionn.github.io/four-winds-roadworks/sitemap.xml)

The Pages workflow checks pull requests. Deployment requires a manual workflow run on main. The download list targets the 22 packaged 0.7.0 files. Publish the site only after the release assets are available.

[Player guide for 0.7.0](en/index.md) · [Руководство для 0.7.0](ru/index.md)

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
- Each published guide has a self-canonical URL and reciprocal language links with an English fallback. All six pages in each language, including the editor guide, are in the sitemap.
- The `search` entries supply the home page description and the search titles for the home page, tools, generated roads and the editor. The site test follows HTML links from the English home page to all translations and checks for duplicate titles and descriptions.

## Indexing

The Pages workflow reads the public Google verification tag from the repository variable `GOOGLE_SITE_VERIFICATION`. It belongs only on the home page of the [URL prefix](https://grodionn.github.io/four-winds-roadworks/). Local builds omit it by default. Use the same environment for the builder and the test.

Submit [sitemap.xml](https://grodionn.github.io/four-winds-roadworks/sitemap.xml) for the project URL prefix in Google Search Console and the host in Yandex Webmaster. The [host repository](https://github.com/grodionn/grodionn.github.io) publishes robots.txt and the Yandex verification files. After a release, notify IndexNow only of changed URLs. Check impressions and clicks by query, country and page in the webmaster reports.

## Media

See the [in-game gallery](../docs/gallery/README.md) for capture details. The home page shows three separate recordings. Each locale has its own editor screenshot, and the editor recording uses the Russian UI on the Russian page and English elsewhere. The other clips have no text. Ruda is served locally under [OFL](assets/ruda-OFL.txt).
