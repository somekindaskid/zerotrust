(() => {
  'use strict';
  const palettes = ['lavender', 'ocean', 'grove'];
  const buttons = [...document.querySelectorAll('[data-palette]')];
  function apply(name, announce = false) {
    if (!palettes.includes(name)) name = 'lavender';
    document.documentElement.dataset.theme = name;
    buttons.forEach(button => button.setAttribute('aria-pressed', String(button.dataset.palette === name)));
    if (announce) document.querySelector('#theme-status').textContent = `${name[0].toUpperCase() + name.slice(1)} theme selected.`;
  }
  let saved = 'lavender';
  try { saved = localStorage.getItem('zerotrust-theme') || saved; } catch (_) { /* Preview still works without storage permission. */ }
  apply(saved);
  buttons.forEach(button => button.addEventListener('click', () => {
    const name = button.dataset.palette;
    apply(name, true);
    try { localStorage.setItem('zerotrust-theme', name); } catch (_) { /* Session-only when browser storage is unavailable. */ }
  }));
})();
