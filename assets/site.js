/* Meridian site runtime: subpath-safe navigation, fluid transitions, hero demos, latest APK. */
(function () {
  'use strict';
  var reduced = window.matchMedia('(prefers-reduced-motion: reduce)');
  var pageCache = Object.create(null);
  var currentUrl = location.href;

  function sameOrigin(url) {
    try { return new URL(url, location.href).origin === location.origin; } catch (e) { return false; }
  }
  function isPage(url) {
    var u = new URL(url, location.href);
    return u.pathname.endsWith('.html') || u.pathname.endsWith('/') || !u.pathname.split('/').pop().includes('.');
  }
  function parsePage(html) {
    var doc = new DOMParser().parseFromString(html, 'text/html');
    return { title: doc.title, main: doc.querySelector('main'), html: html };
  }
  function activate(nav, pathname) {
    nav.querySelectorAll('a[data-page]').forEach(function (a) {
      var p = new URL(a.getAttribute('href'), location.href).pathname;
      a.classList.toggle('active', p === pathname || (p.endsWith('/index.html') && pathname.endsWith('/')));
    });
  }
  function initPage(doc) {
    initDemo(doc);
    initDownload(doc);
  }

  function swap(parsed, href, push) {
    var main = document.querySelector('main');
    if (!main || !parsed.main) { location.href = href; return; }
    main.innerHTML = parsed.main.innerHTML;
    document.title = parsed.title;
    var nav = document.querySelector('nav.links');
    if (nav) activate(nav, new URL(href, location.href).pathname);
    currentUrl = href;
    if (push) history.pushState({ url: href }, '', href);
    window.scrollTo({ top: 0, behavior: 'instant' });
    initPage(document);
  }

  function navigate(href, event) {
    if (!sameOrigin(href) || !isPage(href)) return false;
    var url = new URL(href, location.href).href;
    if (url === location.href) return false;
    var x = event && event.clientX != null ? event.clientX : window.innerWidth / 2;
    var y = event && event.clientY != null ? event.clientY : window.innerHeight / 2;
    document.documentElement.style.setProperty('--blob-x', x + 'px');
    document.documentElement.style.setProperty('--blob-y', y + 'px');

    function go() {
      var cached = pageCache[url];
      if (cached) { swap(cached, url, true); return; }
      fetch(url, { cache: 'default' }).then(function (r) {
        if (!r.ok) throw new Error('HTTP ' + r.status);
        return r.text();
      }).then(function (html) {
        var parsed = parsePage(html);
        pageCache[url] = parsed;
        swap(parsed, url, true);
      }).catch(function () { location.href = url; });
    }
    if (!reduced.matches && document.startViewTransition) {
      document.startViewTransition(go);
    } else {
      go();
    }
    return true;
  }

  window.addEventListener('click', function (e) {
    var a = e.target.closest ? e.target.closest('a[href]') : null;
    if (!a || e.defaultPrevented || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
    if (a.hasAttribute('download') || a.target === '_blank') return;
    if (navigate(a.getAttribute('href'), e)) e.preventDefault();
  });
  window.addEventListener('popstate', function (e) {
    var url = (e.state && e.state.url) || location.href;
    var cached = pageCache[url];
    if (cached) {
      if (!reduced.matches && document.startViewTransition) {
        document.startViewTransition(function () { swap(cached, url, false); });
      } else swap(cached, url, false);
    } else {
      fetch(url).then(function (r) { return r.text(); }).then(function (html) {
        var parsed = parsePage(html);
        pageCache[url] = parsed;
        swap(parsed, url, false);
      }).catch(function () { location.reload(); });
    }
  });

  function initDemo(doc) {
    var canvas = doc.getElementById('blob-canvas');
    if (canvas) {
      var ctx = canvas.getContext('2d');
      var amp = 0, phase = 0, speaking = false, startAt = 0;
      var subtitle = doc.getElementById('demo-subtitle');
      var line = 'Boss, the event Board review is close to happening. In three hours and twelve minutes.';
      var play = doc.getElementById('demo-play');
      if (play) play.addEventListener('click', function () {
        speaking = true; startAt = performance.now();
        subtitle.textContent = '';
        var idx = 0;
        var timer = setInterval(function () {
          idx = Math.min(line.length, idx + 3);
          subtitle.textContent = line.slice(0, idx);
          if (idx >= line.length) { clearInterval(timer); speaking = false; }
        }, reduced.matches ? 1 : 28);
      });
      function frame(ts) {
        var dpr = Math.min(window.devicePixelRatio || 1, 2);
        var w = canvas.clientWidth, h = canvas.clientHeight;
        if (canvas.width !== w * dpr || canvas.height !== h * dpr) {
          canvas.width = w * dpr; canvas.height = h * dpr;
        }
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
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
        g.addColorStop(0, 'rgba(111,168,199,' + (0.12 + amp * 0.16) + ')');
        g.addColorStop(1, 'rgba(111,168,199,0)');
        ctx.fillStyle = g; ctx.beginPath(); ctx.arc(cx, cy, base * 2.1, 0, 7); ctx.fill();
        [1.45, 1.75].forEach(function (m, i) {
          ctx.strokeStyle = 'rgba(111,168,199,' + (0.18 - i * .06) + ')';
          ctx.lineWidth = 1; ctx.beginPath(); ctx.arc(cx, cy, base * m, 0, 7); ctx.stroke();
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
        grad.addColorStop(0, 'rgba(111,168,199,.34)');
        grad.addColorStop(.55, 'rgba(37,50,68,.92)');
        grad.addColorStop(1, 'rgba(11,22,40,.96)');
        ctx.fillStyle = grad; ctx.fill();
        ctx.strokeStyle = 'rgba(111,168,199,.7)'; ctx.lineWidth = 1.5; ctx.stroke();
        requestAnimationFrame(frame);
      }
      requestAnimationFrame(frame);
    }

    var slider = doc.getElementById('range-slider');
    var fill = doc.getElementById('bar-fill');
    var bar = doc.getElementById('signature-bar');
    var clock = doc.getElementById('bar-clock');
    var barTitle = doc.getElementById('bar-title');
    var orbit = doc.getElementById('orbit-canvas');
    if (slider && fill && clock) {
      function renderBar() {
        var v = parseFloat(slider.value); // 0..1000 log scale: 10 s -> 10 years
        var seconds = 10 * Math.pow((10 * 365 * 86400) / 10, v / 1000);
        var frac = 0.04 + 0.88 * (v / 1000);
        fill.style.width = (frac * 100).toFixed(2) + '%';
        var remaining = seconds;
        var label;
        if (remaining >= 365 * 86400) {
          var yrs = Math.floor(remaining / (365 * 86400));
          var mos = Math.floor((remaining % (365 * 86400)) / (30 * 86400));
          label = yrs + 'y ' + mos + 'm';
        } else if (remaining >= 86400) {
          label = Math.floor(remaining / 86400) + 'd ' + Math.floor((remaining % 86400) / 3600) + 'h';
        } else {
          var h = Math.floor(remaining / 3600), m = Math.floor((remaining % 3600) / 60), s = Math.floor(remaining % 60);
          label = [h, m, s].map(function (n) { return String(n).padStart(2, '0'); }).join(':');
        }
        clock.textContent = label;
        bar.classList.toggle('expanded', seconds <= 86400);
        barTitle.textContent = seconds <= 86400 ? 'Board review · Dec 24, 2026 · 14:30' : 'Annual milestone';
        if (orbit) drawOrbit(orbit, v / 1000);
      }
      slider.addEventListener('input', renderBar);
      renderBar();
    }
    function drawOrbit(canvas, pos) {
      var ctx = canvas.getContext('2d');
      var dpr = Math.min(window.devicePixelRatio || 1, 2);
      var w = canvas.clientWidth, h = canvas.clientHeight;
      if (canvas.width !== w * dpr || canvas.height !== h * dpr) { canvas.width = w * dpr; canvas.height = h * dpr; }
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0); ctx.clearRect(0, 0, w, h);
      var cx = w / 2, cy = h / 2, maxR = Math.min(w, h) * 0.46;
      var labels = ['TODAY', 'THIS WEEK', 'THIS MONTH', 'THIS YEAR', 'BEYOND'];
      [.22, .40, .58, .76, .94].forEach(function (f, i) {
        ctx.strokeStyle = i === 0 ? 'rgba(111,168,199,.45)' : 'rgba(43,61,86,.75)';
        ctx.lineWidth = 1; ctx.beginPath(); ctx.arc(cx, cy, maxR * f, 0, 7); ctx.stroke();
        ctx.fillStyle = '#9FB2C7'; ctx.font = '700 9px Inter, sans-serif';
        ctx.fillText(labels[i], cx + 6, cy - maxR * f - 4);
      });
      ctx.strokeStyle = 'rgba(43,61,86,.4)';
      ctx.beginPath(); ctx.moveTo(cx - maxR, cy); ctx.lineTo(cx + maxR, cy);
      ctx.moveTo(cx, cy - maxR); ctx.lineTo(cx, cy + maxR); ctx.stroke();
      ctx.fillStyle = '#173149'; ctx.beginPath(); ctx.arc(cx, cy, 30, 0, 7); ctx.fill();
      ctx.strokeStyle = '#6FA8C7'; ctx.lineWidth = 1.5; ctx.stroke();
      ctx.fillStyle = '#6FA8C7'; ctx.font = '700 10px Inter, sans-serif'; ctx.textAlign = 'center';
      ctx.fillText('NOW', cx, cy - 2);
      ctx.fillStyle = '#EAF0F6'; ctx.font = '11px Inter, sans-serif'; ctx.fillText('09:41', cx, cy + 14);
      ctx.textAlign = 'left';
      var nodes = [[0.22, 215, 9, '#6FA8C7'], [0.40, 320, 12, '#C9A86A'], [0.40, 85, 8, '#7FB2A8'],
                   [0.58, 150, 12, '#6FA8C7'], [0.76, 255, 9, '#8FA6BD'], [0.94, 40, 13, '#C9A86A']];
      nodes.forEach(function (n) {
        var a = n[1] * Math.PI / 180, r = maxR * (n[0] + (pos - 0.5) * 0.05);
        var x = cx + Math.cos(a) * r, y = cy + Math.sin(a) * r;
        ctx.fillStyle = 'rgba(111,168,199,.12)'; ctx.beginPath(); ctx.arc(x, y, n[2] * 2, 0, 7); ctx.fill();
        ctx.fillStyle = n[3]; ctx.beginPath(); ctx.arc(x, y, n[2], 0, 7); ctx.fill();
        ctx.strokeStyle = 'rgba(234,240,246,.4)'; ctx.lineWidth = 1; ctx.stroke();
      });
    }
  }

  function initDownload(doc) {
    var btn = doc.getElementById('download-btn');
    if (!btn) return;
    var info = doc.getElementById('download-info');
    var versionEl = doc.getElementById('download-version');
    function setInfo(data) {
      btn.setAttribute('href', './app/release/' + data.fileName);
      btn.setAttribute('download', data.fileName);
      if (versionEl) versionEl.textContent = 'Version ' + data.versionName + ' · build ' + data.versionCode +
        ' · ' + (data.sizeBytes / 1048576).toFixed(1) + ' MB';
      if (info) info.textContent = 'SHA-256: ' + data.sha256;
    }
    // Known newest build — works offline immediately, upgraded by manifest/API.
    var fallback = { versionName: '3.0', versionCode: 3, fileName: 'meridian-v3.apk',
      sizeBytes: 18218659, sha256: '2242bd528632468256ab7dcb17d186ac629098f8b9c070b14a83e4603ee7c0a5' };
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
          if (versionEl) versionEl.textContent = 'Version from repository · build ' + best.code +
            ' · ' + (best.size / 1048576).toFixed(1) + ' MB';
        }
      }).catch(function () {});
  }

  var nav = document.querySelector('nav.links');
  if (nav) activate(nav, location.pathname);
  initPage(document);
})();
