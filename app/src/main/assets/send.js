(function(text, special) {
 const c = document.querySelector('#noVNC_canvas, #screen canvas, #noVNC_container canvas, canvas');
 const r = window.rfb || (window.UI && window.UI.rfb);
 if (!c || !document.body.contains(c)) return false;
 const keys = {Enter: 0xff0d, Backspace: 0xff08, Tab: 0xff09, Escape: 0xff1b};
 function send(key) {
  const n = key.codePointAt(0);
  const sym = keys[key] || (n <= 255 ? n : 0x01000000 | n);
  if (r && typeof r.sendKey === 'function') { r.sendKey(sym); return; }
  const options = {key: key, code: 'Unidentified', bubbles: true, cancelable: true};
  c.dispatchEvent(new KeyboardEvent('keydown', options));
  c.dispatchEvent(new KeyboardEvent('keyup', options));
 }
 if (special) send(special); else for (const ch of text) send(ch === '\n' ? 'Enter' : ch);
 return true;
})
