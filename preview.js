'use strict';
(() => {
  const previews = [...document.querySelectorAll('.preview')];
  const reducedMotion = matchMedia('(prefers-reduced-motion: reduce)');
  let playing = !reducedMotion.matches;
  let scene = 'game';
  let timer;
  function render() {
    previews.forEach(preview => {
      preview.dataset.scene = scene;
      preview.dataset.playing = String(playing && !document.hidden);
      preview.querySelectorAll('[data-scene-choice]').forEach(button => {
        button.setAttribute('aria-pressed', String(button.dataset.sceneChoice === scene));
      });
      const toggle = preview.querySelector('[data-preview-toggle]');
      toggle.textContent = playing ? toggle.dataset.pause : toggle.dataset.play;
    });
  }
  function schedule() {
    clearInterval(timer);
    if (playing && !document.hidden) {
      timer = setInterval(() => {
        scene = scene === 'game' ? 'video' : 'game';
        render();
      }, 6000);
    }
    render();
  }
  previews.forEach(preview => {
    preview.querySelector('.preview-controls').hidden = false;
    preview.querySelectorAll('[data-scene-choice]').forEach(button => {
      button.addEventListener('click', () => {
        scene = button.dataset.sceneChoice;
        playing = false;
        schedule();
      });
    });
    preview.querySelector('[data-preview-toggle]').addEventListener('click', () => {
      playing = !playing;
      schedule();
    });
  });
  reducedMotion.addEventListener('change', () => {
    playing = !reducedMotion.matches;
    schedule();
  });
  document.addEventListener('visibilitychange', schedule);
  schedule();
})();
