"""Durable state: projects, skills, runs, steps, automations and a tamper-evident audit log."""
import hashlib
import json
import os
import sqlite3
import threading
import time
import uuid
from contextlib import contextmanager
from pathlib import Path

SCHEMA = """
CREATE TABLE IF NOT EXISTS projects(id TEXT PRIMARY KEY, name TEXT UNIQUE NOT NULL, instructions TEXT NOT NULL, created REAL NOT NULL);
CREATE TABLE IF NOT EXISTS skills(name TEXT PRIMARY KEY, instructions TEXT NOT NULL, updated REAL NOT NULL);
CREATE TABLE IF NOT EXISTS runs(id TEXT PRIMARY KEY, project TEXT NOT NULL, goal TEXT NOT NULL, skill TEXT, status TEXT NOT NULL,
  answer TEXT NOT NULL DEFAULT '', messages TEXT NOT NULL DEFAULT '[]', parent TEXT, created REAL NOT NULL, updated REAL NOT NULL);
CREATE TABLE IF NOT EXISTS steps(id TEXT PRIMARY KEY, run TEXT NOT NULL, seq INTEGER NOT NULL, tool TEXT NOT NULL, args TEXT NOT NULL,
  status TEXT NOT NULL, result TEXT NOT NULL DEFAULT '', created REAL NOT NULL);
CREATE TABLE IF NOT EXISTS automations(id TEXT PRIMARY KEY, project TEXT NOT NULL, goal TEXT NOT NULL, kind TEXT NOT NULL, spec TEXT NOT NULL,
  enabled INTEGER NOT NULL, next REAL NOT NULL, state TEXT NOT NULL DEFAULT '');
CREATE TABLE IF NOT EXISTS audit(seq INTEGER PRIMARY KEY AUTOINCREMENT, at REAL NOT NULL, event TEXT NOT NULL, detail TEXT NOT NULL,
  previous TEXT NOT NULL, digest TEXT NOT NULL);
"""


def digest(previous, at, event, detail):
    return hashlib.sha256(json.dumps([previous, at, event, detail]).encode()).hexdigest()


class Store:
    def __init__(self, root):
        self.root = Path(root)
        self.root.mkdir(parents=True, exist_ok=True)
        os.chmod(self.root, 0o700)
        self.lock = threading.RLock()
        self.db = sqlite3.connect(self.root / "dobby.db", check_same_thread=False, isolation_level=None)
        os.chmod(self.root / "dobby.db", 0o600)
        self.db.row_factory = sqlite3.Row
        self.db.execute("PRAGMA journal_mode=WAL")
        self.db.executescript(SCHEMA)
        # Work cut off by a restart is reported, never silently repeated.
        with self.change("recovered", {}) as db:
            db.execute("UPDATE steps SET status='interrupted' WHERE status='running'")
            db.execute("UPDATE runs SET status='interrupted', updated=? WHERE status IN('queued','running')", (time.time(),))

    @contextmanager
    def change(self, event, detail):
        """Apply a change and its audit record in the same transaction."""
        with self.lock:
            self.db.execute("BEGIN IMMEDIATE")
            try:
                yield self.db
                last = self.db.execute("SELECT digest FROM audit ORDER BY seq DESC LIMIT 1").fetchone()
                previous, at = last["digest"] if last else "", time.time()
                text = json.dumps(detail, sort_keys=True, ensure_ascii=False)
                self.db.execute("INSERT INTO audit(at,event,detail,previous,digest) VALUES(?,?,?,?,?)",
                                (at, event, text, previous, digest(previous, at, event, text)))
                self.db.execute("COMMIT")
            except BaseException:
                self.db.execute("ROLLBACK")
                raise

    def rows(self, sql, *args):
        with self.lock:
            return [dict(r) for r in self.db.execute(sql, args)]

    def one(self, sql, *args):
        found = self.rows(sql, *args)
        if not found:
            raise ValueError("Not found")
        return found[0]

    def verify_audit(self):
        previous = ""
        for row in self.rows("SELECT * FROM audit ORDER BY seq"):
            if row["previous"] != previous or row["digest"] != digest(previous, row["at"], row["event"], row["detail"]):
                return False
            previous = row["digest"]
        return True

    def files(self, project):
        self.one("SELECT id FROM projects WHERE id=?", project)
        folder = self.root / "projects" / project
        folder.mkdir(parents=True, exist_ok=True)
        return folder

    @staticmethod
    def new_id():
        return uuid.uuid4().hex[:12]

    def close(self):
        with self.lock:
            self.db.close()
