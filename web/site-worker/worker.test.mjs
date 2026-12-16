// Run: node --test web/site-worker/worker.test.mjs
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { parseNewReleases } from "./worker.js";

test("parseNewReleases keeps 9 albums with safe ids and cover URLs", () => {
  const feed = JSON.parse(readFileSync(new URL("../fixtures/innertube/browse-new-releases.json", import.meta.url), "utf8"));
  const items = parseNewReleases(feed);
  assert.equal(items.length, 9);
  for (const it of items) {
    assert.match(it.id, /^MPREb_[\w-]+$/);
    assert.match(it.art, /^https:\/\/(yt3|lh3)\.googleusercontent\.com\/[\w-]+=w300-h300/);
    assert.ok(it.title && it.artist);
    assert.ok(!/^(Single|Album|EP) •/.test(it.artist));
  }
});

test("parseNewReleases drops items with unexpected ids or image hosts", () => {
  const item = (id, url) => ({ musicTwoRowItemRenderer: {
    title: { runs: [{ text: "x", navigationEndpoint: { browseEndpoint: { browseId: id } } }] },
    subtitle: { runs: [{ text: "Album" }, { text: " • " }, { text: "A" }] },
    thumbnailRenderer: { musicThumbnailRenderer: { thumbnail: { thumbnails: [{ url }] } } },
  } });
  const good = "https://yt3.googleusercontent.com/abc=w544-h544-l90-rj";
  const out = parseNewReleases([item("MPREb_ok", good), item("VLPL123", good), item("MPREb_x", "https://evil.example/abc=w1-h1"), item('MPREb_"><img', good)]);
  assert.deepEqual(out.map((i) => i.id), ["MPREb_ok"]);
  assert.equal(out[0].artist, "A");
});
