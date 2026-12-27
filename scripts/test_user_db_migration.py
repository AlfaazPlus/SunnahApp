#!/usr/bin/env python3
"""Verify UserDatabase SQL migrations against Room3 schema JSONs."""

from __future__ import annotations

import json
import re
import sqlite3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MIGRATION_FILE = (
    ROOT / "app/src/main/java/com/alfaazplus/sunnah/db/migrations/UserDatabaseMigrations.kt"
)
SCHEMA_DIR = ROOT / "app/schemas/com.alfaazplus.sunnah.db.databases.UserDatabase"
SCHEMA_V2 = SCHEMA_DIR / "2.json"
SCHEMA_V3 = SCHEMA_DIR / "3.json"
SCHEMA_V4 = SCHEMA_DIR / "4.json"
SCHEMA_V5 = SCHEMA_DIR / "5.json"

UUID_RE = re.compile(
    r"^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$"
)


def extract_sql_statements(kotlin_text: str) -> list[str]:
    triple_re = re.compile(r'connection\.execSQL\(\s*"""(.*?)"""\.trimIndent\(\)', re.S)
    single_re = re.compile(r'connection\.execSQL\(\s*"([^"]+)"', re.S)

    matches: list[tuple[int, str]] = []
    for m in triple_re.finditer(kotlin_text):
        matches.append((m.start(), m.group(1).strip()))
    for m in single_re.finditer(kotlin_text):
        matches.append((m.start(), m.group(1).strip()))

    matches.sort(key=lambda item: item[0])
    statements = [sql for _, sql in matches]
    if not statements:
        raise RuntimeError("no execSQL statements found")
    return statements


def migration_block(kotlin_text: str, name: str) -> str:
    start = kotlin_text.find(f"val {name}")
    if start < 0:
        raise RuntimeError(f"missing migration {name}")

    next_val = kotlin_text.find("\nval ", start + 1)
    return kotlin_text[start:] if next_val < 0 else kotlin_text[start:next_val]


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
    return [(r[1], r[2], r[3], r[5]) for r in rows]


def assert_schema_matches(conn: sqlite3.Connection, schema: dict) -> None:
    for entity in schema["database"]["entities"]:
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


def test_2_to_3(kotlin_text: str) -> None:
    sql_statements = extract_sql_statements(migration_block(kotlin_text, "USER_DB_MIGRATION_2_TO_3"))
    v3_schema = json.loads(SCHEMA_V3.read_text(encoding="utf-8"))

    conn = sqlite3.connect(":memory:")
    conn.execute("PRAGMA foreign_keys = ON")

    try:
        create_tables_from_schema(conn, SCHEMA_V2)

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

        for stmt in sql_statements:
            conn.execute(stmt)
        conn.commit()

        collections = conn.execute(
            "SELECT id, name, description, color, icon_key FROM user_collections"
        ).fetchall()
        assert collections == [(1, "Duas", "Daily duas", "#1B5E20", "book")], f"collections mismatch: {collections}"

        items = conn.execute(
            "SELECT id, collection_id, hadith_id, remark FROM user_collection_items ORDER BY id"
        ).fetchall()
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

        assert_schema_matches(conn, v3_schema)

        fk_violations = conn.execute("PRAGMA foreign_key_check").fetchall()
        assert not fk_violations, f"foreign key violations: {fk_violations}"

        print(
            f"PASS: executed {len(sql_statements)} v2->v3 statements; "
            "all v2 user data preserved, deduplicated, and schema matches 3.json"
        )
    finally:
        conn.close()


def test_4_to_5(kotlin_text: str) -> None:
    sql_statements = extract_sql_statements(migration_block(kotlin_text, "USER_DB_MIGRATION_4_TO_5"))
    v5_schema = json.loads(SCHEMA_V5.read_text(encoding="utf-8"))

    conn = sqlite3.connect(":memory:")
    conn.execute("PRAGMA foreign_keys = ON")

    try:
        create_tables_from_schema(conn, SCHEMA_V4)

        conn.execute(
            "INSERT INTO `user_collections` (`id`, `name`, `description`, `color`, `icon_key`, `created_at`, `updated_at`) "
            "VALUES (1, 'Duas', 'Daily duas', '#1B5E20', 'book', 100, 200), "
            "(2, 'Travel', NULL, NULL, NULL, 110, 210)"
        )
        conn.execute(
            "INSERT INTO `user_collection_items` (`id`, `collection_id`, `hadith_id`, `remark`, `created_at`, `updated_at`) VALUES "
            "(10, 1, 12345, 'morning', 101, 102)"
        )
        conn.execute(
            "INSERT INTO `user_bookmarks` (`id`, `hadith_id`, `remark`, `created_at`, `updated_at`) VALUES "
            "(1, 555, 'important', 201, 202), "
            "(2, 999, 'numeric', 203, 204)"
        )
        conn.commit()

        for stmt in sql_statements:
            conn.execute(stmt)
        conn.commit()

        collections = conn.execute(
            "SELECT id, name, stable_id FROM user_collections ORDER BY id"
        ).fetchall()
        assert len(collections) == 2, f"collections mismatch: {collections}"
        collection_ids = [row[2] for row in collections]
        assert all(UUID_RE.match(value) for value in collection_ids), f"bad collection stable ids: {collection_ids}"
        assert len(set(collection_ids)) == 2, f"duplicate collection stable ids: {collection_ids}"
        assert collections[0][0:2] == (1, "Duas")
        assert collections[1][0:2] == (2, "Travel")

        bookmarks = conn.execute(
            "SELECT id, hadith_id, remark, stable_id FROM user_bookmarks ORDER BY id"
        ).fetchall()
        assert [(row[0], row[1], row[2]) for row in bookmarks] == [
            (1, 555, "important"),
            (2, 999, "numeric"),
        ], f"bookmarks mismatch: {bookmarks}"
        bookmark_ids = [row[3] for row in bookmarks]
        assert all(UUID_RE.match(value) for value in bookmark_ids), f"bad bookmark stable ids: {bookmark_ids}"
        assert len(set(bookmark_ids)) == 2, f"duplicate bookmark stable ids: {bookmark_ids}"

        items = conn.execute(
            "SELECT id, collection_id, hadith_id, remark FROM user_collection_items"
        ).fetchall()
        assert items == [(10, 1, 12345, "morning")], f"items mismatch: {items}"

        assert_schema_matches(conn, v5_schema)

        fk_violations = conn.execute("PRAGMA foreign_key_check").fetchall()
        assert not fk_violations, f"foreign key violations: {fk_violations}"

        print(
            f"PASS: executed {len(sql_statements)} v4->v5 statements; "
            "stable ids backfilled and schema matches 5.json"
        )
    finally:
        conn.close()


def main() -> int:
    kotlin_text = MIGRATION_FILE.read_text(encoding="utf-8")
    test_2_to_3(kotlin_text)
    test_4_to_5(kotlin_text)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
