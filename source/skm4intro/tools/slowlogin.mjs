// Makes a login slow on purpose. It stands between the game and a server and lets only so much through.
//   node slowlogin.mjs <server address> <server port> [KB per second, 300] [hang from second] [hang for seconds]
// Then join localhost:25599 in the game. The counting begins anew with every connection. Ctrl+C ends it.
// A login of the SKM4 pack is about 11 MB: 300 KB/s takes about 40 s, longer than the 30 s after which the game gives up its loading screen.
// Nobody else can reach it: it only listens on this computer.
import net from "node:net";
const [host, port, kb = 300, from = -1, long = 0] = process.argv.slice(2);
if (!host || !port) { console.log("node slowlogin.mjs <server address> <server port> [KB per second] [hang from second] [hang for seconds]"); process.exit(1); }
const listen = +(process.env.PORT || 25599);
net.createServer(game => {
  const server = net.connect(+port, host), began = Date.now(), wait = [];
  let sent = 0, said = 0;
  const tick = setInterval(() => {
    const t = (Date.now() - began) / 1000, hangs = from >= 0 && t >= +from && t < +from + +long;
    let room = hangs ? 0 : kb * 1024 / 20;
    while (room > 0 && wait.length) {
      const b = wait[0], n = Math.min(room, b.length);
      game.write(b.subarray(0, n)); sent += n; room -= n;
      if (n === b.length) wait.shift(); else wait[0] = b.subarray(n);
    }
    // No more than a second of work in advance, or the server would think that everything has arrived.
    if (wait.reduce((a, b) => a + b.length, 0) > kb * 1024) server.pause(); else server.resume();
    if (t - said >= 5) { said = t; console.log(`${t.toFixed(0).padStart(4)} s  ${(sent / 1048576).toFixed(1)} MB${hangs ? "  (hangs)" : ""}`); }
  }, 50);
  const end = () => { clearInterval(tick); game.destroy(); server.destroy(); };
  console.log("connected");
  server.on("data", b => wait.push(b));
  game.on("data", b => server.write(b));
  for (const s of [game, server]) { s.setNoDelay(true); s.on("error", e => { console.log("ended: " + e.code); end(); }); s.on("close", end); }
}).listen(listen, "127.0.0.1", () => console.log(`Join localhost:${listen} in the game. ${kb} KB/s${from >= 0 ? `, hangs from second ${from} for ${long} s` : ""}`));
