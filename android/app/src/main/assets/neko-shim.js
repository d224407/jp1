(function () {
  'use strict';
  if (window.__neko) return;
  window.__neko = 1;
  var NIGHT = __NIGHT__;

  // All files ship inside the APK, so no service worker
  try { delete Navigator.prototype.serviceWorker; } catch (e) {}

  // System dark mode for the "system" theme option
  var mm = window.matchMedia.bind(window);
  window.matchMedia = function (q) {
    if (/prefers-color-scheme\s*:\s*dark/.test(q)) {
      return {
        matches: NIGHT, media: q, onchange: null,
        addEventListener: function () {}, removeEventListener: function () {},
        addListener: function () {}, removeListener: function () {},
        dispatchEvent: function () { return false; }
      };
    }
    return mm(q);
  };

  // speechSynthesis -> Android TextToSpeech
  if (window.NekoTTS) {
    var pending = {}, seq = 0;
    var voice = { voiceURI: 'android-ja', name: 'Android Japanese', lang: 'ja-JP', localService: true, default: true };
    var Utter = function (text) {
      this.text = text || ''; this.lang = ''; this.voice = null;
      this.rate = 1; this.pitch = 1; this.volume = 1;
      this.onstart = null; this.onend = null; this.onerror = null;
    };
    var synth = {
      speaking: false, pending: false, paused: false,
      getVoices: function () { return [voice]; },
      addEventListener: function () {}, removeEventListener: function () {},
      speak: function (u) {
        var id = ++seq;
        pending[id] = u;
        synth.speaking = true;
        window.NekoTTS.speak(id, String(u.text), Number(u.rate) || 1);
      },
      cancel: function () { window.NekoTTS.cancel(); },
      pause: function () {}, resume: function () {}
    };
    window.__nekoTtsEvt = function (id, type, err) {
      var u = pending[id];
      if (!u) return;
      if (type === 'start') { if (u.onstart) u.onstart({}); return; }
      delete pending[id];
      synth.speaking = Object.keys(pending).length > 0;
      if (type === 'end') { if (u.onend) u.onend({}); }
      else if (u.onerror) { u.onerror({ error: err }); }
    };
    Object.defineProperty(window, 'speechSynthesis', { value: synth, configurable: true, writable: true });
    window.SpeechSynthesisUtterance = Utter;
  }

  // Blob downloads (progress backup) -> Downloads folder
  if (window.NekoFile) {
    var origClick = HTMLAnchorElement.prototype.click;
    HTMLAnchorElement.prototype.click = function () {
      if (this.hasAttribute('download') && /^blob:/.test(this.href)) {
        var name = this.getAttribute('download') || 'file';
        fetch(this.href).then(function (r) { return r.blob(); }).then(function (b) {
          var fr = new FileReader();
          fr.onload = function () {
            var s = String(fr.result);
            window.NekoFile.save(name, b.type || 'application/octet-stream', s.slice(s.indexOf(',') + 1));
          };
          fr.readAsDataURL(b);
        });
        return;
      }
      return origClick.apply(this, arguments);
    };
  }

  // Status/navigation bar follows the app theme
  function report() {
    try { window.NekoUi.theme(!!(document.body && document.body.classList.contains('dark'))); } catch (e) {}
  }
  document.addEventListener('DOMContentLoaded', function () {
    report();
    new MutationObserver(report).observe(document.body, { attributes: true, attributeFilter: ['class'] });
  });
})();
