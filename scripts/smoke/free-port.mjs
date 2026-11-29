// Prints the preferred port when it can be bound, otherwise an ephemeral free port.
import net from 'node:net';

const preferred = Number(process.argv[2] ?? 58080);
const tryListen = (port) => new Promise((resolve) => {
  const s = net.createServer();
  s.once('error', () => resolve(null));
  s.listen(port, () => {
    const p = s.address().port;
    s.close(() => resolve(p));
  });
});
console.log((await tryListen(preferred)) ?? (await tryListen(0)));
