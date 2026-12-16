(() => {
  const REPO = 'https://github.com/diimhaze/ciel';
  const RELEASES = 'https://github.com/diimhaze/ciel/releases';
  const LATEST = RELEASES + '/latest';
  const API = 'https://api.github.com/repos/diimhaze/ciel/releases?per_page=100';
  const WEB = 'https://web.ciel.party';
  const navToggle = document.querySelector('[data-nav-toggle]');
  const navLinks = document.querySelector('[data-nav-links]');
  navToggle?.addEventListener('click', () => {
    const open = navLinks?.classList.toggle('open') ?? false;
    navToggle.setAttribute('aria-expanded', String(open));
  });
  navLinks?.querySelectorAll('a').forEach(a => a.addEventListener('click', () => navLinks.classList.remove('open')));
  // Swap the fallback covers for live new releases; built with DOM APIs because the data comes from YouTube.
  const coverGrid = document.querySelector('.cover-grid');
  if (coverGrid) fetch('/api/new-releases').then(r => r.ok ? r.json() : []).then(items => {
    if (!Array.isArray(items) || items.length < 9) return;
    coverGrid.replaceChildren(...items.slice(0, 9).map(item => {
      const a = document.createElement('a');
      a.className = 'cover';
      a.href = `${WEB}/album/${encodeURIComponent(item.id)}`;
      a.target = '_blank';
      a.rel = 'noopener noreferrer';
      const img = new Image(300, 300);
      img.src = item.art;
      img.alt = `${item.title} by ${item.artist}`;
      img.loading = 'lazy';
      img.referrerPolicy = 'no-referrer';
      a.append(img);
      return a;
    }));
  }).catch(() => {});

  const root = document.documentElement;
  // Loading screen: reveal the site only once the page, fonts and background video are ready (capped so it never sticks).
  if (root.classList.contains('is-loading')) {
    const done = () => root.classList.remove('is-loading');
    const video = document.querySelector('.site-background video');
    const pageLoaded = new Promise(r => document.readyState === 'complete' ? r() : addEventListener('load', r, { once: true }));
    const videoReady = video && video.readyState < 3 ? new Promise(r => { video.addEventListener('canplay', r, { once: true }); video.addEventListener('error', r, { once: true }); }) : null;
    Promise.all([pageLoaded, document.fonts?.ready, videoReady]).then(done, done);
    setTimeout(done, 4500);
  }

  // Page switching fallback (see .fade-nav in site.css): fade out, then follow same-site links.
  if (root.classList.contains('fade-nav') && !matchMedia('(prefers-reduced-motion: reduce)').matches) {
    document.addEventListener('click', e => {
      const a = e.target.closest('a[href]');
      if (!a || e.defaultPrevented || e.button || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey || a.target === '_blank' || a.hasAttribute('download')) return;
      const url = new URL(a.href, location.href);
      if (url.origin !== location.origin || (url.pathname === location.pathname && url.hash)) return;
      e.preventDefault();
      root.classList.add('is-leaving');
      setTimeout(() => { location.href = url.href; }, 200);
    });
    addEventListener('pageshow', e => { if (e.persisted) root.classList.remove('is-leaving'); });
  }

  const header = document.querySelector('.site-header');
  const onScroll = () => header?.classList.toggle('is-forward', scrollY > 24);
  addEventListener('scroll', onScroll, { passive: true });
  onScroll();

  const ua = navigator.userAgent || '';
  const platform = (() => {
    if (/Android/i.test(ua)) return 'android';
    if (/iPhone|iPad|iPod/i.test(ua) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)) return 'ios';
    if (/Windows/i.test(ua)) return 'windows';
    if (/Macintosh|Mac OS X/i.test(ua)) return 'macos';
    if (/CrOS|Linux|X11/i.test(ua)) return 'linux';
    return 'unknown';
  })();
  const label = {android:'Android',ios:'iPhone / iPad',windows:'Windows',macos:'macOS',linux:'Linux',unknown:'your device'}[platform];
  document.querySelectorAll('[data-device-label]').forEach(el => el.textContent = label);

  function scoreAsset(asset, os) {
    const name = (asset.name || '').toLowerCase();
    const size = Number(asset.size || 0);
    if (!size || !asset.browser_download_url) return -1;
    if (/(source code|\.tar\.gz$|\.zipball$|\.onnx$|\.data$|vocab|license)/i.test(name)) return -1;
    if (os === 'android') {
      if (!name.endsWith('.apk') || /\btv\b|android[-_ ]?tv/i.test(name)) return -1;
      return 100 + (/universal/i.test(name) ? 30 : 0) + (/release/i.test(name) ? 10 : 0) + (/unsigned/i.test(name) ? -5 : 0) + (size > 25_000_000 ? 2 : 0);
    }
    if (os === 'windows') {
      if (!/\.(exe|msi)$/i.test(name)) return -1;
      return 100 + (/x64|win64|x86_64|amd64/i.test(name) ? 25 : 0) + (/setup|installer/i.test(name) ? 10 : 0);
    }
    if (os === 'macos') {
      if (!/\.(dmg|pkg)$/i.test(name)) return -1;
      return 100 + (/universal|arm64|aarch64/i.test(name) ? 25 : 0);
    }
    if (os === 'linux') {
      if (!/\.(appimage|deb|rpm)$/i.test(name)) return -1;
      return 100 + (/x86_64|amd64|x64/i.test(name) ? 25 : 0) + (/appimage/i.test(name) ? 10 : 0);
    }
    return -1;
  }
  let releasesPromise;
  async function getReleases() {
    if (!releasesPromise) {
      releasesPromise = fetch(API, {headers:{Accept:'application/vnd.github+json'}}).then(r => {
        if (!r.ok) throw new Error(`GitHub returned ${r.status}`);
        return r.json();
      }).then(data => Array.isArray(data) ? data.sort((a,b) => new Date(b.published_at || b.created_at || 0) - new Date(a.published_at || a.created_at || 0)) : []);
    }
    return releasesPromise;
  }
  async function findDownload(os) {
    const releases = await getReleases();
    const matches = [];
    for (const release of releases) {
      for (const asset of (release.assets || [])) {
        const score = scoreAsset(asset, os);
        if (score >= 0) matches.push({release, asset, score});
      }
    }
    matches.sort((a,b) => new Date(b.release.published_at || b.release.created_at || 0) - new Date(a.release.published_at || a.release.created_at || 0) || b.score-a.score);
    return matches[0] || null;
  }
  const downloadButtons = [...document.querySelectorAll('[data-device-download]')];
  async function setDownload(button) {
    const status = document.querySelector('[data-download-status]');
    button.setAttribute('aria-busy','true');
    button.textContent = 'Checking releases…';
    if (status) status.textContent = `Checking the latest Ciel releases for ${label}.`;
    try {
      if (!['android','windows','macos','linux'].includes(platform)) {
        throw new Error(platform === 'ios' ? 'There is no iOS package listed for Ciel at the moment.' : 'Your device type is not recognised automatically.');
      }
      const match = await findDownload(platform);
      if (!match) throw new Error(`No ${label} installer is attached to the published releases yet.`);
      button.textContent = `Download for ${label}`;
      button.removeAttribute('aria-busy');
      button.href = match.asset.browser_download_url;
      button.removeAttribute('data-device-download');
      if (status) status.innerHTML = `Ready: <strong>${escapeHtml(match.asset.name)}</strong> · ${escapeHtml(match.release.name || match.release.tag_name)}.`;
    } catch (error) {
      button.textContent = 'Download';
      button.removeAttribute('aria-busy');
      button.href = LATEST;
      button.target = '_blank';
      button.rel = 'noopener noreferrer';
      if (status) status.textContent = `${error.message} Download opens the latest release page.`;
    }
  }
  downloadButtons.forEach(button => setDownload(button));

  function escapeHtml(s) { return String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c])); }
  function dateLabel(value) {
    if (!value) return 'Date unavailable';
    return new Date(value).toLocaleDateString(undefined,{year:'numeric',month:'short',day:'numeric'});
  }
  const releaseList = document.querySelector('[data-release-list]');
  if (releaseList) {
    getReleases().then(releases => {
      if (!releases.length) { releaseList.innerHTML = '<p class="muted">No public releases are listed yet.</p>'; return; }
      releaseList.innerHTML = releases.map(release => {
        const assets = (release.assets || []).map(asset => `<a class="asset-link" href="${escapeHtml(asset.browser_download_url)}" target="_blank" rel="noopener noreferrer">${escapeHtml(asset.name)} <span class="muted">· ${(asset.size/1048576).toFixed(1)} MB</span></a>`).join('');
        const kinds = (release.assets || []).some(a => /\.apk$|\.exe$|\.msi$|\.dmg$|\.appimage$|\.deb$|\.rpm$/i.test(a.name)) ? 'App build' : 'Resources';
        const badge = release.prerelease ? 'Pre-release' : (release.draft ? 'Draft' : kinds);
        const body = (release.body || '').trim().slice(0,520);
        return `<article class="release-card"><div class="release-top"><div><h3>${escapeHtml(release.name || release.tag_name)}</h3><p>${escapeHtml(release.tag_name)} · ${dateLabel(release.published_at || release.created_at)}</p></div><span class="tag">${escapeHtml(badge)}</span></div>${body ? `<p>${escapeHtml(body)}${(release.body || '').length>520?'…':''}</p>` : ''}<div class="asset-list">${assets || '<span class="muted">No binary assets attached.</span>'}</div><p><a href="${escapeHtml(release.html_url)}" target="_blank" rel="noopener noreferrer">Release notes on GitHub ↗</a></p></article>`;
      }).join('');
    }).catch(error => { releaseList.innerHTML = `<p class="muted">Could not load the release feed (${escapeHtml(error.message)}). <a href="${RELEASES}" target="_blank" rel="noopener noreferrer">Open GitHub Releases ↗</a>.</p>`; });
  }
})();
