# DELOS bot (Discord)

The bot of the DELOS Discord server. It runs 24/7 as a container (linux/arm64 or amd64).

| Feature | Where | How |
|---|---|---|
| Release announcement | `📣・announcements` | A new published release of a watched repository: an embed with the summary line of its changelog section, download links (release page, APKs, Obtainium, website, in-app update for Android), published to followers of the news channel |
| Full changelog | `📝・changelog` | The `## [X.Y.Z]` section of the repository's `CHANGELOG.md` at the tag (else the release text), one embed per heading, split at list items to fit Discord's limits |
| Beta | `🧪・beta-testing` | A beta (`vX.Y.Z-beta.N`) goes only there, mentioning the Tester role; skipped when the bot cannot see that channel. A release candidate (`vX.Y.Z-rc.N`) only checks that the release build passes and is not announced anywhere |
| GitHub issues and pull requests | `🐙・github-issues` | Every new one in a watched repository. The bot creates the channel in the DEVELOPMENT category when it is missing: everyone reads, only the bot writes |
| Help forums | every `*-help` forum | One checklist reply in each new post (device, DELOS version, host, steps, diagnostic log) |
| Ideas → GitHub | `💡・ideas` | A moderator (Owner or Moderator role) reacts 🐙 on the first message of an idea post: the bot opens a GitHub issue (DELOS-apple when the post has only the Apple tag, else DELOS-android; label `idea`, milestone "Research and ideas"), sets the post's **Planned** tag and replies with the link |
| Help → GitHub | every `*-help` forum | A moderator reacts 🐙 on the first message of a help post: the bot opens a GitHub issue in the forum's repository (`apple-help`: DELOS-apple, every other: DELOS-android; label `needs-triage`, milestone "After publication" where it exists) and replies with the link (`bot/routing.py`) |
| GitHub → ideas | `💡・ideas` | A new open issue with the `idea` label made on GitHub gets its own idea post with the **Planned** tag |
| Idea shipped | `💡・ideas` | When a linked issue closes as completed, the post gets **Done** (in place of Planned) and a reply; closed as not planned gets a reply |
| DELOS enjoyer | `👋・welcome` | The bot creates the self-assigned role `🎮 DELOS enjoyer` and posts one button that gives or drops it |
| Slash commands | anywhere | `/download`, `/changelog [version]`, `/faq`, `/enjoyer`, `/status` (moderators: last checks and problems) |

The first run remembers every existing release and issue and posts none of them. State (what was posted) lives in SQLite in the `delos-bot-data` volume.

Channels are found by the name after `・`, roles by the end of their name (`🧪 Tester`), so renaming the emoji or the bot's own role changes nothing.

## Setup

1. Discord Developer Portal → the application → **Bot**: copy the token and turn on **Message Content Intent** (the text of an idea post goes into its issue; for bots on under 100 servers it needs no review).
2. Invite it with `bot` and `applications.commands` and permissions `328833690704` (view, send, embeds, files, reactions, history, manage messages, mention roles, manage channels, manage roles, manage threads, threads, slash commands):
   `https://discord.com/oauth2/authorize?client_id=<APPLICATION_ID>&scope=bot+applications.commands&permissions=328833690704&guild_id=<GUILD_ID>&disable_guild_select=true`
3. Private channels (`🧪・beta-testing`, moderators) are invisible to the bot until its role is added to them.
4. `cp .env.example .env`, fill in `DISCORD_TOKEN` and `GITHUB_TOKEN`, `chmod 600 .env`. `GITHUB_TOKEN` is a fine-grained token (resource owner DELOS-STREAM) for DELOS-android and DELOS-apple with **Issues: Read and write** (needed for ideas → GitHub; without it everything else works). The organisation allows at most 366 days: the current token expires on 2027-12-01; create a new one before then and replace it in `.env`.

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
