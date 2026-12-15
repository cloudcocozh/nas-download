// Appearance updates mutate the existing terminal. They never reset input, output or SSH state.
let suiteAppearance = null;
let suiteTranscript = '';
const suiteOriginalOutput = output;
const suiteOriginalRestore = restoreSession;
const suiteOriginalClear = clearScreen;
const suiteOriginalConnection = setConnection;
// Reuse the existing controls and handlers in a single, quiet terminal toolbar.
const suiteAutomatic = document.querySelector('.automatic');
const suiteToolbar = document.querySelector('.terminalbar');
suiteToolbar.replaceChild(suiteAutomatic, suiteToolbar.firstElementChild);
const suiteIdentity = document.querySelector('.identity');
document.querySelector('.connection > div').insertBefore(suiteIdentity, document.getElementById('badge'));
const suiteSettings = document.querySelector('header .icon');
suiteSettings.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="m9 3-1 3-3 1-2 3 2 2-1 3 2 3 3-1 2 3h3l1-3 3-1 2-3-2-2 1-3-2-3-3 1-2-3z"/><circle cx="12" cy="12" r="3"/></svg>';
setHost = function(name, user, host) {
  document.querySelector('.connection b').textContent = name || 'SSH 主机';
  const identity = [user, host].filter(value => value && value.trim()).join(' @ ');
  suiteIdentity.textContent = identity;
  suiteIdentity.title = identity;
  suiteIdentity.hidden = !identity;
};
setHost('', '', '');
output = function(text) {
  suiteTranscript = (suiteTranscript + text).slice(-262144);
  suiteOriginalOutput(text);
};
restoreSession = function(text) {
  suiteTranscript = text.slice(-262144);
  suiteOriginalRestore(text);
};
clearScreen = function() { suiteTranscript = ''; suiteOriginalClear(); };
function syncSession(text) {
  if (text === suiteTranscript) return;
  if (text.startsWith(suiteTranscript)) { output(text.slice(suiteTranscript.length)); return; }
  // The service bounds its history. Retain the current terminal when the common tail is still available.
  if (suiteTranscript.length >= 4096) {
    const tail = suiteTranscript.slice(-4096), offset = text.lastIndexOf(tail);
    if (offset >= 0 && suiteTranscript.endsWith(text.slice(0, offset + tail.length))) {
      output(text.slice(offset + tail.length)); return;
    }
  }
  // A changed session or output exceeding the service's retained history needs a real resync.
  restoreSession(text);
}
setConnection = function(text) {
  suiteOriginalConnection(text);
  // Normal disconnected guidance belongs in the status, not a repeated red error row.
  const ordinary = text === '未连接' || text === '已断开' ||
    text === '已断开 · 点击连接可重连' || text === '未连接 · 请在设置中配置密码或私钥并连接';
  if (ordinary) document.getElementById('error').hidden = true;
  document.getElementById('badge').setAttribute('aria-label', text);
  if (suiteAppearance) document.getElementById('dot').style.background = connected ? suiteAppearance.success : suiteAppearance.muted;
};
function applySuiteAppearance(p) {
  if (!p || !['clean','poster','compact'].includes(p.style)) return;
  suiteAppearance = p;
  const viewport = term.buffer.active.viewportY;
  const selection = term.getSelectionPosition();
  const selectedText = term.getSelection();
  const root = document.documentElement;
  const skin = p.skin || 'classic';
  const radius = skin === 'classic' ? ({clean:12,poster:16,compact:8}[p.style]) : p.radius;
  const controlRadius = skin === 'classic' ? ({clean:8,poster:12,compact:8}[p.style]) : (skin === 'brutalist' ? 0 : skin === 'mono' ? 2 : skin === 'glass' ? 18 : skin === 'clay' ? 20 : 16);
  const variables = {'--bg':p.bg,'--panel':p.surface2,'--text':p.ink,'--muted':p.muted,'--accent':p.accent,'--border':p.border,
    '--suite-surface':p.surface,'--suite-surface2':p.surface2,'--suite-danger':p.danger,'--suite-success':p.success,
    '--suite-radius':radius+'px','--control-radius':controlRadius+'px','--suite-gap':p.gap+'px','--suite-on-accent':p.onAccent || (p.dark?p.bg:'#ffffff')};
  for (const [key,value] of Object.entries(variables)) root.style.setProperty(key,value);
  root.style.colorScheme = p.dark ? 'dark' : 'light';
  document.body.dataset.suiteStyle = skin === 'classic' ? p.style : skin;
  document.body.dataset.suiteMode = p.dark ? 'dark' : 'light';
  document.body.dataset.suiteSkin = skin;
  document.body.style.background = skin === 'classic' ? '' : skin === 'glass'
    ? (p.dark ? 'linear-gradient(135deg,#0A1026,#141742 52%,#101930)' : 'linear-gradient(135deg,#F1F5FF,#FFF9F5 52%,#EAF2FF)') : p.bg;
  const ansi = p.dark ? {
    black:'#151d2a',red:'#ff8491',green:'#80dbaa',yellow:'#edd28a',blue:'#83b8ff',magenta:'#d6a0ed',cyan:'#6cd9df',white:'#d5dce6',
    brightBlack:'#8795aa',brightRed:'#ffadb4',brightGreen:'#a5f2c6',brightYellow:'#ffe5ad',brightBlue:'#b2d1ff',brightMagenta:'#ecc4ff',brightCyan:'#a1f0f2',brightWhite:'#ffffff'
  } : {
    black:'#263547',red:'#ab2437',green:'#206b3e',yellow:'#85600b',blue:'#235cad',magenta:'#7e3d94',cyan:'#176d78',white:'#65778b',
    brightBlack:'#586a80',brightRed:'#c13b4b',brightGreen:'#2b7b4e',brightYellow:'#976d12',brightBlue:'#306cb9',brightMagenta:'#914ca5',brightCyan:'#207d87',brightWhite:'#8796a7'
  };
  term.options.theme = {...ansi,background:p.surface,foreground:p.ink,cursor:p.accent,cursorAccent:p.surface,
    selectionBackground:p.accent+'55',selectionInactiveBackground:p.accent+'33'};
  document.getElementById('dot').style.background = connected ? p.success : p.muted;
  // CSS and bottom navigation can change rows. Keep the reader's position and selection after fitting.
  requestAnimationFrame(() => requestAnimationFrame(() => {
    term.scrollToLine(viewport);
    if (selection && selectedText && term.getSelection() !== selectedText) {
      const length = (selection.end.y-selection.start.y)*term.cols+selection.end.x-selection.start.x;
      if (length > 0) term.select(selection.start.x,selection.start.y,length);
    }
  }));
}
