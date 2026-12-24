# GlimStats website

One static English / Simplified Chinese landing page for https://glimstats.wbpluto.com/.

GitHub Pages publishes the root of the gh-pages branch. No build step, dependencies, cookies, analytics, or external fonts. A small vanilla JavaScript file switches language in place and remembers an explicit choice locally. Both translations are in index.html; without JavaScript both remain readable.

Edit both translations in index.html together. Keep the single root canonical and sitemap URL; there is no separate language directory. APK size refers explicitly to release v1.7.6; download links resolve to the latest release.

Cloudflare DNS: CNAME glimstats to wbpluto.github.io (DNS only). Search Console uses the existing sc-domain:wbpluto.com property and /sitemap.xml.

The illustration follows local v1.7.8 MetricSelection, PerfService, MetricLayout and translated strings: CPU/RAM/GPU percentages, download/upload speeds, BATT, BTEMP and PWR. Capsule colors and settings styling follow the app. Values are illustrative. Temperature and net battery power are explicitly labeled unreleased v1.7.8 features; voltage has no displayed metric. Icon adapted from the app vector asset. GPL-3.0-or-later.
