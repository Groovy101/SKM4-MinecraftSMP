// Put into the page of a video player by the TV, once or twice a second. Nothing here ever clicks a button of the page.
// The call at the end is added by the mod: (volume 0..1, seconds since the video began, most lines of the picture)
(function (volume, seconds, lines) {
  var w = window, s = w.__skm4tv;
  if (!s) {
    s = w.__skm4tv = { said: '', ticks: 0, bad: 0 };
    s.run = function () {
      var v = document.querySelector('video'), p = document.getElementById('movie_player'), now = 'wait';
      // Only the players' own messages count: titles of videos and streams stand in the page too and may say anything.
      var box = document.querySelector('.ytp-error'), why = box ? box.innerText : '';
      var text = document.body ? document.body.innerText : '';
      var channel = ((w.location && /(^|\.)twitch\.tv$/.test(w.location.hostname) && /[?&]channel=([^&]+)/.exec(w.location.search)) || [])[1];
      if ((!v || v.readyState < 2) && /Video unavailable|This video is unavailable|Watch video on YouTube|Sign in to confirm|Error #[0-9]{4}|Error [0-9]{3}/.test(why)) now = 'error';
      else if (document.querySelector('[data-a-target="content-classification-gate-overlay"]')) now = 'gate';
      else if (channel && (!v || v.readyState < 2) && text.trim().toLowerCase().indexOf(channel.toLowerCase() + ' is offline') === 0) now = 'offline';
      // And only when it stays for 3 s: a pause for buffering is not the end.
      if (now === 'error' || now === 'offline') { if (++s.bad < 12) now = 'wait'; } else s.bad = 0;
      // The game speaks twice a second. If it hangs or has gone, the sound stops by itself.
      var loud = Date.now() - s.at > 3000 ? 0 : s.volume;
      if (v) {
        v.volume = loud;
        v.muted = loud <= 0;
        var ad = !!(p && p.classList.contains('ad-showing'));
        // Twitch is live, and for a moment its video says that it has a length: a jump then stops the stream.
        var live = !!(w.location && /(^|\.)twitch\.tv$/.test(w.location.hostname)) || v.duration === Infinity || !!(p && p.getVideoData && (p.getVideoData() || {}).isLive);
        if (now === 'wait' && v.readyState >= 2) now = ad ? 'ad' : 'playing';
        if (now !== 'error' && !ad) {
          if (p && p.setPlaybackQualityRange && !s.quality) {
            s.quality = true;
            var q = s.lines <= 360 ? 'medium' : 'large';
            p.setPlaybackQualityRange(q, q);
          }
          var target = s.seconds + (Date.now() - s.at) / 1000;
          // Everybody at the same place. A video that is over starts again, like the film of the TV.
          if (!live && v.duration > 0 && isFinite(v.duration)) {
            target %= v.duration;
            if (Math.abs(v.currentTime - target) > 2 && v.duration - target > 1 && !v.seeking) {
              if (p && p.seekTo) p.seekTo(target, true); else v.currentTime = target;
            }
          }
          if ((v.paused || v.ended) && s.ticks % 4 === 0) {
            if (p && p.playVideo) p.playVideo(); else { var go = v.play(); if (go) go.catch(function () {}); }
          }
        }
      }
      s.ticks++;
      if (now !== s.said || s.ticks % 20 === 0) console.log('SKM4TV ' + (s.said = now));
    };
    setInterval(s.run, 250);
  }
  s.volume = volume;
  s.seconds = seconds;
  s.lines = lines;
  s.at = Date.now();
  var v = document.querySelector('video');
  if (v) { v.volume = volume; v.muted = volume <= 0; }
})
