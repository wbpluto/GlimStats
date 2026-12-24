'use strict';
(() => {
  const copy = {
    en: {
      name: 'GlimStats',
      title: 'GlimStats — Lightweight Android Performance Overlay',
      description: 'A tiny, open-source Android performance overlay. About 265 KiB, Android 8.0+, one universal APK. See memory, network speed and battery at a glance, with no root needed for core metrics.',
      lang: 'en', locale: 'en_US', alternate: 'zh_CN'
    },
    zh: {
      name: 'GlimStats 轻量性能窗',
      title: 'GlimStats 轻量性能窗 — Android 性能悬浮窗',
      description: 'GlimStats 轻量性能窗：约 265 KiB，支持 Android 8.0 及以上，一个通用 APK。随时查看内存、网速和电量，基础指标无需 Root。开源免费。',
      lang: 'zh-Hans', locale: 'zh_CN', alternate: 'en_US'
    }
  };
  function select(language, remember = false) {
    const text = copy[language];
    document.querySelectorAll('[data-language]').forEach(panel => {
      panel.hidden = panel.dataset.language !== language;
    });
    document.querySelectorAll('[data-switch]').forEach(button => {
      button.setAttribute('aria-pressed', String(button.dataset.switch === language));
    });
    document.documentElement.lang = text.lang;
    document.title = text.title;
    document.querySelectorAll('[data-product-name]').forEach(label => {
      label.textContent = text.name;
    });
    document.querySelector('meta[property="og:site_name"]').content = text.name;
    document.querySelector('meta[name="description"]').content = text.description;
    document.querySelector('meta[property="og:title"]').content = text.title;
    document.querySelector('meta[property="og:description"]').content = text.description;
    document.querySelector('meta[property="og:locale"]').content = text.locale;
    document.querySelector('meta[property="og:locale:alternate"]').content = text.alternate;
    if (remember) {
      try { localStorage.setItem('glimstats-language', language); } catch (_) {}
    }
  }
  // Keep the default stable for crawlers; remember only an explicit choice.
  let saved;
  try { saved = localStorage.getItem('glimstats-language'); } catch (_) {}
  select(saved === 'zh' ? 'zh' : 'en');
  document.querySelectorAll('[data-switch]').forEach(button => {
    button.addEventListener('click', () => select(button.dataset.switch, true));
  });
})();
