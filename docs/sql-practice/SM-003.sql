-- 1. Duplicate store name → should be rejected by UNIQUE
INSERT INTO stores (name, city, opened_on) VALUES ('<an existing store name>', 'Athens', '2024-01-01');

-- 2. Missing city → should be rejected by NOT NULL
INSERT INTO stores (name, city, opened_on) VALUES ('FreshCart Test', NULL, '2024-01-01');