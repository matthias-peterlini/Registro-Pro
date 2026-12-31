// Gira in ogni pagina del registro e passa all'app ciò che la pagina mostra già allo studente.
// Legge soltanto: non tocca moduli, password o cookie, e non fa richieste sue.
(function () {
  var bridge = window.registroProBridge;
  if (window.__registroPro || !bridge) return;
  var MAX = 3000000;
  function post(o) { try { bridge.postMessage(JSON.stringify(o)); } catch (e) {} }
  function json(url, body) {
    if (typeof body === 'string' && body.length < MAX && /^\s*[\[{]/.test(body)) post({ type: 'json', url: String(url), body: body });
  }

  var realFetch = window.fetch;
  if (realFetch) window.fetch = function () {
    return realFetch.apply(this, arguments).then(function (r) {
      try {
        if (/json/i.test(r.headers.get('content-type') || '')) r.clone().text().then(function (t) { json(r.url, t); }, function () {});
      } catch (e) {}
      return r;
    });
  };
  var realSend = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.send = function () {
    this.addEventListener('load', function () {
      try {
        if (this.responseType === '' || this.responseType === 'text') json(this.responseURL, this.responseText);
        else if (this.responseType === 'json') json(this.responseURL, JSON.stringify(this.response));
      } catch (e) {}
    });
    return realSend.apply(this, arguments);
  };

  var last = '';
  function snapshot() {
    if (!document.body) return;
    var pw = Array.prototype.some.call(document.querySelectorAll('input[type=password]'), function (i) { return i.offsetParent !== null; });
    if (pw) { last = ''; post({ type: 'login', url: location.href }); return; } // la pagina di accesso non si legge
    var html = document.documentElement.outerHTML;
    if (html === last || html.length > MAX) return;
    last = html;
    var links = Array.prototype.slice.call(document.querySelectorAll('a[href]'), 0, 400).map(function (a) {
      return { href: a.href, text: (a.innerText || a.title || a.getAttribute('aria-label') || '').trim().slice(0, 80) };
    });
    post({ type: 'html', url: location.href, body: html, links: links });
  }
  window.__registroPro = snapshot;

  // Guida: lo studente indica un campo toccandolo. Il tocco non deve aprire né fare nulla sul sito.
  var picking = null;
  function unmark(field) {
    var old = document.querySelectorAll(field ? '[data-rp="' + field + '"]' : '[data-rp]');
    Array.prototype.forEach.call(old, function (e) { e.removeAttribute('data-rp'); e.style.outline = ''; });
  }
  function block(e) {
    if (!picking) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    if (e.type !== 'click') return;
    var t = e.target.nodeType === 1 ? e.target : e.target.parentElement;
    if (!t || t === document.body || t === document.documentElement) return;
    unmark(picking);
    t.setAttribute('data-rp', picking);
    t.style.outline = '3px solid #6750a4';
    var field = picking;
    picking = null;
    post({ type: 'picked', url: location.href, body: field });
  }
  ['click', 'mousedown', 'mouseup', 'pointerdown', 'pointerup'].forEach(function (n) { window.addEventListener(n, block, true); });
  window.__registroProGuida = {
    pick: function (field) { picking = field; },
    stop: function () { picking = null; unmark(); },
    send: function () { picking = null; if (document.querySelector('input[type=password]')) return; post({ type: 'example', url: location.href, body: document.documentElement.outerHTML }); unmark(); }
  };

  var timer = 0;
  function later() { clearTimeout(timer); timer = setTimeout(snapshot, 700); }
  function start() {
    snapshot();
    new MutationObserver(later).observe(document.documentElement, { childList: true, subtree: true, characterData: true });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();
