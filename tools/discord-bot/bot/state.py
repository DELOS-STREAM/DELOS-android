"""Small SQLite store: which GitHub items were already handled, and per-source seeding."""
import sqlite3
import time


class State:
    def __init__(self, path: str):
        self.db = sqlite3.connect(path)
        self.db.execute('CREATE TABLE IF NOT EXISTS seen (kind TEXT, key TEXT, at REAL, PRIMARY KEY (kind, key))')
        self.db.execute('CREATE TABLE IF NOT EXISTS seeded (source TEXT PRIMARY KEY, at REAL)')
        # an #ideas post and its GitHub issue ("owner/repo#12"); open = 1 until the issue closes
        self.db.execute('CREATE TABLE IF NOT EXISTS links (issue TEXT PRIMARY KEY, thread TEXT UNIQUE, open INTEGER)')
        # the issues a closed issue was split into ("owner/repo#13"), followed for its post until each closes
        self.db.execute('CREATE TABLE IF NOT EXISTS parts (issue TEXT, thread TEXT, open INTEGER, PRIMARY KEY (issue, thread))')
        self.db.commit()

    def link(self, issue: str, thread: str) -> None:
        self.db.execute('INSERT OR REPLACE INTO links VALUES (?, ?, 1)', (issue, thread))
        self.db.commit()

    def thread_for(self, issue: str) -> str | None:
        row = self.db.execute('SELECT thread FROM links WHERE issue=?', (issue,)).fetchone()
        return row[0] if row else None

    def issue_for(self, thread: str) -> str | None:
        row = self.db.execute('SELECT issue FROM links WHERE thread=?', (thread,)).fetchone()
        return row[0] if row else None

    def open_links(self, repo: str) -> list[tuple[str, str]]:
        return self.db.execute('SELECT issue, thread FROM links WHERE open=1 AND issue LIKE ?', (f'{repo}#%',)).fetchall()

    def close_link(self, issue: str) -> None:
        self.db.execute('UPDATE links SET open=0 WHERE issue=?', (issue,))
        self.db.commit()

    def add_parts(self, thread: str, issues: list[str]) -> None:
        self.db.executemany('INSERT OR IGNORE INTO parts VALUES (?, ?, 1)', [(i, thread) for i in issues])
        self.db.commit()

    def open_parts(self, repo: str) -> list[tuple[str, str]]:
        return self.db.execute('SELECT issue, thread FROM parts WHERE open=1 AND issue LIKE ?', (f'{repo}#%',)).fetchall()

    def close_part(self, issue: str, thread: str) -> bool:
        """Marks one part closed; true when it was the post's last open part."""
        self.db.execute('UPDATE parts SET open=0 WHERE issue=? AND thread=?', (issue, thread))
        self.db.commit()
        return self.db.execute('SELECT 1 FROM parts WHERE thread=? AND open=1', (thread,)).fetchone() is None

    def is_seen(self, kind: str, key: str) -> bool:
        return self.db.execute('SELECT 1 FROM seen WHERE kind=? AND key=?', (kind, key)).fetchone() is not None

    def mark(self, kind: str, key: str) -> None:
        self.db.execute('INSERT OR IGNORE INTO seen VALUES (?, ?, ?)', (kind, key, time.time()))
        self.db.commit()

    def is_seeded(self, source: str) -> bool:
        return self.db.execute('SELECT 1 FROM seeded WHERE source=?', (source,)).fetchone() is not None

    def seed(self, source: str, kind: str, keys: list[str]) -> None:
        """First run of a source: remember everything that exists now so nothing old gets posted."""
        now = time.time()
        self.db.executemany('INSERT OR IGNORE INTO seen VALUES (?, ?, ?)', [(kind, k, now) for k in keys])
        self.db.execute('INSERT OR IGNORE INTO seeded VALUES (?, ?)', (source, now))
        self.db.commit()

    def new_items(self, source: str, kind: str, keys: list[str]) -> list[str]:
        """Keys not handled yet; on the source's first run seeds them all and returns nothing."""
        if not self.is_seeded(source):
            self.seed(source, kind, keys)
            return []
        return [k for k in keys if not self.is_seen(kind, k)]
