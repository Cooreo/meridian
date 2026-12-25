/* Meridian site runtime: navigation, interactive orbit, scroll story, demos, latest APK. */
(function () {
  'use strict';
  var reduced = window.matchMedia('(prefers-reduced-motion: reduce)');
  var pageCache = Object.create(null);
  var listeners = [];
  var G = window.gsap;
  var ST = window.ScrollTrigger;
  if (G && ST) G.registerPlugin(ST);

  function on(fn) { listeners.push(fn); }
  function cleanup() {
    listeners.forEach(function (fn) { try { fn(); } catch (e) {} });
    listeners = [];
    if (ST) ST.getAll().forEach(function (t) { t.kill(); });
  }

  function sameOrigin(url) {
    try { return new URL(url, location.href).origin === location.origin; } catch (e) { return false; }
  }
  function isPage(url) {
    var u = new URL(url, location.href);
    return u.pathname.endsWith('.html') || u.pathname.endsWith('/') || !u.pathname.split('/').pop().includes('.');
  }
  function activate(nav, pathname) {
    nav.querySelectorAll('a[data-page]').forEach(function (a) {
      var p = new URL(a.getAttribute('href'), location.href).pathname;
      a.classList.toggle('active', p === pathname || (p.endsWith('/index.html') && pathname.endsWith('/')));
    });
  }
  function initPage() {
    cleanup();
    initScroll();
    initHeroOrbit();
    initBlob();
    initBarAndLab();
    initReveal();
    initDownload();
  }
  function swap(html, href, push) {
    var doc = new DOMParser().parseFromString(html, 'text/html');
    var main = document.querySelector('main');
    if (!main || !doc.querySelector('main')) { location.href = href; return; }
    main.innerHTML = doc.querySelector('main').innerHTML;
    document.title = doc.title;
    var nav = document.querySelector('nav.links');
    if (nav) activate(nav, new URL(href, location.href).pathname);
    if (push) history.pushState({ url: href }, '', href);
    window.scrollTo({ top: 0, behavior: 'instant' });
    initPage();
  }
  function fetchPage(url) {
    var cached = pageCache[url];
    if (cached) return Promise.resolve(cached);
    return fetch(url, { cache: 'default' }).then(function (r) {
      if (!r.ok) throw new Error('HTTP ' + r.status);
      return r.text();
    }).then(function (html) { pageCache[url] = html; return html; });
  }
  function go(url, push, transition) {
    function apply() { fetchPage(url).then(function (html) { swap(html, url, push); }).catch(function () { location.href = url; }); }
    if (!reduced.matches && document.startViewTransition && transition) document.startViewTransition(apply);
    else apply();
  }
  document.addEventListener('click', function (e) {
    var a = e.target.closest ? e.target.closest('a[data-page]') : null;
    if (!a || e.defaultPrevented || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
    if (!sameOrigin(a.href) || !isPage(a.href) || a.href === location.href) return;
    var x = e.clientX != null ? e.clientX : window.innerWidth / 2;
    var y = e.clientY != null ? e.clientY : window.innerHeight / 2;
    document.documentElement.style.setProperty('--blob-x', x + 'px');
    document.documentElement.style.setProperty('--blob-y', y + 'px');
    e.preventDefault();
    go(a.href, true, true);
  });
  window.addEventListener('popstate', function (e) {
    go((e.state && e.state.url) || location.href, false, true);
  });

  var COLORS = ['#6FA8C7', '#8FA6BD', '#C9A86A', '#7FB2A8', '#9E97BF', '#B08A8A', '#7C8BA0'];
  var NODES = [
    { ring: 0, angle: 215, r: 9, color: COLORS[0], title: 'Board review', when: 'In 2 hours' },
    { ring: 1, angle: 320, r: 11, color: COLORS[2], title: 'Dentist', when: 'Tomorrow 15:00' },
    { ring: 1, angle: 85, r: 8, color: COLORS[3], title: 'Coffee with Ana', when: 'Next week' },
    { ring: 2, angle: 150, r: 12, color: COLORS[0], title: 'Quarterly planning', when: 'This month' },
    { ring: 3, angle: 265, r: 9, color: COLORS[5], title: 'Annual renewal', when: 'Next year' },
    { ring: 4, angle: 35, r: 13, color: COLORS[2], title: 'Flight to Rome', when: '10 Jan 2027' },
    { ring: 4, angle: 130, r: 8, color: COLORS[4], title: 'Tax filing', when: 'Beyond' }
  ];
  var RINGS = [0.22, 0.40, 0.58, 0.76, 0.94];
  var RING_NAMES = ['TODAY', 'WEEK', 'MONTH', 'YEAR', 'BEYOND'];
  var state = { pos: 0.42, hover: -1, filter: null, scroll: 0 };

  function fit(canvas) {
    var dpr = Math.min(window.devicePixelRatio || 1, 2);
    var w = canvas.clientWidth, h = canvas.clientHeight;
    if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
      canvas.width = Math.round(w * dpr); canvas.height = Math.round(h * dpr);
    }
    return { w: w, h: h, dpr: dpr };
  }

  function drawOrbit(canvas, opts) {
    if (!canvas) return [];
    var ctx = canvas.getContext('2d');
    var m = fit(canvas), w = m.w, h = m.h;
    ctx.setTransform(m.dpr, 0, 0, m.dpr, 0, 0);
    ctx.clearRect(0, 0, w, h);
    var cx = opts.cx != null ? opts.cx : w / 2;
    var cy = opts.cy != null ? opts.cy : h / 2;
    var maxR = Math.min(w, h) * (opts.scale || 0.46);
    var t = reduced.matches ? 0 : performance.now() / 1000;
    var glow = ctx.createRadialGradient(cx, cy, 1, cx, cy, maxR * 1.18);
    glow.addColorStop(0, 'rgba(233,162,75,.11)');
    glow.addColorStop(.65, 'rgba(109,158,199,.03)');
    glow.addColorStop(1, 'rgba(8,9,12,0)');
    ctx.fillStyle = glow; ctx.beginPath(); ctx.arc(cx, cy, maxR * 1.18, 0, 7); ctx.fill();

    RINGS.forEach(function (f, i) {
      var r = Math.max(1, maxR * f);
      ctx.strokeStyle = i === 0 ? 'rgba(233,162,75,.48)' : 'rgba(157,152,142,.24)';
      ctx.lineWidth = 1;
      ctx.beginPath(); ctx.arc(cx, cy, r, 0, 7); ctx.stroke();
      var sweep = (t * (8 + i * 3) + i * 68) % 360;
      ctx.strokeStyle = 'rgba(233,162,75,' + (0.16 + (4 - i) * 0.03) + ')';
      ctx.lineWidth = 1.6;
      ctx.beginPath(); ctx.arc(cx, cy, r, sweep * Math.PI / 180, (sweep + 30) * Math.PI / 180); ctx.stroke();
      if (opts.labels) {
        ctx.fillStyle = 'rgba(157,152,142,.8)';
        ctx.font = '500 9px "JetBrains Mono", monospace';
        ctx.fillText(RING_NAMES[i], cx + 6, cy - r - 5);
      }
    });
    if (opts.axes) {
      ctx.strokeStyle = 'rgba(157,152,142,.10)';
      ctx.beginPath(); ctx.moveTo(cx - maxR, cy); ctx.lineTo(cx + maxR, cy);
      ctx.moveTo(cx, cy - maxR); ctx.lineTo(cx, cy + maxR); ctx.stroke();
    }
    var pulse = reduced.matches ? 0 : Math.sin(t * 2) * 2;
    ctx.fillStyle = 'rgba(8,9,12,.95)'; ctx.beginPath(); ctx.arc(cx, cy, 30, 0, 7); ctx.fill();
    ctx.strokeStyle = 'rgba(233,162,75,.85)'; ctx.lineWidth = 1.5;
    ctx.beginPath(); ctx.arc(cx, cy, 30 + pulse * .3, 0, 7); ctx.stroke();
    ctx.fillStyle = '#E9A24B'; ctx.font = '500 10px "JetBrains Mono", monospace'; ctx.textAlign = 'center';
    ctx.fillText('NOW', cx, cy - 2);
    ctx.fillStyle = '#F3EFE6'; ctx.font = '10px "JetBrains Mono", monospace';
    ctx.fillText(new Date().toTimeString().slice(0, 5), cx, cy + 14);
    ctx.textAlign = 'left';

    var placed = [];
    NODES.forEach(function (n, idx) {
      var shift = (state.pos - 0.42) * (idx % 2 ? -0.07 : 0.07);
      var r = maxR * Math.max(0.14, Math.min(0.98, RINGS[n.ring] + shift));
      var drift = reduced.matches ? 0 : Math.sin(t * 0.45 + idx * 1.7) * 2.6;
      var a = (n.angle + drift) * Math.PI / 180;
      var x = cx + Math.cos(a) * r, y = cy + Math.sin(a) * r;
      var dim = state.filter && n.color !== state.filter;
      var active = state.hover === idx;
      var rad = n.r * (active ? 1.35 : 1);
      placed.push({ x: x, y: y, r: Math.max(rad + 8, 18), node: n, idx: idx });
      ctx.fillStyle = dim ? 'rgba(157,152,142,.04)' : 'rgba(233,162,75,.10)';
      ctx.beginPath(); ctx.arc(x, y, rad * 2.2, 0, 7); ctx.fill();
      ctx.fillStyle = dim ? 'rgba(157,152,142,.25)' : n.color;
      ctx.beginPath(); ctx.arc(x, y, rad, 0, 7); ctx.fill();
      ctx.strokeStyle = active ? '#F3EFE6' : 'rgba(243,239,230,.35)';
      ctx.lineWidth = active ? 2 : 1; ctx.stroke();
      if (active || (opts.alwaysLabel && !dim)) {
        ctx.font = '500 10px "Inter", sans-serif';
        ctx.fillStyle = '#F3EFE6';
        var text = n.title;
        var tw = ctx.measureText(text).width;
        var lx = x + rad + 10, ly = y + 3;
        if (lx + tw > w - 8) lx = x - rad - 10 - tw;
        ctx.fillText(text, lx, ly);
        if (active) {
          ctx.font = '9px "JetBrains Mono", monospace';
          ctx.fillStyle = '#E9A24B'; ctx.fillText(n.when, lx, ly + 13);
        }
      }
    });
    return placed;
  }

  function initHeroOrbit() {
    var canvas = document.getElementById('hero-orbit');
    if (!canvas) return;
    var placed = [];
    function frame() {
      placed = drawOrbit(canvas, { cx: canvas.clientWidth * (canvas.clientWidth < 700 ? 0.68 : 0.75), cy: canvas.clientHeight * (canvas.clientWidth < 700 ? 0.68 : 0.48), scale: 0.42 });
      requestAnimationFrame(frame);
    }
    if (!reduced.matches) requestAnimationFrame(frame);
    else placed = drawOrbit(canvas, { cx: canvas.clientWidth * (canvas.clientWidth < 700 ? 0.68 : 0.75), cy: canvas.clientHeight * (canvas.clientWidth < 700 ? 0.68 : 0.48), scale: 0.42 });
    canvas.addEventListener('pointermove', function (e) {
      var rect = canvas.getBoundingClientRect();
      var x = e.clientX - rect.left, y = e.clientY - rect.top;
      var hit = -1;
      placed.forEach(function (p) { if (Math.hypot(x - p.x, y - p.y) <= p.r) hit = p.idx; });
      state.hover = hit;
      canvas.style.cursor = hit >= 0 ? 'pointer' : 'default';
    });
    canvas.addEventListener('pointerleave', function () { state.hover = -1; });
    canvas.addEventListener('click', function () {
      if (state.hover >= 0) {
        var n = NODES[state.hover];
        var out = document.getElementById('hero-selection');
        if (out) out.textContent = n.title + ' · ' + n.when;
      }
    });
    on(function () { state.hover = -1; });
  }

  function initBlob() {
    var canvas = document.getElementById('blob-canvas');
    if (!canvas) return;
    var ctx = canvas.getContext('2d');
    var amp = 0, phase = 0, speaking = false, startAt = 0;
    var line = 'Boss, the event Board review is close to happening. In three hours and twelve minutes.';
    var subtitle = document.getElementById('demo-subtitle');
    var play = document.getElementById('demo-play');
    var cancelled = false;
    if (play) play.addEventListener('click', function () {
      if (speaking) return;
      speaking = true; startAt = performance.now();
      if (subtitle) subtitle.textContent = '';
      var idx = 0;
      var timer = setInterval(function () {
        if (cancelled) { clearInterval(timer); return; }
        idx = Math.min(line.length, idx + 3);
        if (subtitle) subtitle.textContent = line.slice(0, idx);
        if (idx >= line.length) { clearInterval(timer); speaking = false; }
      }, reduced.matches ? 1 : 28);
      if ('speechSynthesis' in window && !reduced.matches) {
        try {
          var u = new SpeechSynthesisUtterance(line.replace(/^Boss, /, ''));
          u.rate = 1.02; u.pitch = 0.95;
          u.onend = function () { speaking = false; };
          window.speechSynthesis.cancel();
          window.speechSynthesis.speak(u);
        } catch (e) {}
      }
    });
    function frame(ts) {
      if (cancelled) return;
      var m = fit(canvas), w = m.w, h = m.h;
      ctx.setTransform(m.dpr, 0, 0, m.dpr, 0, 0);
      ctx.clearRect(0, 0, w, h);
      var t = reduced.matches ? 0 : ts / 1000;
      if (speaking) {
        var el = (ts - startAt) / 1000;
        amp = reduced.matches ? 0.4 : Math.max(0.08, (Math.sin(el * 16) * .5 + .5) * (Math.sin(el * 2.4) * .5 + .5) * .9);
      } else {
        amp = reduced.matches ? 0.12 : 0.12 + 0.06 * Math.sin(t * 1.4);
      }
      phase += 0.016;
      var cx = w / 2, cy = h / 2, base = Math.min(w, h) * 0.31;
      var g = ctx.createRadialGradient(cx, cy, base * .2, cx, cy, base * 2.1);
      g.addColorStop(0, 'rgba(233,162,75,' + (0.13 + amp * 0.18) + ')');
      g.addColorStop(1, 'rgba(233,162,75,0)');
      ctx.fillStyle = g; ctx.beginPath(); ctx.arc(cx, cy, base * 2.1, 0, 7); ctx.fill();
      [1.45, 1.78].forEach(function (mult, i) {
        ctx.strokeStyle = 'rgba(233,162,75,' + (0.18 - i * .06) + ')';
        ctx.lineWidth = 1; ctx.beginPath(); ctx.arc(cx, cy, base * mult, 0, 7); ctx.stroke();
      });
      ctx.beginPath();
      for (var i = 0; i <= 72; i++) {
        var a = i / 72 * Math.PI * 2;
        var wave = Math.sin(a * 3 + phase * 1.2) * .05 + Math.cos(a * 5 - phase * 1.7) * .032 + Math.sin(a * 7 + phase * 2.1) * .018;
        var r = base * (1 + wave * (0.45 + amp * 1.6) + amp * .10 * Math.sin(a * 2 + phase * 2.6));
        var x = cx + Math.cos(a) * r, y = cy + Math.sin(a) * r;
        if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
      }
      ctx.closePath();
      var grad = ctx.createLinearGradient(cx - base, cy - base, cx + base, cy + base);
      grad.addColorStop(0, 'rgba(233,162,75,.45)');
      grad.addColorStop(.55, 'rgba(41,33,24,.92)');
      grad.addColorStop(1, 'rgba(8,9,12,.98)');
      ctx.fillStyle = grad; ctx.fill();
      ctx.strokeStyle = 'rgba(255,201,122,.75)'; ctx.lineWidth = 1.5; ctx.stroke();
      requestAnimationFrame(frame);
    }
    requestAnimationFrame(frame);
    on(function () {
      cancelled = true;
      if ('speechSynthesis' in window) { try { window.speechSynthesis.cancel(); } catch (e) {} }
    });
  }

  function formatRemaining(seconds) {
    if (seconds >= 365 * 86400) {
      var yrs = Math.floor(seconds / (365 * 86400));
      var mos = Math.floor((seconds % (365 * 86400)) / (30 * 86400));
      return yrs + 'y ' + mos + 'm';
    }
    if (seconds >= 86400) return Math.floor(seconds / 86400) + 'd ' + Math.floor((seconds % 86400) / 3600) + 'h';
    var h = Math.floor(seconds / 3600), m = Math.floor((seconds % 3600) / 60), s = Math.floor(seconds % 60);
    return [h, m, s].map(function (n) { return String(n).padStart(2, '0'); }).join(':');
  }

  function initBarAndLab() {
    var slider = document.getElementById('range-slider');
    var fill = document.getElementById('bar-fill');
    var bar = document.getElementById('signature-bar');
    var clock = document.getElementById('bar-clock');
    var barTitle = document.getElementById('bar-title');
    var lab = document.getElementById('lab-orbit');
    if (slider && fill && clock) {
      function renderBar() {
        var v = parseFloat(slider.value) / 1000;
        state.pos = v;
        var seconds = 10 * Math.pow((10 * 365 * 86400) / 10, v);
        fill.style.width = (4 + 88 * v).toFixed(2) + '%';
        clock.textContent = formatRemaining(seconds);
        bar.classList.toggle('expanded', seconds <= 86400);
        if (barTitle) barTitle.textContent = seconds <= 86400 ? 'Board review · live countdown' : 'Event horizon · time remaining';
        if (lab) drawOrbit(lab, { labels: true, axes: true });
      }
      slider.addEventListener('input', renderBar);
      renderBar();
    } else if (lab) {
      drawOrbit(lab, { labels: true, axes: true });
      if (!reduced.matches) {
        (function loop() { if (document.getElementById('lab-orbit')) { drawOrbit(lab, { labels: true, axes: true }); requestAnimationFrame(loop); } })();
      }
    }
    document.querySelectorAll('.cat-chip').forEach(function (chip) {
      chip.addEventListener('click', function () {
        var active = chip.getAttribute('aria-pressed') === 'true';
        document.querySelectorAll('.cat-chip').forEach(function (c) { c.setAttribute('aria-pressed', 'false'); });
        state.filter = active ? null : chip.dataset.color;
        if (!active) chip.setAttribute('aria-pressed', 'true');
        if (lab) drawOrbit(lab, { labels: true, axes: true });
      });
    });
  }

  function initScroll() {
    var path = document.querySelector('.scroll-progress');
    var storyBar = document.querySelector('.story-bar');
    var storyFill = storyBar ? storyBar.querySelector('.fill') : null;
    var storyClock = storyBar ? storyBar.querySelector('.clock') : null;
    function update() {
      var max = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
      var p = Math.min(1, Math.max(0, window.scrollY / max));
      if (path) path.style.width = (p * 100).toFixed(2) + '%';
      var story = document.querySelector('.story');
      if (story && storyBar && storyFill) {
        var rect = story.getBoundingClientRect();
        var sp = Math.min(1, Math.max(0, (window.innerHeight * 0.6 - rect.top) / Math.max(1, rect.height)));
        storyFill.style.width = (8 + 92 * sp).toFixed(2) + '%';
        storyBar.classList.toggle('expanded', sp > 0.72);
        if (storyClock) storyClock.textContent = formatRemaining(10 * Math.pow((10 * 365 * 86400) / 10, sp));
      }
      if (!G && !reduced.matches) document.querySelectorAll('.reveal').forEach(visibleIfNear);
    }
    window.addEventListener('scroll', update, { passive: true });
    on(function () { window.removeEventListener('scroll', update); });
    update();
    if (G && ST && !reduced.matches && document.querySelector('.story-stage')) {
      ST.matchMedia('(min-width: 961px)').add('all', function () {
        ST.create({ trigger: '.story', start: 'top top', end: 'bottom bottom', pin: '.story-stage', pinSpacing: false, scrub: 0.4 });
      });
    }
  }

  function visibleIfNear(el) {
    var r = el.getBoundingClientRect();
    if (r.top < window.innerHeight * 0.9 && r.bottom > 0) el.classList.add('visible');
  }
  function initReveal() {
    var els = document.querySelectorAll('.reveal');
    if (reduced.matches || !('IntersectionObserver' in window)) {
      els.forEach(function (el) { el.classList.add('visible'); });
      return;
    }
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) { if (entry.isIntersecting) { entry.target.classList.add('visible'); io.unobserve(entry.target); } });
    }, { threshold: 0.12 });
    els.forEach(function (el) { io.observe(el); visibleIfNear(el); });
    on(function () { io.disconnect(); });
  }

  function initDownload() {
    var btn = document.getElementById('download-btn');
    if (!btn) return;
    var info = document.getElementById('download-info');
    var versionEl = document.getElementById('download-version');
    var steps = document.getElementById('install-steps');
    var fallback = { versionName: '4.0', versionCode: 4, fileName: 'meridian-v4.apk',
      sizeBytes: 19296053, sha256: 'd9cb8ee915bf6e473e7a7ed28d60e2bd24eb4d247a0c34b598dbb4d8c28db34c' };
    function setInfo(data) {
      btn.setAttribute('href', './app/release/' + data.fileName);
      btn.setAttribute('download', data.fileName);
      if (versionEl) versionEl.textContent = 'Version ' + data.versionName + ' · build ' + data.versionCode +
        ' · ' + (data.sizeBytes / 1048576).toFixed(1) + ' MB';
      if (info) info.textContent = 'SHA-256: ' + data.sha256;
      if (steps) steps.textContent = 'sha256sum ' + data.fileName + '  # expect ' + data.sha256;
    }
    setInfo(fallback);
    fetch('./app/release/latest.json', { cache: 'no-store' }).then(function (r) {
      if (!r.ok) throw new Error('no manifest'); return r.json();
    }).then(function (d) { if (d.versionCode >= fallback.versionCode) setInfo(d); }).catch(function () {});
    fetch('https://api.github.com/repos/Cooreo/meridian/contents/app/release', { cache: 'no-store' })
      .then(function (r) { if (!r.ok) throw new Error('api'); return r.json(); })
      .then(function (arr) {
        var best = null;
        arr.forEach(function (item) {
          var m = /^meridian-v(\d+)\.apk$/.exec(item.name || '');
          if (m && (!best || Number(m[1]) > best.code)) best = { code: Number(m[1]), file: item.name, size: item.size };
        });
        if (best && best.code >= fallback.versionCode) {
          btn.setAttribute('href', './app/release/' + best.file);
          btn.setAttribute('download', best.file);
          if (versionEl) versionEl.textContent = 'Latest published · build ' + best.code +
            ' · ' + (best.size / 1048576).toFixed(1) + ' MB';
        }
      }).catch(function () {});
  }

  var nav = document.querySelector('nav.links');
  if (nav) activate(nav, location.pathname);
  initPage();
})();
