// Evaluates checks inside the app's WebView over the devtools socket forwarded to :9222.
const mode = process.argv[2];
const pages = await (await fetch('http://127.0.0.1:9222/json')).json();
const page = pages.find((p) => p.url.includes('appassets.androidplatform.net'));
if (!page) { console.error('no game page', pages); process.exit(1); }
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((r, j) => { ws.onopen = r; ws.onerror = j; });
let id = 0;
const evaluate = (expression) => new Promise((resolve) => {
  const my = ++id;
  ws.addEventListener('message', function h(e) {
    const m = JSON.parse(e.data);
    if (m.id !== my) return;
    ws.removeEventListener('message', h);
    resolve(m.result?.result?.value ?? m.result);
  });
  ws.send(JSON.stringify({ id: my, method: 'Runtime.evaluate', params: { expression, awaitPromise: true, returnByValue: true } }));
});

// Read-only against the API: GET /top and the /ws/echo socket, never POST (no junk scores).
const CHECK = `(async () => {
  const r = { url: location.href, title: document.title, canvases: document.querySelectorAll('canvas').length,
    rushPause: typeof window.rushPause, haptic: typeof (window.webkit && webkit.messageHandlers.haptic.postMessage),
    native: typeof window.RushNative, audioHook: typeof window.__rushAudio };
  try { const t = await fetch('https://rush-api.algofunds.in/top?limit=3'); r.topStatus = t.status; r.top = await t.json(); }
  catch (e) { r.topError = String(e); }
  r.ws = await new Promise((ok) => {
    try {
      const s = new WebSocket('wss://rush-api.algofunds.in/ws/echo');
      const to = setTimeout(() => ok('timeout'), 8000);
      s.onopen = () => s.send('ping-android');
      s.onmessage = (e) => { clearTimeout(to); ok('echo:' + e.data); s.close(); };
      s.onerror = () => { clearTimeout(to); ok('error'); };
    } catch (e) { ok(String(e)); }
  });
  try { webkit.messageHandlers.haptic.postMessage('tap'); navigator.vibrate(40); r.hapticCall = 'ok'; } catch (e) { r.hapticCall = String(e); }
  localStorage.setItem('ci.persist', 'kept-' + Date.now());
  r.stored = localStorage.getItem('ci.persist');
  return r;
})()`;
const PERSIST = `({ stored: localStorage.getItem('ci.persist'), keys: Object.keys(localStorage) })`;

const res = await evaluate(mode === 'persist' ? PERSIST : CHECK);
console.log(JSON.stringify(res, null, 2));
ws.close();
const ok = mode === 'persist'
  ? !!(res.stored && res.stored.startsWith('kept-')) && res.keys.includes('colorRush.device')
  : res.canvases > 0 && res.topStatus === 200 && String(res.ws).startsWith('echo:') && res.haptic === 'function' && res.rushPause === 'function';
if (!ok) { console.error('CHECK FAILED'); process.exit(1); }
