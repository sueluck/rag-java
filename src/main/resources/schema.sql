-- SQLite 架构：块正文为权威存储；faiss_map 名称沿用 Python 约定（Java 版向量在 ES，此表仅记录已索引 chunk_uid）

CREATE TABLE IF NOT EXISTS chunks (
    chunk_uid TEXT PRIMARY KEY,
    source_path TEXT NOT NULL,
    body TEXT NOT NULL,
    meta_json TEXT NOT NULL,
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS faiss_map (
    chunk_uid TEXT PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS conversations (
    id TEXT PRIMARY KEY,
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS messages (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    conversation_id TEXT NOT NULL,
    role TEXT NOT NULL,
    content TEXT NOT NULL,
    created_at TEXT NOT NULL,
    FOREIGN KEY (conversation_id) REFERENCES conversations(id)
);

CREATE INDEX IF NOT EXISTS idx_messages_conversation ON messages(conversation_id);
