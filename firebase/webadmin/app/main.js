import * as core from './core.js';
import { favourites, viewed, downloads, prefs, cloudCache } from './store.js';

const FIRESTORE = 'https://firestore.googleapis.com/v1/projects/wallora-bc950/databases/(default)/documents/wallpapers?pageSize=300';
const SUPPORT_EMAIL = 'ahmad.qiblawi112@gmail.com';
const IOS = /iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
const STANDALONE = window.matchMedia('(display-mode: standalone)').matches || navigator.standalone === true;

const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => [...r.querySelectorAll(s)];
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const enc = encodeURIComponent;

const ICON = {
  home: 'M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z',
  search: 'M15.5 14h-.79l-.28-.27A6.471 6.471 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z',
  sparkle: 'M19 9l1.25-2.75L23 5l-2.75-1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9zm-7.5.5L9 4 6.5 9.5 1 12l5.5 2.5L9 20l2.5-5.5L17 12l-5.5-2.5zM19 15l-1.25 2.75L15 19l2.75 1.25L19 23l1.25-2.75L23 19l-2.75-1.25L19 15z',
  trend: 'M16 6l2.29 2.29-4.88 4.88-4-4L2 16.59 3.41 18l6-6 4 4 6.3-6.29L22 12V6z',
  heart: 'M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z',
  back: 'M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z',
  lock: 'M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z',
  phone: 'M17 1.01L7 1c-1.1 0-2 .9-2 2v18c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2V3c0-1.1-.9-1.99-2-1.99zM17 19H7V5h10v14z',
  download: 'M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z',
  share: 'M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z',
  close: 'M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z',
  contrast: 'M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18V4c4.41 0 8 3.59 8 8s-3.59 8-8 8z',
};
const svg = (n) => `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="${ICON[n]}"/></svg>`;

const state = { catalog: null, bundled: [], all: [], byId: new Map(), cats: [], navCount: 0, viewName: null, viewArg: null,
  query: '', color: null, styleId: null, only4k: false, tStyle: 0, ctx: [], feedCount: 36, dirty: false, detail: null, pm: { light: null, dark: null, auto: true, strength: 0.7 } };

let toastTimer;
function toast(msg) { const t = $('#toast'); t.textContent = msg; t.classList.add('show'); clearTimeout(toastTimer); toastTimer = setTimeout(() => t.classList.remove('show'), 2600); }
const catTitle = (id) => state.cats.find((c) => c.id === id)?.title || id;

// ---------------------------------------------------------------- building blocks
const heartBtn = (w) => { const on = favourites.has(w.id);
  return `<button class="heart" data-act="fav" data-id="${esc(w.id)}" aria-pressed="${on}" aria-label="${on ? 'Remove from favorites' : 'Add to favorites'}: ${esc(w.title)}">${svg('heart')}</button>`; };
// A light/dark pair is drawn as one picture split down the middle: light on the left, dark on the right.
const img = (w, src) => (!src && w.both && w.thumbLight)
  ? `<span class="pair"><img class="l" src="${esc(w.thumbLight)}" alt="${esc(w.title)}" loading="lazy" decoding="async"><img class="d" src="${esc(w.thumb)}" alt="" loading="lazy" decoding="async"></span>`
  : `<img src="${esc(src || w.thumb)}" alt="${esc(w.title)}" loading="lazy" decoding="async">`;
const card = (w) => `<div class="card" style="--r:${(1 / core.cardRatio(w.id)).toFixed(3)}"><a href="#/w/${enc(w.id)}" aria-label="${esc(w.title)}">${img(w)}</a><span class="shade"></span>${w.uhd ? '<span class="badge">4K</span>' : ''}${heartBtn(w)}</div>`;
const poster = (w, width = 140) => `<div class="poster" style="--w:${width}px"><a href="#/w/${enc(w.id)}" aria-label="${esc(w.title)}">${img(w)}</a><span class="shade"></span><span class="cap">${esc(w.title)}</span>${w.uhd ? '<span class="badge" style="top:8px;bottom:auto">4K</span>' : ''}</div>`;
const ranked = (w, i) => `<div class="ranked">${poster(w, 168)}<span class="rank">${i + 1}</span></div>`;
const hero = (w) => `<div class="hero"><a href="#/w/${enc(w.id)}" aria-label="${esc(w.title)}">${img(w)}</a><span class="shade"></span><div class="meta"><div class="eyebrow">${esc(catTitle(w.cat))}</div><div class="name">${esc(w.title)}</div></div></div>`;
const masonry = (list, id = '') => `<div class="masonry" ${id ? `id="${id}"` : ''}>${list.map(card).join('')}</div>`;
const section = (title, sub, right = '') => `<div class="sec-row"><div><h2 class="section">${esc(title)}</h2>${sub ? `<p class="sub">${esc(sub)}</p>` : ''}</div>${right}</div>`;
const empty = (msg) => `<div class="empty">${esc(msg)}</div>`;

// ---------------------------------------------------------------- views
const VIEWS = {
  home() {
    const day = core.epochDay(), a = state.all;
    const feat = core.featured(a, day, 6), trend = core.trending(a, day, 12), drop = core.dailyDrop(a, day, 8), feed = core.feed(a, day);
    const recent = viewed.all().map((id) => state.byId.get(id)).filter(Boolean).slice(0, 12);
    const picks = core.pick(a, [...favourites.all()], viewed.all(), downloads.all().map((d) => d.id), day, 10);
    state.ctx = feed;
    const date = new Date().toLocaleDateString(undefined, { weekday: 'short', month: 'short', day: 'numeric' });
    return `
      <div class="topbar"><div class="grow"><h1 class="brand">Wallora</h1><p class="tag">Trending wallpapers, fresh every day</p></div>
        <a class="icon-btn" href="#/discover" aria-label="Search">${svg('search')}</a></div>
      <div class="hero-wrap"><div class="hero-track">${feat.map(hero).join('')}</div><div class="dots">${feat.map(() => '<i></i>').join('')}</div></div>
      <a class="pm-card" href="#/pair"><b>Make a light + dark pair</b><span>Turn your own picture into a wallpaper that changes between day and night.</span></a>
      ${section('Trending now', '', '<a class="link" href="#/trending">See all</a>')}<div class="row">${trend.map((w) => poster(w, 138)).join('')}</div>
      ${section('Browse by vibe')}<div class="row">${state.cats.map((c) => `<a class="chip" href="#/c/${c.id}">${c.emoji} ${esc(c.title)}</a>`).join('')}</div>
      ${recent.length ? `${section('Recently viewed')}<div class="row">${recent.map((w) => poster(w, 110)).join('')}</div>` : ''}
      ${section('Picked for you', 'Based on what you favourite, view and download. Stays in this browser.')}<div class="row">${picks.map((w) => poster(w, 150)).join('')}</div>
      ${section("Today's Drop", `A new collection for ${date}`)}<div class="row">${drop.map((w) => poster(w, 176)).join('')}</div>
      ${section('For you', 'A different mix every day')}
      <div id="feed">${masonry(feed.slice(0, state.feedCount))}</div>
      ${feed.length > state.feedCount ? '<div class="more"><button class="btn" data-act="more">Show more</button></div>' : ''}`;
  },

  discover() {
    return `
      <h1 class="page-title">Discover</h1>
      <div class="search">${svg('search')}<input id="q" type="search" inputmode="search" enterkeyhint="search" placeholder="Search wallpapers, styles, vibes" value="${esc(state.query)}" aria-label="Search wallpapers" autocomplete="off">
        <button class="icon-btn clear" data-act="clearq" aria-label="Clear search" ${state.query ? '' : 'hidden'}>${svg('close')}</button></div>
      <div class="swatches" role="group" aria-label="Filter by colour">${core.COLORS.map(([n, hex]) => `<button class="swatch" data-act="color" data-v="${n}" aria-pressed="${state.color === n}" aria-label="${n}" style="background:${hex}"></button>`).join('')}</div>
      <div class="row" role="group" aria-label="Filter by style">
        ${state.all.some((w) => w.uhd) ? `<button class="chip" data-act="only4k" aria-pressed="${state.only4k}">4K Ultra HD</button>` : ''}
        ${core.viralStyles.map((s) => `<button class="chip" data-act="vstyle" data-v="${s.id}" aria-pressed="${state.styleId === s.id}">${s.emoji} ${esc(s.title)}</button>`).join('')}</div>
      <div id="results">${discoverResults()}</div>`;
  },

  c(id) {
    const list = state.all.filter((w) => w.cat === id);
    state.ctx = list;
    return `<div class="topbar"><a class="icon-btn" href="#/discover" aria-label="Back">${svg('back')}</a><h1 class="page-title" style="margin:0">${esc(catTitle(id))}</h1></div>
      <p class="sub" style="margin-top:6px">${list.length} wallpapers</p>${list.length ? masonry(list) : empty('Nothing here yet.')}`;
  },

  trending() {
    const day = core.epochDay(), top = core.trending(state.all, day, 10);
    const dl = new Map(); downloads.all().forEach((d) => dl.set(d.id, (dl.get(d.id) || 0) + 1));
    const mine = [...dl.entries()].sort((a, b) => b[1] - a[1]).map(([id]) => state.byId.get(id)).filter(Boolean).slice(0, 10);
    return `<h1 class="page-title">Trending</h1><p class="sub">Handpicked viral looks, refreshed every ${core.TREND_WINDOW_DAYS} days</p>
      ${section('Top 10 right now')}<div class="row">${top.map(ranked).join('')}</div>
      ${mine.length ? `${section('Your most downloaded')}<div class="row">${mine.map(ranked).join('')}</div>` : ''}
      ${section('Viral styles')}<div class="row">${core.viralStyles.map((s, i) => `<button class="chip" data-act="tstyle" data-v="${i}" aria-pressed="${i === state.tStyle}">${s.emoji} ${esc(s.title)}</button>`).join('')}</div>
      <div id="styleGrid">${styleGrid()}</div>`;
  },

  favorites() {
    const favs = favourites.all(), list = state.all.filter((w) => favs.has(w.id));
    state.ctx = list;
    return `<div class="topbar"><h1 class="page-title grow" style="margin-bottom:0">Favorites</h1><a class="btn" href="#/downloads" style="min-height:42px">Downloads</a></div>
      <p class="sub" style="margin-top:6px">Saved in this browser only.</p>
      ${list.length ? masonry(list) : empty('No favorites yet. Tap the heart on any wallpaper and it will appear here.')}
      <p class="sub" style="margin:28px 0 8px;text-align:center"><a class="link" href="#/credits">Photo credits</a></p>`;
  },

  // CC BY photos need a credit: listed once here instead of on every wallpaper (CC0 and public-domain photos need none).
  credits() {
    const list = state.bundled.filter((w) => w.credit).sort((a, b) => a.title.localeCompare(b.title));
    return `<div class="topbar"><a class="icon-btn" href="#/favorites" aria-label="Back">${svg('back')}</a><h1 class="page-title grow" style="margin:0">Photo credits</h1></div>
      <p class="sub" style="margin-top:6px">Some photos are used under Creative Commons licences and were cropped to fit a phone screen. Thank you to their photographers:</p>
      <div class="list" style="margin-top:14px">${list.map((w) => `<a class="li" href="#/w/${enc(w.id)}">${img(w, w.thumb)}<div><b>${esc(w.title)}</b><span>${esc(w.credit)}${w.license ? ` · ${esc(w.license)}` : ''}</span></div></a>`).join('')}</div>`;
  },

  downloads() {
    const rows = downloads.all();
    return `<div class="topbar"><a class="icon-btn" href="#/favorites" aria-label="Back">${svg('back')}</a><h1 class="page-title grow" style="margin:0">Downloads</h1>
      ${rows.length ? '<button class="link" data-act="dlclear">Clear</button>' : ''}</div>
      ${rows.length ? `<div class="list" style="margin-top:14px">${rows.map((r) => { const w = state.byId.get(r.id);
        return `<a class="li" href="${w ? `#/w/${enc(r.id)}` : '#/downloads'}">${w ? img(w, w.thumb) : '<span style="width:54px"></span>'}<div><b>${esc(w ? w.title : r.id)}</b><span>${esc(r.label)}${r.w ? ` · ${r.w} × ${r.h}` : ''}</span><span>${new Date(r.at).toLocaleString()}</span></div></a>`; }).join('')}</div>`
        : empty('Nothing saved yet. Tap Download on any wallpaper and it will appear here.')}`;
  },

  pair() {
    const p = state.pm;
    return `<div class="topbar"><a class="icon-btn" href="#/home" aria-label="Back">${svg('back')}</a><h1 class="page-title" style="margin:0">Pair maker</h1></div>
      <p class="sub" style="margin-top:6px">Make one wallpaper with a light look and a dark look. Download both, then use the light one by day and the dark one at night.</p>
      <div class="stage pm-stage"><canvas id="pmc" width="540" height="960" aria-label="Pair preview: light on the left, dark on the right"></canvas>
        ${p.light ? '' : '<p class="pm-empty">Choose your light picture first.</p>'}</div>
      <p class="hint" style="text-align:center">Left: light version. Right: dark version.</p>
      ${section('Light version').replace('class="section"', 'class="section" style="font-size:16px;margin-top:10px"')}
      <label class="btn block">${p.light ? 'Change picture' : 'Choose a picture'}<input id="pmLight" type="file" accept="image/*" hidden></label>
      ${section('Dark version').replace('class="section"', 'class="section" style="font-size:16px;margin-top:10px"')}
      <div class="seg" role="group" aria-label="Dark version"><button data-act="pmauto" aria-pressed="${p.auto}">Auto night version</button>
        <label class="seg-label" aria-pressed="${!p.auto}">Choose another picture<input id="pmDark" type="file" accept="image/*" hidden></label></div>
      ${p.auto ? `<div class="field"><label for="pmStrength">Night strength</label><input id="pmStrength" type="range" min="20" max="100" value="${Math.round(p.strength * 100)}"></div>` : ''}
      <div class="actions"><button class="btn primary" data-act="pmsave" ${p.light ? '' : 'disabled'}>${svg('download')} Download pair</button></div>
      <p class="hint">On Android, the Wallora app switches between the two by itself when your phone goes from day to night.</p>`;
  },
};
const AFTER = { home: startHero, pair: drawPair };

function filtered() {
  const q = state.query.trim().toLowerCase(), style = core.viralStyles.find((s) => s.id === state.styleId);
  return state.all.filter((w) => (!state.only4k || w.uhd) && (!state.color || (w.colors || []).includes(state.color)) && (!style || style.matches(w)) &&
    (!q || w.title.toLowerCase().includes(q) || catTitle(w.cat).toLowerCase().includes(q) || (w.tags || []).some((t) => t.toLowerCase().includes(q))));
}
function discoverResults() {
  if (!(state.query.trim() || state.color || state.styleId || state.only4k)) {
    const day = core.epochDay();
    return `<p class="sub" style="margin-top:6px">Browse categories</p><div class="tiles">${state.cats.map((c) => {
      const list = state.all.filter((w) => w.cat === c.id), cover = core.trending(list, day, 1)[0];
      return `<div class="tile"><a href="#/c/${c.id}" aria-label="${esc(c.title)}">${cover ? img(cover) : ''}</a><span class="shade"></span><span class="emoji">${c.emoji}</span><div class="info"><b>${esc(c.title)}</b><span>${list.length} wallpapers</span></div></div>`; }).join('')}</div>`;
  }
  const list = filtered(); state.ctx = list;
  return list.length ? masonry(list) : empty('No wallpapers match. Try another word or colour.');
}
function styleGrid() {
  const s = core.viralStyles[state.tStyle], day = core.epochDay();
  const list = state.all.filter(s.matches).sort((a, b) => core.trendScore(b, day) - core.trendScore(a, day)); state.ctx = list;
  return `${section(`${s.emoji} ${s.title}`, `${list.length} wallpapers`)}${masonry(list)}`;
}

// ---------------------------------------------------------------- home carousel
let heroTimer;
function startHero() {
  const track = $('.hero-track'); if (!track) return;
  const dots = $$('.dots i'), step = () => track.firstElementChild.offsetWidth + 14;
  const setDot = () => { const i = Math.round(track.scrollLeft / step()); dots.forEach((d, k) => d.classList.toggle('on', k === i)); };
  track.addEventListener('scroll', setDot, { passive: true }); setDot();
  heroTimer = setInterval(() => { if (document.hidden || state.detail) return;
    const next = (Math.round(track.scrollLeft / step()) + 1) % track.children.length; track.scrollTo({ left: next * step(), behavior: 'smooth' }); }, 4500);
}

// ---------------------------------------------------------------- pair maker (same as the app's: your photo + a night version)
/** Centre-crops a picture to the phone shape (9:16) at 1080 x 1920, like the app's PairStore.cover. */
function coverCanvas(src, w = 1080, h = 1920) {
  const c = Object.assign(document.createElement('canvas'), { width: w, height: h }), sw = src.width, sh = src.height;
  const target = w / h, have = sw / sh, cw = have > target ? sh * target : sw, ch = have > target ? sh : sw / target;
  c.getContext('2d').drawImage(src, (sw - cw) / 2, (sh - ch) / 2, cw, ch, 0, 0, w, h); return c;
}
/** The app's NightGrade: darker, cooler, a little less colourful, with darker corners. 0 = unchanged, 1 = darkest. */
function nightGrade(src, strength) {
  const s = Math.min(1, Math.max(0, strength)), w = src.width, h = src.height;
  const out = Object.assign(document.createElement('canvas'), { width: w, height: h }), ctx = out.getContext('2d', { willReadFrequently: true });
  ctx.drawImage(src, 0, 0); const data = ctx.getImageData(0, 0, w, h), px = data.data;
  const dim = 1 - 0.62 * s, kr = dim * (1 - 0.24 * s), kg = dim * (1 - 0.10 * s), kb = dim * (1 + 0.08 * s), add = 7 * s, sat = 1 - 0.25 * s;
  for (let i = 0; i < px.length; i += 4) {
    const r = px[i], g = px[i + 1], b = px[i + 2], l = 0.213 * r + 0.715 * g + 0.072 * b;
    px[i] = (l + (r - l) * sat) * kr; px[i + 1] = (l + (g - l) * sat) * kg; px[i + 2] = (l + (b - l) * sat) * kb + add;
  }
  ctx.putImageData(data, 0, 0);
  const v = ctx.createRadialGradient(w / 2, h * 0.45, 0, w / 2, h * 0.45, Math.max(w, h) * 0.75);
  v.addColorStop(0, 'rgba(0,0,12,0)'); v.addColorStop(1, `rgba(0,0,12,${(150 * s / 255).toFixed(3)})`);
  ctx.fillStyle = v; ctx.fillRect(0, 0, w, h); return out;
}
const pmDark = () => (state.pm.auto || !state.pm.dark ? nightGrade(state.pm.light, state.pm.strength) : state.pm.dark);
let pmQueued = false;
function drawPair() {
  const c = $('#pmc'); if (!c || pmQueued) return; pmQueued = true;
  requestAnimationFrame(() => { pmQueued = false; const cv = $('#pmc'), p = state.pm; if (!cv) return;
    const ctx = cv.getContext('2d'), W = cv.width, H = cv.height; ctx.fillStyle = '#1c1b26'; ctx.fillRect(0, 0, W, H);
    if (!p.light) return;
    const small = coverCanvas(p.light, W, H), dark = p.auto || !p.dark ? nightGrade(small, p.strength) : coverCanvas(p.dark, W, H);
    ctx.drawImage(small, 0, 0, W / 2, H, 0, 0, W / 2, H); ctx.drawImage(dark, W / 2, 0, W / 2, H, W / 2, 0, W / 2, H);
    ctx.fillStyle = 'rgba(255,255,255,.85)'; ctx.fillRect(W / 2 - 1, 0, 2, H); });
}
async function pickPicture(file) {
  const bmp = await createImageBitmap(file, { imageOrientation: 'from-image' }); const c = coverCanvas(bmp); bmp.close(); return c;
}
async function savePair() {
  const p = state.pm; if (!p.light) return;
  const light = await new Promise((r) => p.light.toBlob(r, 'image/jpeg', 0.92)), dark = await new Promise((r) => pmDark().toBlob(r, 'image/jpeg', 0.92));
  const stamp = Date.now().toString(36), files = [new File([light], `wallora_pair_${stamp}_light.jpg`, { type: 'image/jpeg' }), new File([dark], `wallora_pair_${stamp}_dark.jpg`, { type: 'image/jpeg' })];
  if (navigator.canShare && navigator.canShare({ files })) {
    try { await navigator.share({ files, title: 'My Wallora pair' }); return; } catch (e) { if (e.name === 'AbortError') return; }
  }
  for (const f of files) { const r = await deliver(f, f.name, 'My Wallora pair'); if (r === 'sheet') return; }   // iPhone: one at a time from the save sheet
  toast('Saved both pictures to your downloads');
}

// ---------------------------------------------------------------- download / share
const loadImage = (u) => new Promise((res, rej) => { const i = new Image(); i.onload = () => res(i); i.onerror = rej; i.src = u; });
// What the preview shows: the bundled copy when there is one (fast, same origin), else the cloud image.
// Light or dark: an explicit Day/Night choice wins, otherwise the device's own day/night setting (like the app).
const deviceLight = () => !(window.matchMedia && matchMedia('(prefers-color-scheme: dark)').matches);
const lightNow = (w, d = state.detail) => core.wantsLight(w, d && d.mode, deviceLight());
const viewUrl = (w, light = lightNow(w)) => (light ? (w.localLight || w.fullLight) : null) || w.local || w.full;
const localUrl = (w, light = lightNow(w)) => (light ? w.localLight : null) || w.local || null;
// The best copy that exists: the cloud original when there is one.
const remoteUrl = (w, light = lightNow(w)) => (w.remote ? ((light && w.fullLight) || w.full) : null);

async function deliver(blob, name, title) {
  const file = new File([blob], name, { type: 'image/jpeg' });
  if (navigator.canShare && navigator.canShare({ files: [file] })) {
    try { await navigator.share({ files: [file], title }); return 'shared'; }
    catch (e) { if (e.name === 'AbortError') return 'cancelled'; /* otherwise fall back below */ }
  }
  const url = URL.createObjectURL(blob);
  if (IOS) { openSaveSheet(url); return 'sheet'; }
  const a = Object.assign(document.createElement('a'), { href: url, download: name }); document.body.append(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 15000); return 'saved';
}
function openSaveSheet(url) {
  openSheet(`<h3>Save to your phone</h3><img class="save-img" src="${esc(url)}" alt="Wallpaper to save">
    <p class="hint">${IOS ? 'Press and hold the picture, then choose <b>Add to Photos</b>.' : 'Press and hold (or right-click) the picture to save it.'}</p>
    <button class="btn block" data-act="closesheet" style="margin-top:8px">Done</button>`);
}
function openDownloadSheet(w) {
  const local = localUrl(w), remote = remoteUrl(w), opts = [];
  if (remote) opts.push(['remote', null, 'Highest quality', 'Highest']);
  else if (w.original) opts.push(['orig', null, '4K Ultra HD · 2160 × 3840', '4K']);   // the same 4K file the app ships
  if (local) opts.push(['local', null, 'Original · 1080 × 1920', 'Original'], ['local', 720, 'Medium · 720p (smaller file)', '720p'], ['local', 480, 'Small · 480p (smallest file)', '480p']);
  const pair = w.both ? `<div class="seg" role="group" aria-label="Version"><button data-act="dpick" data-v="day" aria-pressed="${lightNow(w)}">Light (day)</button><button data-act="dpick" data-v="night" aria-pressed="${!lightNow(w)}">Dark (night)</button></div>` : '';
  openSheet(`<h3>Download quality</h3>${pair}${opts.map(([src, wd, label, tag]) => `<button class="opt" data-act="dl" data-src="${src}" data-w="${wd ?? ''}" data-tag="${tag}">${svg('download')}<span>${label}</span></button>`).join('')}
    ${IOS ? '<p class="hint">On iPhone: after saving, open Photos, tap the picture, then Share → <b>Use as Wallpaper</b>.</p>' : ''}`);
}
/** Fetches a cloud image as a blob. Works only if the storage bucket allows cross-origin reads (see firebase/storage-cors.json). */
async function remoteBlob(url) { try { const r = await fetch(url, { mode: 'cors' }); return r.ok ? await r.blob() : null; } catch (_) { return null; } }
async function runDownload(w, src, width, tag) {
  closeSheet();
  try {
    let blob = null, sw = 0, sh = 0;
    if (src === 'remote') {
      const url = remoteUrl(w), raw = await remoteBlob(url);
      if (!raw) { openSaveSheet(url); downloads.add({ id: w.id, at: Date.now(), label: tag, w: 0, h: 0 }); return; }   // no CORS: let the user press and hold
      const bmp = await createImageBitmap(raw); sw = bmp.width; sh = bmp.height; bmp.close();
      blob = raw.type === 'image/jpeg' ? raw : await toJpeg(await createImageBitmap(raw), sw, sh);
    } else {
      const im = await loadImage(src === 'orig' ? w.original : localUrl(w));
      sw = width && im.naturalWidth > width ? width : im.naturalWidth; sh = Math.round(im.naturalHeight * sw / im.naturalWidth);
      blob = await toJpeg(im, sw, sh);
    }
    const variant = w.both ? (lightNow(w) ? 'light' : 'dark') : '';
    const res = await deliver(blob, `${w.id}${variant ? `_${variant}` : ''}${width ? `_${width}w` : ''}.jpg`, w.title);
    if (res !== 'cancelled') { downloads.add({ id: w.id, at: Date.now(), label: variant ? `${tag} · ${variant}` : tag, w: sw, h: sh }); if (res === 'saved') toast('Saved to your downloads'); }
  } catch (_) { toast("Couldn't save that picture. Try again."); }
}
async function toJpeg(source, w, h) {
  const c = Object.assign(document.createElement('canvas'), { width: w, height: h }); c.getContext('2d').drawImage(source, 0, 0, w, h);
  return new Promise((r) => c.toBlob(r, 'image/jpeg', 0.92));
}
async function shareLink(w) {
  const url = `${location.origin}${location.pathname}#/w/${enc(w.id)}`;
  if (navigator.share) { try { await navigator.share({ title: w.title, text: `${w.title} on Wallora`, url }); } catch (_) { /* cancelled */ } }
  else { try { await navigator.clipboard.writeText(url); toast('Link copied'); } catch (_) { toast(url); } }
}

// ---------------------------------------------------------------- sheet
function openSheet(html) { const s = $('#sheet'); s.innerHTML = `<div class="panel" role="dialog" aria-modal="true">${html}</div>`; s.hidden = false; }
function closeSheet() { const s = $('#sheet'); s.hidden = true; s.innerHTML = ''; }

// ---------------------------------------------------------------- detail
const MOCK_TINTS = ['#4DD0E1', '#FF8A65', '#BA68C8', '#81C784', '#FFD54F', '#64B5F6'];
function openDetail(id) {
  const w = state.byId.get(id);
  if (!w) { toast("That wallpaper isn't available."); history.replaceState(null, '', '#/home'); route(); return; }
  if (!state.detail || state.detail.id !== id) state.detail = { id, mode: 'split', lock: false, home: false, zoom: false };
  viewed.add(id); drawDetail();
}
function closeDetail() { if (!state.detail) return; state.detail = null; const d = $('#detail'); d.hidden = true; d.innerHTML = '';
  if (state.dirty) { state.dirty = false; show(state.viewName, state.viewArg, true); } }
function drawDetail() {
  const d = state.detail, w = d && state.byId.get(d.id); if (!w) return;
  const fav = favourites.has(w.id), now = new Date();
  $('#detail').innerHTML = `
    ${w.both && d.mode === 'split'
      ? `<img class="bg l ${d.zoom ? 'zoom' : ''}" src="${esc(viewUrl(w, true))}" alt="${esc(w.title)}" decoding="async"><img class="bg d ${d.zoom ? 'zoom' : ''}" src="${esc(viewUrl(w, false))}" alt="" decoding="async"><span class="seam" aria-hidden="true"></span>`
      : `<img class="bg ${d.zoom ? 'zoom' : ''}" src="${esc(viewUrl(w))}" alt="${esc(w.title)}" decoding="async">`}
    ${d.home ? `<div class="home-sim" aria-hidden="true"><div class="pill"></div><div class="grid">${Array.from({ length: 20 }, (_, i) => `<span class="app" style="background:${MOCK_TINTS[i % 6]}"></span>`).join('')}</div></div>` : ''}
    ${d.lock ? `<div class="lock-sim" aria-hidden="true"><div class="clock">${now.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', hour12: false })}</div><div class="date">${now.toLocaleDateString(undefined, { weekday: 'long', day: 'numeric', month: 'long' })}</div>${svg('lock')}<small>Swipe up to unlock</small></div>` : ''}
    <div class="scrim"></div>
    <div class="top"><button class="icon-btn" data-act="dback" aria-label="Back">${svg('back')}</button>
      <button class="icon-btn" data-act="dlock" aria-pressed="${d.lock}" aria-label="Lock screen preview">${svg('lock')}</button>
      <button class="icon-btn" data-act="dhome" aria-pressed="${d.home}" aria-label="Home screen preview">${svg('phone')}</button>
      <button class="icon-btn" data-act="dzoom" aria-pressed="${d.zoom}" aria-label="Zoom" style="font-weight:800;font-size:13px">${d.zoom ? '1x' : '2x'}</button>
      ${w.both ? `<button class="icon-btn" data-act="dtheme" aria-pressed="${d.mode !== 'split'}" aria-label="Switch view: split, light or dark">${svg('contrast')}</button>` : ''}
      <span style="flex:1"></span>
      <button class="icon-btn ${fav ? 'heart-on' : ''}" data-act="fav" data-id="${esc(w.id)}" aria-pressed="${fav}" aria-label="${fav ? 'Remove from favorites' : 'Add to favorites'}">${svg('heart')}</button></div>
    <div class="bottom"><h1>${esc(w.title)}</h1><a class="cat" href="#/c/${esc(w.cat)}">${esc(catTitle(w.cat))}</a>
      <div class="buttons"><button class="btn primary" data-act="dlsheet">${svg('download')} Download</button><button class="btn" data-act="dshare">${svg('share')} Share</button></div>
      <a class="report" href="mailto:${SUPPORT_EMAIL}?subject=${enc('Report: ' + w.title)}&body=${enc(`I'd like to report this wallpaper.\n\nTitle: ${w.title}\nId: ${w.id}\nReason: `)}">Report this wallpaper</a></div>`;
  $('#detail').hidden = false;
}
function stepDetail(dir) {
  const list = state.ctx.some((w) => w.id === state.detail?.id) ? state.ctx : state.all, i = list.findIndex((w) => w.id === state.detail.id), next = list[i + dir];
  if (next) { state.detail = { id: next.id, mode: 'split', lock: state.detail.lock, home: state.detail.home, zoom: false }; history.replaceState(null, '', `#/w/${enc(next.id)}`); viewed.add(next.id); drawDetail(); }
}

// ---------------------------------------------------------------- routing & actions
const TAB_OF = { c: 'discover', downloads: 'favorites', pair: 'home', credits: 'favorites' };
const TITLES = { home: 'Wallora — trending wallpapers, fresh every day', discover: 'Discover — Wallora', pair: 'Pair maker — Wallora', credits: 'Photo credits — Wallora', trending: 'Trending — Wallora', favorites: 'Favorites — Wallora', downloads: 'Downloads — Wallora' };
function renderTabs(active) {
  $('#tabs').innerHTML = [['home', 'Home', 'home'], ['discover', 'Discover', 'search'], ['trending', 'Trending', 'trend'], ['favorites', 'Favorites', 'heart']]
    .map(([r, l, i]) => `<a href="#/${r}" ${r === active ? 'aria-current="page"' : ''}>${svg(i)}<span>${l}</span></a>`).join('');
}
function show(name, arg, keepScroll = false) {
  clearInterval(heroTimer); if (!VIEWS[name]) name = 'home';
  state.viewName = name; state.viewArg = arg;
  const y = window.scrollY; $('#view').innerHTML = VIEWS[name](arg); renderTabs(TAB_OF[name] || name);
  AFTER[name]?.(); document.title = TITLES[name] || (name === 'c' ? `${catTitle(arg)} — Wallora` : 'Wallora');
  window.scrollTo(0, keepScroll ? y : 0);
}
function route() {
  const [name, arg] = location.hash.replace(/^#\/?/, '').split('/'), a = arg ? decodeURIComponent(arg) : null;
  state.navCount++;
  if (name === 'w') { if (!state.viewName) show('home'); openDetail(a); return; }
  closeSheet(); closeDetail(); show(name || 'home', a);
}
function setAll(list) { state.all = list; state.byId = new Map(list.map((w) => [w.id, w])); }
function refreshView() { if (state.detail) state.dirty = true; else if (state.viewName && state.viewName !== 'pair') show(state.viewName, state.viewArg, true); }

const ACTIONS = {
  fav(t) {
    const id = t.dataset.id, w = state.byId.get(id), on = favourites.toggle(id);
    $$(`[data-act="fav"][data-id="${CSS.escape(id)}"]`).forEach((b) => { b.setAttribute('aria-pressed', on); b.classList.toggle('heart-on', on && !!b.closest('#detail'));
      b.setAttribute('aria-label', `${on ? 'Remove from favorites' : 'Add to favorites'}${b.closest('#detail') ? '' : `: ${w?.title ?? ''}`}`); });
    if (state.viewName === 'favorites' && !state.detail) show('favorites', null, true);
  },
  more() { state.feedCount += 36; const feed = core.feed(state.all, core.epochDay());
    $('#feed').innerHTML = masonry(feed.slice(0, state.feedCount)); if (feed.length <= state.feedCount) $('.more')?.remove(); },
  clearq() { state.query = ''; const q = $('#q'); q.value = ''; q.focus(); syncSearch(); },
  color(t) { state.color = state.color === t.dataset.v ? null : t.dataset.v; $$('.swatch').forEach((s) => s.setAttribute('aria-pressed', s.dataset.v === state.color)); syncSearch(); },
  vstyle(t) { state.styleId = state.styleId === t.dataset.v ? null : t.dataset.v; $$('[data-act="vstyle"]').forEach((s) => s.setAttribute('aria-pressed', s.dataset.v === state.styleId)); syncSearch(); },
  only4k(t) { state.only4k = !state.only4k; t.setAttribute('aria-pressed', state.only4k); syncSearch(); },
  tstyle(t) { state.tStyle = Number(t.dataset.v); $$('[data-act="tstyle"]').forEach((s) => s.setAttribute('aria-pressed', Number(s.dataset.v) === state.tStyle)); $('#styleGrid').innerHTML = styleGrid(); },
  dlclear() { downloads.clear(); show('downloads', null, true); },
  pmauto() { state.pm.auto = true; show('pair', null, true); },
  async pmsave() { try { await savePair(); } catch (_) { toast("Couldn't save the pair. Try again."); } },
  closesheet: closeSheet,
  dback() { if (state.navCount > 1) history.back(); else location.hash = '#/home'; },
  dlock() { state.detail.lock = !state.detail.lock; if (state.detail.lock) state.detail.home = false; drawDetail(); },
  dhome() { state.detail.home = !state.detail.home; if (state.detail.home) state.detail.lock = false; drawDetail(); },
  dzoom() { state.detail.zoom = !state.detail.zoom; drawDetail(); },
  dtheme() { const d = state.detail; d.mode = core.nextMode(d.mode); drawDetail();
    toast(d.mode === 'split' ? 'Light and dark side by side' : d.mode === 'day' ? 'Light version (day)' : 'Dark version (night)'); },
  dpick(t) { state.detail.mode = t.dataset.v; drawDetail(); openDownloadSheet(state.byId.get(state.detail.id)); },
  dlsheet() { openDownloadSheet(state.byId.get(state.detail.id)); },
  dl(t) { runDownload(state.byId.get(state.detail.id), t.dataset.src, t.dataset.w ? Number(t.dataset.w) : null, t.dataset.tag); },
  dshare() { shareLink(state.byId.get(state.detail.id)); },
};
function syncSearch() { $('#results').innerHTML = discoverResults(); $('.clear')?.toggleAttribute('hidden', !state.query); }

document.addEventListener('click', (e) => { if (e.target.id === 'sheet') return closeSheet(); const t = e.target.closest('[data-act]'); if (t) { e.preventDefault(); ACTIONS[t.dataset.act]?.(t); } });
document.addEventListener('input', (e) => {
  if (e.target.id === 'q') { state.query = e.target.value; syncSearch(); }
  if (e.target.id === 'pmStrength') { state.pm.strength = Number(e.target.value) / 100; drawPair(); }
});
document.addEventListener('change', async (e) => {
  const id = e.target.id; if ((id !== 'pmLight' && id !== 'pmDark') || !e.target.files[0]) return;
  try { const c = await pickPicture(e.target.files[0]);
    if (id === 'pmLight') state.pm.light = c; else { state.pm.dark = c; state.pm.auto = false; }
    show('pair', null, true);
  } catch (_) { toast("That picture couldn't be opened. Try another one."); }
});
document.addEventListener('load', (e) => { if (e.target.tagName === 'IMG') e.target.classList.add('in'); }, true);
document.addEventListener('error', (e) => { if (e.target.tagName === 'IMG') e.target.classList.add('in'); }, true);
document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape') { if (!$('#sheet').hidden) closeSheet(); else if (state.detail) ACTIONS.dback(); }
  if (state.detail && $('#sheet').hidden && e.key === 'ArrowRight') stepDetail(1);
  if (state.detail && $('#sheet').hidden && e.key === 'ArrowLeft') stepDetail(-1);
});
// swipe between wallpapers in the detail view
let sx = 0, sy = 0;
$('#detail').addEventListener('pointerdown', (e) => { sx = e.clientX; sy = e.clientY; });
$('#detail').addEventListener('pointerup', (e) => { const dx = e.clientX - sx, dy = e.clientY - sy;
  if (Math.abs(dx) > 60 && Math.abs(dx) > Math.abs(dy) * 1.4 && !e.target.closest('button, a')) stepDetail(dx < 0 ? 1 : -1); });
window.addEventListener('hashchange', route);

// ---------------------------------------------------------------- install hint
function showBanner(text, actionLabel, action) {
  if (prefs.get('bannerDismissed', false)) return;
  const b = $('#banner'); b.innerHTML = `<p>${text}</p>${actionLabel ? `<button class="btn primary" style="min-height:38px;padding:0 16px" id="bAct">${actionLabel}</button>` : ''}<button class="icon-btn" id="bX" aria-label="Dismiss">${svg('close')}</button>`;
  b.hidden = false; $('#bX').onclick = () => { b.hidden = true; prefs.set('bannerDismissed', true); }; if (actionLabel) $('#bAct').onclick = () => { b.hidden = true; action(); };
}
window.addEventListener('beforeinstallprompt', (e) => { e.preventDefault(); setTimeout(() => showBanner('Install Wallora for one-tap access.', 'Install', () => e.prompt()), 5000); });
if (IOS && !STANDALONE) setTimeout(() => showBanner('Add Wallora to your Home Screen: tap <b>Share</b>, then <b>Add to Home Screen</b>.', null), 6000);

// ---------------------------------------------------------------- cloud catalogue
async function loadCloud() {
  let json = null;
  try {
    const ctrl = new AbortController(), timer = setTimeout(() => ctrl.abort(), 8000);
    let docs = [], url = FIRESTORE;
    for (let i = 0; i < 5; i++) {
      const r = await fetch(url, { signal: ctrl.signal }); if (!r.ok) throw new Error(`HTTP ${r.status}`);
      const j = await r.json(); docs = docs.concat(j.documents || []); if (!j.nextPageToken) break; url = `${FIRESTORE}&pageToken=${enc(j.nextPageToken)}`;
    }
    clearTimeout(timer); json = { documents: docs }; cloudCache.set(json);
  } catch (_) { json = cloudCache.get()?.json || null; }   // offline: fall back to the last copy we saw
  return json ? core.parseCloud(json, state.catalog.taxonomy, state.cats.map((c) => c.id), state.catalog.retired) : [];
}

// ---------------------------------------------------------------- boot
(async function boot() {
  try {
    state.catalog = await (await fetch('catalog.json', { cache: 'no-cache' })).json();
  } catch (_) { $('#view').innerHTML = empty("Couldn't load Wallora. Check your connection and reload."); return; }
  state.cats = state.catalog.categories;
  state.bundled = state.catalog.wallpapers.map((w) => { const full = `img/f/${w.id}.webp`, light = w.both ? `img/f/${w.id}~l.webp` : null;
    return { ...w, thumb: `img/t/${w.id}.webp`, thumbLight: w.both ? `img/t/${w.id}~l.webp` : null, full, fullLight: light, local: full, localLight: light,
      original: w.uhd ? `img/o/${w.id}.webp` : null }; });
  setAll(state.bundled); route();
  loadCloud().then((cloud) => { if (cloud.length) { setAll(core.mergeCatalog(cloud, state.bundled)); refreshView(); } });
  if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js').catch(() => {});
})();
