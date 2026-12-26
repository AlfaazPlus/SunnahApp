#!/usr/bin/env python3
"""Verify UserDatabase v2 -> v3 SQL migration against Room3 schema JSONs."""

from __future__ import annotations

import json
import re
import sqlite3
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MIGRATION_FILE = (
    ROOT / "app/src/main/java/com/alfaazplus/sunnah/db/migrations/UserDatabaseMigrations.kt"
)
SCHEMA_DIR = ROOT / "app/schemas/com.alfaazplus.sunnah.db.databases.UserDatabase"
SCHEMA_V2 = SCHEMA_DIR / "2.json"
SCHEMA_V3 = SCHEMA_DIR / "3.json"


def extract_sql_statements(kotlin_file: Path) -> list[str]:
    text = kotlin_file.read_text(encoding="utf-8")
    statements: list[str] = []

    # Match connection.execSQL(""" ... """.trimIndent(),) and single-line execSQL("...")
    triple_re = re.compile(r'connection\.execSQL\(\s*"""(.*?)"""\.trimIndent\(\)', re.S)
    single_re = re.compile(r'connection\.execSQL\(\s*"([^"]+)"', re.S)

    matches: list[tuple[int, str]] = []
    for m in triple_re.finditer(text):
        matches.append((m.start(), m.group(1).strip()))
    for m in single_re.finditer(text):
        matches.append((m.start(), m.group(1).strip()))

    matches.sort(key=lambda item: item[0])
    statements = [sql for _, sql in matches]
    if not statements:
        raise RuntimeError(f"no execSQL statements found in {kotlin_file}")
    return statements


def create_tables_from_schema(conn: sqlite3.Connection, schema_path: Path) -> dict:
    schema = json.loads(schema_path.read_text(encoding="utf-8"))
    for entity in schema["database"]["entities"]:
        table = entity["tableName"]
        create_sql = entity["createSql"].replace("${TABLE_NAME}", table)
        conn.execute(create_sql)
        for index in entity.get("indices", []):
            idx_sql = index["createSql"].replace("${TABLE_NAME}", table)
            conn.execute(idx_sql)
    return schema


def table_columns(conn: sqlite3.Connection, table: str) -> list[tuple[str, str, int, int]]:
    rows = conn.execute(f"PRAGMA table_info(`{table}`)").fetchall()
    # (name, type, notnull, pk)
    return [(r[1], r[2], r[3], r[5]) for r in rows]


def main() -> int:
    sql_statements = extract_sql_statements(MIGRATION_FILE)
    v3_schema = json.loads(SCHEMA_V3.read_text(encoding="utf-8"))

    conn = sqlite3.connect(":memory:")
    conn.execute("PRAGMA foreign_keys = ON")

    try:
        create_tables_from_schema(conn, SCHEMA_V2)

        # Seed realistic v2 user data
        conn.execute(
            "INSERT INTO `user_collections` (`id`, `name`, `description`, `color`, `icon_key`, `created_at`, `updated_at`) "
            "VALUES (1, 'Duas', 'Daily duas', '#1B5E20', 'book', 100, 200)"
        )
        conn.execute(
            "INSERT INTO `user_collection_items` (`id`, `collection_id`, `hadith_id`, `remark`, `created_at`, `updated_at`) VALUES "
            "(10, 1, 'bukhari_urn_12345', 'morning', 101, 102), "
            "(11, 1, '67890', 'evening', 103, 104), "
            "(12, 1, 'invalid_id', 'drop me', 105, 106)"
        )
        conn.execute(
            "INSERT INTO `user_bookmarks` (`id`, `hadith_id`, `remark`, `created_at`, `updated_at`) VALUES "
            "(1, 'muslim_urn_555', 'important', 201, 202), "
            "(2, '999', 'numeric', 203, 204), "
            "(3, '0', 'zero should drop', 205, 206)"
        )
        conn.execute(
            "INSERT INTO `read_history` (`hadith_id`, `created_at`) VALUES "
            "('bukhari_urn_42', 1000), "
            "('42', 2000), "
            "('nasai_urn_77', 1500), "
            "('bad', 3000)"
        )
        conn.commit()

        # Run the real migration SQL
        for stmt in sql_statements:
            conn.execute(stmt)
        conn.commit()

        # 1. Verify data preservation & conversion
        collections = conn.execute("SELECT id, name, description, color, icon_key FROM user_collections").fetchall()
        assert collections == [(1, "Duas", "Daily duas", "#1B5E20", "book")], f"collections mismatch: {collections}"

        items = conn.execute("SELECT id, collection_id, hadith_id, remark FROM user_collection_items ORDER BY id").fetchall()
        assert items == [
            (10, 1, 12345, "morning"),
            (11, 1, 67890, "evening"),
        ], f"items mismatch: {items}"

        bookmarks = conn.execute("SELECT id, hadith_id, remark FROM user_bookmarks ORDER BY id").fetchall()
        assert bookmarks == [
            (1, 555, "important"),
            (2, 999, "numeric"),
        ], f"bookmarks mismatch: {bookmarks}"

        history = conn.execute("SELECT hadith_id, created_at FROM read_history ORDER BY hadith_id").fetchall()
        assert history == [
            (42, 2000),
            (77, 1500),
        ], f"history mismatch: {history}"

        # 2. Verify migrated schema matches Room3 3.json
        for entity in v3_schema["database"]["entities"]:
            table = entity["tableName"]
            expected_cols = [
                (
                    f["columnName"],
                    f["affinity"],
                    1 if f.get("notNull") else 0,
                    (
                        entity["primaryKey"]["columnNames"].index(f["columnName"]) + 1
                        if f["columnName"] in entity["primaryKey"]["columnNames"]
                        else 0
                    ),
                )
                for f in entity["fields"]
            ]
            actual_cols = table_columns(conn, table)
            assert actual_cols == expected_cols, (
                f"schema mismatch for {table}:\n  actual:   {actual_cols}\n  expected: {expected_cols}"
            )

            for index in entity.get("indices", []):
                idx_name = index["name"]
                found = conn.execute(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name=?",
                    (idx_name,),
                ).fetchone()[0]
                assert found == 1, f"missing index {idx_name} on {table}"

        # 3. Verify FK integrity
        fk_violations = conn.execute("PRAGMA foreign_key_check").fetchall()
        assert not fk_violations, f"foreign key violations: {fk_violations}"

        print(
            f"PASS: executed {len(sql_statements)} migration statements; "
            "all v2 user data preserved, deduplicated, and schema matches 3.json"
        )
        return 0
    finally:
        conn.close()


if __name__ == "__main__":
    raise SystemExit(main())
