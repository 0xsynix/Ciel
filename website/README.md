# Ciel homepage — made by Haze

Static multi-page Ciel website using the supplied waves identity and linking the player to https://web.ciel.party.

## Pages

- `/` — homepage
- `/docs/` — project quickstart and platform docs
- `/addon-docs/` — browser extension and deployment-specific source add-on notes
- `/privacy/` — privacy policy
- `/terms/` — terms of service
- `/releases/` — live GitHub Releases feed and direct-download detection
- `/license/` — GPL-3.0 information

## Download detection

`public/assets/site.js` checks the public GitHub Releases API for the newest published asset that matches the detected platform: Android APK, Windows EXE/MSI, macOS DMG/PKG, or Linux AppImage/DEB/RPM. It ignores model weights and source archives. When there is no matching package it links to all releases instead of inventing a download.

The repository currently publishes an AI model prerelease, not a stable app release, so no compatible app installer may appear until platform packages are attached to a release.

## Top songs and search metadata

The homepage cover grid loads `/api/top-songs` from the Worker (Apple Music's public US top 20, cached 6 hours); each cover opens `/play?q=`, which finds the song on YouTube Music and opens it on Ciel Web. When the API fails, the 9 built-in covers stay.

Every page carries JSON-LD (`@graph` linked by `@id`); `public/llms.txt` summarizes the site for AI crawlers, and `public/llms-full.txt` adds every page's content (rebuild it with `node website/llms-full.mjs` after copy changes). Keep them, and `sitemap.xml`'s `lastmod`, in step with page changes. See `CLAUDE.md` for the content rules.

## Deploy

The site is plain HTML, CSS and JavaScript in `public/`; there is no build step.

It deploys to Cloudflare Workers as the existing `ciel-site` Worker on `ciel.party`. `wrangler.jsonc` serves `public/` as its static assets and keeps [`../web/site-worker/worker.js`](../web/site-worker/worker.js) as the Worker script, so `/.well-known/assetlinks.json`, the shared-link landings and the redirects keep working. Files in `public/` are served first; every other path goes to the Worker, which falls back to `404.html`.

From this folder:

```sh
npx wrangler deploy --dry-run   # check the config and bundle
npx wrangler deploy             # publish to ciel.party
```

The `ANDROID_CERT_SHA256` secret stays on the Worker between deploys; see [`web/site-worker/README.md`](../web/site-worker/README.md) to set it. `public/` also works unchanged on any static host, but then the Worker routes above are lost.

The web player at `web.ciel.party` lives in [`../web/`](../web/) and is not part of this folder.

## Branding and destinations

- Ciel icon/social art: supplied waves assets in `public/assets/`
- Web player: https://web.ciel.party
- GitHub repository: https://github.com/diimhaze/ciel
- Ko-fi: https://ko-fi.com/diimhaze
- GPLv3: https://www.gnu.org/licenses/gpl-3.0.html

All visible brand images link to the Ciel web player. The site contains no Discord or PayPal outbound links.
