"""Verifies the hand-written Room migration SQL against the schema Room exports at build time.

Room validates tables on open and crashes on any difference, so a typo in MIGRATION_1_2 would
only show up on devices upgrading from v1. Run after a Gradle build (CI does):
    python3 scripts/check_room_migration.py
"""
import json
import re
import sys
from pathlib import Path

SCHEMA = Path("app/schemas/app.mamenglish.data.db.AppDatabase/2.json")
MIGRATION = Path("app/src/main/java/app/mamenglish/data/db/Migrations.kt")
NEW_TABLES = {"phoneme_progress", "phoneme_session", "phoneme_attempt"}

schema = json.loads(SCHEMA.read_text())["database"]
expected = []
for e in schema["entities"]:
    if e["tableName"] not in NEW_TABLES:
        continue
    expected.append(e["createSql"].replace("${TABLE_NAME}", e["tableName"]))
    for idx in e.get("indices", []):
        expected.append(idx["createSql"].replace("${TABLE_NAME}", e["tableName"]))

written = re.findall(r'"(CREATE [^"]+)"', MIGRATION.read_text())
missing = [sql for sql in expected if sql not in written]
extra = [sql for sql in written if sql not in expected]
if missing or extra or len(expected) != len(written):
    print("Migration SQL does not match the exported schema.")
    for sql in missing:
        print("  expected:", sql)
    for sql in extra:
        print("  written: ", sql)
    sys.exit(1)
print(f"OK: {len(written)} statements match {SCHEMA}")
