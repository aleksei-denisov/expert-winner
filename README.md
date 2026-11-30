# Дом: счётчики и расходы

Небольшое веб-приложение для учёта электричества, холодной воды, масла в котле и Nebenkosten.
Работает на Cloudflare Workers: воркер отдаёт страницу из `public/` и хранит данные в Workers KV.

```
public/index.html   — приложение (одна страница)
src/index.js        — воркер: /api/state (GET/PUT) + раздача статики
wrangler.toml       — конфигурация воркера
```

## Развёртывание

Аккаунты: вход по логину и паролю, регистрация открыта (`/api/register`).
Данные пользователей лежат в D1, старые (однопользовательские) — в KV и один раз
переносятся в аккаунт с логином `LEGACY_LOGIN`.

### Вариант A — через дашборд Cloudflare (без терминала)

1. **D1:** Storage & Databases → D1 SQL Database → *Create* → имя `home-meters`. Скопируйте его ID.
2. Вставьте ID в `wrangler.toml` вместо `REPLACE_WITH_D1_DATABASE_ID` и закоммитьте.
3. **Миграции:** один раз примените схему — локально `npx wrangler d1 migrations apply home-meters --remote`
   (нужен `wrangler login`), или вставьте SQL из `migrations/0001_init.sql` в консоль D1 в дашборде.
4. **KV:** Storage & Databases → KV → *Create namespace* → имя `STATE`. Скопируйте его ID в `wrangler.toml` (уже задан для этого проекта).
5. **Воркер:** Workers & Pages → *Create* → *Import a repository* → выберите `expert-winner`.
   Build command оставьте пустым, deploy command — `npx wrangler deploy`.
6. **Секреты:** в настройках воркера → Settings → Variables and Secrets → *Add*:
   - `SESSION_SECRET` — случайная строка (например, 32+ символов). Смена разлогинивает все устройства.
   - `LEGACY_LOGIN` — логин, который при регистрации получит старые данные (необязательно).
7. Откройте адрес воркера (`https://home-meters.<ваш-аккаунт>.workers.dev`), создайте аккаунт и войдите.

### Вариант B — из терминала

```bash
npm install
npx wrangler login
npx wrangler d1 create home-meters         # вставить database_id в wrangler.toml
npx wrangler d1 migrations apply home-meters --remote
npx wrangler secret put SESSION_SECRET     # случайная строка
npx wrangler secret put LEGACY_LOGIN       # необязательно: кто получит старые данные
npx wrangler deploy
```

Локальный запуск: создайте `.dev.vars` со строкой `APP_PASSWORD=test` и выполните `npm run dev`.

## Данные

- Хранятся в D1: таблица `state` — по строке на пользователя `{rev, updatedAt, data}`.
- Каждый день дополнительно пишется резервная копия в таблицу `backups` (живёт 90 дней).
- Новый аккаунт начинается с пустыми данными. Старые однопользовательские данные один раз
  переносятся в аккаунт с логином `LEGACY_LOGIN` при его регистрации.
- Если сохранить с двух устройств одновременно, второе получит 409 и перезагрузит свежие данные —
  ничего не затрётся молча.

## Вход

- Аккаунты: логин + пароль, регистрация открыта. После входа браузер получает защищённую cookie
  на 90 дней (и приложение хранит bearer-токен) — пароль на этом устройстве больше не спрашивается.
  Кнопка «Выйти» — справа вверху.
- Неверный вход отвечает с задержкой в 1 секунду, чтобы затруднить подбор.
- Пароли хранятся как PBKDF2-хэши с индивидуальной солью.
- Смена `SESSION_SECRET` разлогинивает все устройства.
- Если `SESSION_SECRET` не задан, данные недоступны никому.
