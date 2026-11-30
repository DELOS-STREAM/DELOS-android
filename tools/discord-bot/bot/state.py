"""Small SQLite store: which GitHub items were already handled, and per-source seeding."""
import sqlite3
import time


class State:
    def __init__(self, path: str):
        self.db = sqlite3.connect(path)
        self.db.execute('CREATE TABLE IF NOT EXISTS seen (kind TEXT, key TEXT, at REAL, PRIMARY KEY (kind, key))')
        self.db.execute('CREATE TABLE IF NOT EXISTS seeded (source TEXT PRIMARY KEY, at REAL)')
        self.db.commit()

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
