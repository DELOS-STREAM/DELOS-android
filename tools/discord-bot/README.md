# DELOS bot (Discord)

The bot of the DELOS Discord server. It runs 24/7 as a container (linux/arm64 or amd64).

| Feature | Where | How |
|---|---|---|
| Release announcement | `📣・announcements` | A new published release of a watched repository: an embed with the summary line of its changelog section, download links (release page, APKs, Obtainium, website, in-app update for Android), published to followers of the news channel |
| Full changelog | `📝・changelog` | The `## [X.Y.Z]` section of the repository's `CHANGELOG.md` at the tag (else the release text), one embed per heading, split at list items to fit Discord's limits |
| Beta | `🧪・beta-testing` | A beta (`vX.Y.Z-beta.N`) goes only there, mentioning the Tester role; skipped when the bot cannot see that channel. A release candidate (`vX.Y.Z-rc.N`) only checks that the release build passes and is not announced anywhere |
| GitHub issues and pull requests | `🐙・github-issues` | Every new one in a watched repository. The bot creates the channel in the DEVELOPMENT category when it is missing: everyone reads, only the bot writes |
| Help forums | every `*-help` forum | One checklist reply in each new post (device, DELOS version, host, steps, diagnostic log) |
| DELOS enjoyer | `👋・welcome` | The bot creates the self-assigned role `🎮 DELOS enjoyer` and posts one button that gives or drops it |
| Slash commands | anywhere | `/download`, `/changelog [version]`, `/faq`, `/enjoyer`, `/status` (moderators: last checks and problems) |

The first run remembers every existing release and issue and posts none of them. State (what was posted) lives in SQLite in the `delos-bot-data` volume.

Channels are found by the name after `・`, roles by the end of their name (`🧪 Tester`), so renaming the emoji or the bot's own role changes nothing.

## Setup

1. Discord Developer Portal → the application → **Bot**: copy the token. No privileged intent is needed (the bot uses only the Guilds intent).
2. Invite it with `bot` and `applications.commands` and permissions `328833690704` (view, send, embeds, files, reactions, history, manage messages, mention roles, manage channels, manage roles, manage threads, threads, slash commands):
   `https://discord.com/oauth2/authorize?client_id=<APPLICATION_ID>&scope=bot+applications.commands&permissions=328833690704&guild_id=<GUILD_ID>&disable_guild_select=true`
3. Private channels (`🧪・beta-testing`, moderators) are invisible to the bot until its role is added to them.
4. `cp .env.example .env`, fill in `DISCORD_TOKEN` (and optionally a read-only `GITHUB_TOKEN`), `chmod 600 .env`.

## Run (Docker or colima)

```sh
docker compose up -d --build      # start or update after a code change
docker compose logs -f delos-bot  # logs
docker compose down               # stop (the state volume stays)
```

To rotate the token: Developer Portal → Bot → Reset Token, put the new one into `.env`, `docker compose up -d`.

## Tests

```sh
python3 -m venv .venv && .venv/bin/pip install -r requirements.txt pytest && .venv/bin/pytest -q tests
```
