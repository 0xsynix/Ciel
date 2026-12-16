// ciel.party: the site, and the landing for every link Ciel shares.
//
// A shared link (party invite, song, album, playlist, artist) uses YouTube
// Music's paths on this host. With the app installed, Android App Links open it
// before the browser ever asks for the page (see /.well-known/assetlinks.json).
// A browser only gets here when the app is missing or not yet verified: on
// Android the page asks the app to open the link once more and falls back to the
// home page; everywhere else it goes straight to the home page.
const PACKAGE = "app.ciel.haze";
const LINK = /^\/(invite\/[A-Za-z0-9]{6}|watch|playlist|browse\/[^/]+|channel\/[^/]+|open(\/.*)?|pair)$/;

function assetLinks(env) {
  const prints = (env.ANDROID_CERT_SHA256 || "").split(",").map((s) => s.trim()).filter(Boolean);
  const body = prints.length
    ? [{ relation: ["delegate_permission/common.handle_all_urls"], target: { namespace: "android_app", package_name: PACKAGE, sha256_cert_fingerprints: prints } }]
    : [];
  return new Response(JSON.stringify(body), { headers: { "content-type": "application/json", "cache-control": "max-age=3600" } });
}

function handOff(url) {
  const home = new URL("/", url).toString();
  const intent = `intent://${url.host}${url.pathname}${url.search}#Intent;scheme=https;package=${PACKAGE};S.browser_fallback_url=${encodeURIComponent(home)};end`;
  const html = `<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Opening Ciel…</title>
<meta name="robots" content="noindex"><style>body{background:#000;color:#fff;font:16px system-ui;display:grid;place-items:center;height:100vh;margin:0}</style>
<p>Opening Ciel…</p>
<script>
const home=${JSON.stringify(home)};
if(/Android/i.test(navigator.userAgent)){location.replace(${JSON.stringify(intent)});setTimeout(()=>location.replace(home),1500);}
else location.replace(home);
</script><noscript><meta http-equiv="refresh" content="0;url=/"></noscript>`;
  return new Response(html, { headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store" } });
}

// The homepage's cover grid: YouTube Music's public "Albums & singles" new releases, cut to 9 safe fields.
const COVER = /^https:\/\/(yt3|lh3)\.googleusercontent\.com\/[\w-]+=w\d+-h\d+/;
const ALBUM = /^MPREb_[\w-]+$/;

export function parseNewReleases(data, limit = 9) {
  const items = [];
  const walk = (o) => {
    if (items.length >= limit || !o || typeof o !== "object") return;
    const r = o.musicTwoRowItemRenderer;
    if (r) {
      const run = r.title?.runs?.[0];
      const id = run?.navigationEndpoint?.browseEndpoint?.browseId;
      const art = r.thumbnailRenderer?.musicThumbnailRenderer?.thumbnail?.thumbnails?.at(-1)?.url;
      const sub = (r.subtitle?.runs || []).map((x) => x.text).join("");
      if (run?.text && ALBUM.test(id || "") && COVER.test(art || "")) {
        items.push({ id, title: run.text, artist: sub.split(" • ").slice(1).join(" • ") || sub, art: art.replace(/=w\d+-h\d+/, "=w300-h300") });
      }
      return;
    }
    for (const v of Array.isArray(o) ? o : Object.values(o)) walk(v);
  };
  walk(data);
  return items;
}

async function newReleases(request, ctx) {
  const key = new Request(new URL("/api/new-releases", request.url));
  const hit = await caches.default.match(key);
  if (hit) return hit;
  const yt = await fetch("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", {
    method: "POST",
    headers: { "content-type": "application/json", origin: "https://music.youtube.com" },
    body: JSON.stringify({ context: { client: { clientName: "WEB_REMIX", clientVersion: "1.20251201.01.00", hl: "en", gl: "US" } }, browseId: "FEmusic_new_releases" }),
  });
  const items = yt.ok ? parseNewReleases(await yt.json().catch(() => null)) : [];
  if (!items.length) return new Response("[]", { status: 502, headers: { "content-type": "application/json", "cache-control": "no-store" } });
  const res = new Response(JSON.stringify(items), { headers: { "content-type": "application/json", "cache-control": "public, max-age=21600" } });
  ctx.waitUntil(caches.default.put(key, res.clone()));
  return res;
}

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    let path = url.pathname;
    while (path.length > 1 && path.endsWith("/")) path = path.slice(0, -1);
    if (path === "/.well-known/assetlinks.json") return assetLinks(env);
    if (path === "/api/new-releases") return newReleases(request, ctx);
    if (LINK.test(path)) return handOff(url);
    let destination = null;
    if (path === "/download") destination = "https://github.com/diimhaze/ciel/releases/latest";
    else if (path === "/web-player") destination = "https://web.ciel.party/";
    else if (path === "/extension") destination = new URL("/app.html", url).toString();
    else if (path.startsWith("/downloads/")) destination = "https://web.ciel.party/extension";
    if (destination) {
      const target = new URL(destination);
      target.search = url.search;
      return Response.redirect(target.toString(), 302);
    }
    return env.ASSETS.fetch(request);
  },
};
