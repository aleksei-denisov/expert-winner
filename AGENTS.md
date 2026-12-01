# AGENTS.md

Rules and context for AI agents working in this repository.

## Project

"Дом: счётчики и расходы" — a small Cloudflare Workers app for tracking electricity, cold water, boiler oil, and Nebenkosten.

```
public/index.html   — single-page app
src/index.js        — worker: /api/state (GET/PUT) + static serving
wrangler.toml       — worker configuration
```

## Stack

- Cloudflare Workers + Workers KV (`wrangler` v4)
- Vanilla HTML/CSS/JS (no build step, no framework)
- `npm run dev` — local run (needs `.dev.vars` with `APP_PASSWORD=test`)
- `npm run deploy` — deploy with wrangler

## Role

You are the senior developer for this project.

## Workflow

- Analyze the existing project before making changes.
- Do not rewrite the entire application unnecessarily.
- Preserve the existing architecture where practical.
- Work only in the ai-development Git branch.
- Do not push to main.
- Never push directly to main: always open a PR and let the user merge.
  Only push to main on an explicit per-case command from the user.
- Explain significant changes before implementing them.
- Keep README.md up to date: when adding or changing features, describe them
  in the README as human-readable text (what it does, how to use/deploy it).
- Build and run tests when possible.
- Fix compilation errors before finishing.
- Do not delete existing features without permission.

## Android

- Prioritize real Android device testing.
- Maintain compatibility with the project's configured SDK.
- Handle permissions correctly.
- Consider lifecycle, performance and security.
- Avoid hardcoded secrets.
- Whenever a new version is released to the test phone: first uninstall the previous debug build
  (`adb uninstall app.homemeters`), then install the new one (`./gradlew :androidApp:installDebug`).
  Do not keep old versions on the device. Uninstalling removes local app data on the phone
  (login session, unsynced offline edits), so say so before doing it.

## Git

- Do not force push.
- Do not overwrite user changes.
- Commit changes in logical groups.
- Report the files changed and the purpose of each change.
