// Stand-in for Spotify's Web Playback SDK in emulator checks (CI builds only, see ci/Ci.kt): the same object the app's
// page talks to, playing a quiet tone through the WebView's own media path, so audio focus and the media session behave
// as with the real SDK. Songs are handed over by ci/CiSpotify.kt (window.ciLoad), as Spotify's servers would.
(function () {
  function tone() {
    // (12 s: Chromium treats sounds under 5 s as short prompts, which never take the audio focus)
    var rate = 8000, n = rate * 12;
    var buf = new ArrayBuffer(44 + n * 2), v = new DataView(buf);
    function s(o, t) { for (var i = 0; i < t.length; i++) v.setUint8(o + i, t.charCodeAt(i)); }
    s(0, 'RIFF'); v.setUint32(4, 36 + n * 2, true); s(8, 'WAVEfmt '); v.setUint32(16, 16, true); v.setUint16(20, 1, true);
    v.setUint16(22, 1, true); v.setUint32(24, rate, true); v.setUint32(28, rate * 2, true); v.setUint16(32, 2, true);
    v.setUint16(34, 16, true); s(36, 'data'); v.setUint32(40, n * 2, true);
    for (var i = 0; i < n; i++) v.setInt16(44 + i * 2, Math.round(Math.sin(i * 2 * Math.PI * 220 / rate) * 2000), true);
    return URL.createObjectURL(new Blob([buf], { type: 'audio/wav' }));
  }
  function Player(opts) {
    var self = this, L = {}, tracks = [], idx = 0, paused = true, pos = 0, t0 = 0, ctx = '', shuffle = false, repeat = 0, timer = null;
    var audio = document.createElement('audio');
    audio.loop = true; audio.src = tone(); document.body && document.body.appendChild(audio);
    function now() { return paused ? pos : pos + (performance.now() - t0); }
    function state() {
      var t = tracks[idx];
      if (!t) return null;
      return { paused: paused, position: Math.min(Math.round(now()), t.duration_ms), duration: t.duration_ms, shuffle: shuffle, repeat_mode: repeat,
        context: { uri: ctx }, track_window: { current_track: { id: t.id, uri: t.uri, name: t.name, duration_ms: t.duration_ms, album: t.album, artists: t.artists } } };
    }
    function emit() { var s = state(); (L['player_state_changed'] || []).forEach(function (f) { f(s); }); }
    function run(on) {
      if (on === !paused) return;
      if (on) { t0 = performance.now(); paused = false; var p = audio.play(); if (p && p.catch) p.catch(function (e) { (L['autoplay_failed'] || []).forEach(function (f) { f({ message: '' + e }); }); }); }
      else { pos = now(); paused = true; audio.pause(); }
    }
    // the media element itself was paused or resumed from outside the page (audio focus taken by another player): the SDK
    // reports that as a state, as the real one does
    audio.addEventListener('pause', function () { if (!paused) { pos = now(); paused = true; emit(); } });
    audio.addEventListener('play', function () { if (paused && tracks[idx]) { t0 = performance.now(); paused = false; emit(); } });
    function go(d) {
      if (!tracks.length) return false;
      var n = idx + d;
      if (n >= tracks.length) { if (repeat === 1) n = 0; else { run(false); pos = 0; emit(); return false; } }
      if (n < 0) n = 0;
      idx = n; pos = 0; t0 = performance.now(); emit();
      return true;
    }
    timer = setInterval(function () {
      if (paused || !tracks[idx]) return;
      if (now() >= tracks[idx].duration_ms) { if (repeat === 2) { pos = 0; t0 = performance.now(); emit(); } else go(1); return; }
      emit();
    }, 1000);
    this.addListener = function (n, f) { (L[n] = L[n] || []).push(f); return true; };
    this.connect = function () { setTimeout(function () { (L['ready'] || []).forEach(function (f) { f({ device_id: 'ci-device' }); }); }, 300); return Promise.resolve(true); };
    this.disconnect = function () { clearInterval(timer); audio.pause(); };
    this.activateElement = function () { return Promise.resolve(); };
    this.getCurrentState = function () { return Promise.resolve(state()); };
    this.setVolume = function (v) { audio.volume = Math.max(0, Math.min(1, v)) * 0.05; return Promise.resolve(); };
    this.pause = function () { run(false); emit(); return Promise.resolve(); };
    this.resume = function () { if (tracks[idx]) { run(true); emit(); } return Promise.resolve(); };
    this.togglePlay = function () { if (tracks[idx]) { run(paused); emit(); } return Promise.resolve(); };
    this.seek = function (ms) { pos = Math.max(0, ms); t0 = performance.now(); emit(); return Promise.resolve(); };
    // (a skip starts the song it lands on, as Spotify's own player does, also from pause)
    function skip(d) { if (go(d) && paused) { run(true); emit(); } }
    this.nextTrack = function () { skip(1); return Promise.resolve(); };
    this.previousTrack = function () { skip(-1); return Promise.resolve(); };
    window.ciLoad = function (o) {
      tracks = o.tracks || []; idx = o.index || 0; ctx = o.context || ''; shuffle = !!o.shuffle; repeat = o.repeat || 0;
      pos = o.position || 0; t0 = performance.now(); paused = true; audio.pause();
      if (o.play) run(true);
      emit();
    };
    window.ciSet = function (o) { if ('shuffle' in o) shuffle = !!o.shuffle; if ('repeat' in o) repeat = o.repeat; emit(); };
  }
  window.Spotify = { Player: Player };
  if (window.onSpotifyWebPlaybackSDKReady) window.onSpotifyWebPlaybackSDKReady();
})();
