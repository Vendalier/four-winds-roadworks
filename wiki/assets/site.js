'use strict';
const find = selector => document.querySelector(selector);
const each = (selector, run) => document.querySelectorAll(selector).forEach(run);
const language = document.documentElement.lang;
const about = find('#query');
const results = find('.matches');

function lookup() {
  const normalize = value => value.normalize('NFKC').toLocaleLowerCase(language);
  const terms = normalize(about.value.trim()).split(/\s+/);
  results.replaceChildren();
  for (const [name, url, copy] of window.roadIndex || []) {
    const content = normalize(name + ' ' + copy);
    if (terms.every(term => content.includes(term))) {
      const entry = document.createElement('a');
      entry.href = url;
      entry.textContent = name;
      results.append(entry);
    }
  }
  if (!results.childElementCount) results.textContent = results.dataset.empty;
}
about.addEventListener('input', lookup);
each('dialog', box => {
  box.querySelector('.close').onclick = () => box.close();
  box.onclick = event => {
    if (event.target === box || event.target.closest('a')) box.close();
  };
  box.onclose = () => box.querySelector('video')?.pause();
});
each('[data-dialog], [data-photo]', el => {
  el.onclick = event => {
    if (event.metaKey || event.ctrlKey || event.shiftKey) return;
    event.preventDefault();
    const id = el.dataset.dialog || 'view';
    const box = document.getElementById(id);
    if (id === 'view') {
      const image = box.querySelector('img');
      image.src = el.href;
      image.alt = el.querySelector('img').alt;
      box.querySelector('figcaption').textContent = image.alt;
    }
    box.showModal();
    if (id === 'search') {
      lookup();
      about.focus();
    }
    if (id === 'movie') {
      find('main video')?.pause();
      const movie = box.querySelector('video');
      movie.preload = 'auto';
      const opening = box.getAnimations().map(animation => animation.finished);
      Promise.allSettled(opening).then(() => {
        if (box.open && movie.paused) movie.play().catch(() => {});
      });
    }
  };
});
document.onkeydown = event => {
  if (event.key === '/' && !find('dialog[open]') && !event.target.closest('input,select,textarea')) {
    event.preventDefault();
    find('[data-dialog=search]').click();
  }
};
const version = find('#mc');
if (version) {
  version.closest('.download').classList.add('ready');
  version.onchange = () => each('.options', group => group.hidden = group.dataset.mc !== version.value);
  version.onchange();
}
const distance = find('#length');
if (distance) {
  const inventory = JSON.parse(find('.bench').dataset.bench);
  const format = new Intl.NumberFormat(language);
  let current = inventory[2];
  function recalculate() {
    find('output b').textContent = distance.value && distance.validity.valid
      ? format.format(distance.valueAsNumber * current.width) : '—';
  }
  each('.tile', (button, index) => {
    button.onclick = () => {
      current = inventory[index];
      each('.tile', other => other.setAttribute('aria-pressed', String(button === other)));
      find('.readout strong').textContent = current.name;
      find('.readout span').textContent = current.surface;
      find('output img').src = document.body.dataset.base + current.material + '.png';
      find('output span').textContent = current.supply;
      recalculate();
      each('.readout, output', el => {
        el.classList.add('sample');
        el.onanimationend = () => el.classList.remove('sample');
      });
    };
  });
  distance.oninput = recalculate;
  recalculate();
}
each('[data-copy]', button => {
  button.onclick = async () => {
    try {
      await navigator.clipboard.writeText(button.dataset.copy);
      find('.toast').hidden = false;
      setTimeout(() => find('.toast').hidden = true, 1800);
    } catch {
      const range = document.createRange();
      range.selectNodeContents(button.parentElement.querySelector('code'));
      const selection = window.getSelection();
      selection.removeAllRanges();
      selection.addRange(range);
    }
  };
});


document.addEventListener('play', function (event) {
  if (event.target.tagName === 'VIDEO') {
    document.querySelectorAll('video').forEach(function (video) {
      if (video !== event.target && !video.paused) video.pause();
    });
  }
}, true);
