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

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    let path = url.pathname;
    while (path.length > 1 && path.endsWith("/")) path = path.slice(0, -1);
    if (path === "/.well-known/assetlinks.json") return assetLinks(env);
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
