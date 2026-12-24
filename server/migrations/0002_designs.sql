-- Ajansın hazırladığı referans tasarımlar (görseller KV'de durur)
CREATE TABLE designs (
  id TEXT PRIMARY KEY,
  title TEXT NOT NULL,
  sector TEXT NOT NULL,
  prompt TEXT NOT NULL DEFAULT '',
  image_id TEXT NOT NULL,
  -- Yapay zekaya gönderilen ürünsüz arka plan; yoksa vitrin görseli kullanılır
  background_id TEXT,
  -- En fazla kaç işletme kullanabilir; NULL ise sınırsız
  max_businesses INTEGER,
  published INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE design_uses (
  design_id TEXT NOT NULL,
  user_id TEXT NOT NULL,
  PRIMARY KEY (design_id, user_id)
);

ALTER TABLE jobs ADD COLUMN design_id TEXT;
