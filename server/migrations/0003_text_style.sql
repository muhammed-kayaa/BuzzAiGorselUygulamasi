-- İşletmenin yazısı ajansın tasarımındaki gibi yerleşsin
ALTER TABLE designs ADD COLUMN text_position TEXT NOT NULL DEFAULT 'bottom';
ALTER TABLE designs ADD COLUMN text_align TEXT NOT NULL DEFAULT 'left';
ALTER TABLE designs ADD COLUMN text_font TEXT NOT NULL DEFAULT 'strong';
ALTER TABLE designs ADD COLUMN text_tone TEXT NOT NULL DEFAULT 'light';
