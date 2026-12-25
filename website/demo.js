'use strict';
// Presentation state only. The demo has no network or storage dependency.
const root = document.documentElement;
const mode = document.getElementById('mode');
const system = matchMedia('(prefers-color-scheme: dark)');
function apply(theme) {
  root.dataset.theme = theme;
  mode.setAttribute('aria-pressed', String(theme === 'dark'));
  for (const meta of document.querySelectorAll('meta[name="theme-color"]')) {
    meta.content = getComputedStyle(root).getPropertyValue('--bg').trim();
  }
}
let chosen;
try { chosen = localStorage.getItem('kadr-theme'); } catch {}
function sync() {
  apply(['dark', 'light'].includes(chosen) ? chosen : system.matches ? 'dark' : 'light');
}
sync();
mode.hidden = false;
mode.onclick = () => {
  chosen = root.dataset.theme === 'dark' ? 'light' : 'dark';
  apply(chosen);
  try { localStorage.setItem('kadr-theme', chosen); } catch {}
};
system.addEventListener?.('change', sync);
const panels = new Map();
const picker = document.getElementById('switch');
const buttons = [...picker.querySelectorAll('button')];
function select(id) {
  for (const button of buttons) {
    const panel = document.getElementById(button.getAttribute('aria-controls'));
    panel.hidden = panel.id !== id;
    button.setAttribute('aria-pressed', String(!panel.hidden));
  }
}
for (const button of buttons) {
  const id = button.getAttribute('aria-controls');
  panels.set(id, () => select(id));
  button.onclick = () => activate(button);
}
select('windows');
picker.hidden = false;
document.getElementById('work').addEventListener('toggle', event => {
  if (!event.target.open) document.getElementById('follow').open = false;
});

// Keep the examples readable in source order when JavaScript is unavailable.
for (const group of document.querySelectorAll('.options')) {
  const choices = [...group.querySelectorAll('button')];
  function choose(active) {
    for (const button of choices) {
      const panel = document.getElementById(button.getAttribute('aria-controls'));
      panel.hidden = button !== active;
      button.setAttribute('aria-pressed', String(!panel.hidden));
    }
  }
  for (const button of choices) {
    panels.set(button.getAttribute('aria-controls'), () => choose(button));
    button.onclick = () => activate(button);
  }
  choose(choices[0]);
  group.hidden = false;
}

// A shared link can point to a nested example inside a hidden chapter.
function activate(button) {
  const id = button.getAttribute('aria-controls');
  panels.get(id)();
  // Keep the URL shareable without adding a navigation step for every click.
  if (/^https?:$/.test(location.protocol)) history.replaceState(history.state, '', '#' + id);
  syncLanguage();
}

const language = document.querySelector('a.lang');
const alternate = language.getAttribute('href');
function syncLanguage() {
  const id = location.hash.slice(1);
  language.setAttribute('href', alternate + (document.getElementById(id) ? location.hash : ''));
}
function revealTarget() {
  syncLanguage();
  const target = document.getElementById(location.hash.slice(1));
  if (!target || !panels.has(target.id)) return;
  const chapter = target.closest('.chapter');
  if (chapter && chapter !== target) panels.get(chapter.id)();
  panels.get(target.id)();
  const group = document.querySelector('[aria-controls="' + target.id + '"]').parentElement;
  group.scrollIntoView({block:'start'});
}
window.addEventListener('hashchange', revealTarget);
revealTarget();

function comparison(player) {
  const play = player.querySelector('#play');
  const cues = [...player.querySelectorAll('.cue button')];
  const lanes = [...player.querySelectorAll('.lane')];
  const reduced = matchMedia('(prefers-reduced-motion: reduce)');
  const duration = 3800;
  const last = cues.length - 1;
  let step = 0, timer, deadline, remaining = duration;
  let running = false, started = false, finished = false;

  function update() {
    const label = running ? 'pause' : finished ? 'replay' : 'play';
    play.querySelector('span').textContent = play.dataset[label];
    play.querySelector('path').setAttribute('d', running ? 'M6 4h4v16H6zM14 4h4v16h-4z' : 'M7 4v16l13-8Z');
    player.classList.toggle('paused', !running);
  }

  function show(index) {
    step = index;
    remaining = duration;
    finished = false;
    for (const lane of lanes) {
      lane.querySelectorAll('.scene').forEach((scene, i) => { scene.hidden = i !== step; });
    }
    cues.forEach((button, i) => button.setAttribute('aria-pressed', String(i === step)));
    update();
  }

  function pause() {
    if (!running) return;
    clearTimeout(timer);
    remaining = Math.max(0, deadline - performance.now());
    running = false;
    update();
  }

  function schedule() {
    deadline = performance.now() + remaining;
    timer = setTimeout(() => {
      if (step === last) {
        finished = true;
        running = false;
        update();
      } else {
        show(step + 1);
        schedule();
      }
    }, remaining);
  }

  function start() {
    if (running) return;
    started = true;
    if (finished) show(0);
    running = true;
    player.classList.add('playing');
    update();
    schedule();
  }

  function jump(index) {
    started = true;
    pause();
    // Manual navigation always shows the settled frame, including when paused mid-transition.
    player.classList.remove('playing');
    show((index + cues.length) % cues.length);
    const captions = lanes.map(lane => lane.querySelector('.scene:not([hidden]) p').textContent);
    player.querySelector('[role=status]').textContent = cues[step].textContent + '. ' + captions.join(' ');
  }

  cues.forEach((button, i) => { button.onclick = () => jump(i); });
  player.querySelector('#back').onclick = () => jump(step - 1);
  player.querySelector('#next').onclick = () => jump(step + 1);
  play.onclick = () => running ? pause() : start();
  show(0);
  player.querySelector('.transport').hidden = false;
  document.addEventListener('visibilitychange', () => { if (document.hidden) pause(); });
  reduced.addEventListener?.('change', () => jump(step));
  if (!('IntersectionObserver' in window)) return;
  const observer = new IntersectionObserver(([entry]) => {
    const visible = entry.intersectionRatio >= 0.5;
    if (!entry.isIntersecting) pause();
    if (visible && !started && !reduced.matches && !document.hidden) start();
  }, {threshold: [0, 0.5]});
  observer.observe(player);
}
comparison(document.getElementById('player'));
