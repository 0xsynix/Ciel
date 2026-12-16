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

- `/api/top-songs`: the 20 most-played songs in the US from Apple Music's public chart feed
  (`title`, `artist`, `art`), validated and cached at the edge for 6 hours. The homepage shows a random 9 per load
  and per shuffle, skips the ones shown on the last visit, and keeps its built-in covers when the feed fails.
- `/api/suggest?q=`: the top 6 songs, albums and playlists for the homepage's search-as-you-type
  (`kind`, `id`, `title`, `sub`, `art`), cached an hour per query. The page links them like the covers:
  `/watch?v=`, `/album/…`, `/playlist/VL…` on web.ciel.party; the form submits to `web.ciel.party/search`.
- `/play?v=…`, `/play?list=OLAK5uy_…`, `/play?q=title artist` (each with an optional `&album=MPREb_…`): opens one song on
  Ciel Web. While `SONG_PAGES` is false (the live web.ciel.party has no `/watch` page yet) it opens the song's album page;
  set it true once `/watch` is deployed. Falls back to a Ciel Web search.
  Test the parser with `node --test web/site-worker/worker.test.mjs`.

The static pages are in [`website/`](../../website/); `website/wrangler.jsonc` deploys
them together with this Worker. Deploy by uploading `worker.js` as a new version of `ciel-site`, keeping its
`ASSETS` binding, and set the secret with
`wrangler secret put ANDROID_CERT_SHA256 --name ciel-site`.
