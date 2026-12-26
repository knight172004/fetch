package com.knight.fetch.browser

object InjectedScript {
    const val JS = """
(function() {
  if (window.__fetchHooked) return;
  window.__fetchHooked = true;

  function report(url, type) {
    try {
      if (!url || typeof url !== 'string') return;
      if (url.startsWith('blob:') || url.startsWith('data:')) return;
      window.FetchBridge.media(url, type || '');
    } catch (e) {}
  }

  var patterns = ['.m3u8', '.mpd', '.mp4', '.m4v', '.webm', '.mkv', '.mov', '.m4a', '.mp3', '.ogg'];

  function interesting(url) {
    try {
      var clean = String(url).split('#')[0].split('?')[0].toLowerCase();
      for (var i = 0; i < patterns.length; i++) {
        if (clean.endsWith(patterns[i])) return true;
      }
    } catch (e) {}
    return false;
  }

  var originalFetch = window.fetch;
  if (originalFetch) {
    window.fetch = function(input, init) {
      try {
        var url = (typeof input === 'string') ? input : (input && input.url);
        if (interesting(url)) report(url, '');
      } catch (e) {}
      return originalFetch.apply(this, arguments);
    };
  }

  var open = XMLHttpRequest.prototype.open;
  XMLHttpRequest.prototype.open = function(method, url) {
    try { if (interesting(url)) report(url, ''); } catch (e) {}
    return open.apply(this, arguments);
  };

  function scan() {
    try {
      var media = document.querySelectorAll('video, audio, source');
      for (var i = 0; i < media.length; i++) {
        var el = media[i];
        if (el.src) report(el.src, el.tagName.toLowerCase());
        if (el.currentSrc) report(el.currentSrc, el.tagName.toLowerCase());
      }
    } catch (e) {}
  }

  var lastY = -1;
  function scrollTick() {
    try {
      var y = window.scrollY || document.documentElement.scrollTop || 0;
      if (Math.abs(y - lastY) > 4) {
        lastY = y;
        window.FetchBridge.scroll(y);
      }
    } catch (e) {}
  }

  document.addEventListener('DOMContentLoaded', scan);
  window.addEventListener('load', scan);
  setInterval(scan, 1500);
  window.addEventListener('scroll', scrollTick, { passive: true });
  setInterval(scrollTick, 400);
})();
"""
}
