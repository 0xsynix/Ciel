# ciel.party site Worker

`worker.js` is the `ciel-site` Worker behind `ciel.party`. It keeps the site's
existing redirects and static assets, and adds:

- `/.well-known/assetlinks.json`, built from the `ANDROID_CERT_SHA256` secret
  (comma-separated SHA-256 fingerprints of the release signing certificate, and of
  Play App Signing's if used). Without it the file is an empty list and Android
  will not verify the links.
- The landing for shared links: `/invite/<CODE>`, `/watch?v=`, `/playlist?list=`,
  `/browse/<id>`, `/channel/<id>` and `/open/…`. An installed, verified app opens
  these itself; a browser that reaches them tries the app on Android and otherwise
  lands on the home page.

- `/api/new-releases`: 9 new albums from YouTube Music's public new-releases feed
  (`id`, `title`, `artist`, `art`), validated and cached at the edge for 6 hours.
  The homepage cover grid uses it and keeps its built-in covers when it fails.
  Test the parser with `node --test web/site-worker/worker.test.mjs`.

The static pages are in [`website/`](../../website/); `website/wrangler.jsonc` deploys
them together with this Worker. Deploy by uploading `worker.js` as a new version of `ciel-site`, keeping its
`ASSETS` binding, and set the secret with
`wrangler secret put ANDROID_CERT_SHA256 --name ciel-site`.
