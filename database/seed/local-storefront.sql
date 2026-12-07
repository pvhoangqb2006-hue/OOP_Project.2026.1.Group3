-- Sample articles for local Docker volumes. Safe to run again on existing volumes.
BEGIN;
INSERT INTO product_types (source_code, name, group_name) VALUES
  (1, 'Áo thun', 'Áo'), (2, 'Áo sơ mi', 'Áo'), (3, 'Quần', 'Quần'),
  (4, 'Áo khoác', 'Áo'), (5, 'Váy', 'Váy'), (6, 'Áo len', 'Áo')
ON CONFLICT (source_code) DO NOTHING;

INSERT INTO colours (source_code, name) VALUES (1, 'Kem'), (2, 'Xanh biển'), (3, 'Than')
ON CONFLICT (source_code) DO NOTHING;

INSERT INTO sizes (code, label) VALUES ('S', 'S'), ('M', 'M'), ('L', 'L')
ON CONFLICT (code) DO NOTHING;

CREATE TEMP TABLE local_storefront_articles (
  article_id varchar(10) PRIMARY KEY,
  title text NOT NULL,
  description text NOT NULL,
  type_code integer NOT NULL,
  colour_code integer NOT NULL,
  price integer NOT NULL
) ON COMMIT DROP;

INSERT INTO local_storefront_articles VALUES
  ('9000000001', 'Áo thun cotton', 'Áo cổ tròn, phom suông và tay ngắn.', 1, 1, 149000),
  ('9000000002', 'Sơ mi Oxford', 'Sơ mi cổ bẻ, tay dài và túi ngực.', 2, 2, 329000),
  ('9000000003', 'Quần ống đứng', 'Quần dài cạp vừa, hai túi bên.', 3, 3, 399000),
  ('9000000004', 'Áo thun cổ V', 'Áo tay ngắn, cổ chữ V và vải cotton nhẹ.', 1, 2, 169000),
  ('9000000005', 'Sơ mi linen', 'Sơ mi vải linen, tay dài và gấu cong.', 2, 1, 379000),
  ('9000000006', 'Quần chinos', 'Quần vải kaki mềm, phom gọn và túi chéo.', 3, 1, 429000),
  ('9000000007', 'Áo khoác denim', 'Áo khoác cài nút, hai túi ngực và cổ bẻ.', 4, 2, 549000),
  ('9000000008', 'Chân váy chữ A', 'Chân váy cạp cao, dáng chữ A và khóa bên.', 5, 3, 289000),
  ('9000000009', 'Áo len cổ tròn', 'Áo len dệt mịn với bo tay và gấu áo.', 6, 1, 359000),
  ('9000000010', 'Quần jogger', 'Quần cạp chun có dây rút và bo gấu.', 3, 3, 319000),
  ('9000000011', 'Váy sơ mi', 'Váy dáng suông, cài nút trước và có đai eo.', 5, 2, 459000),
  ('9000000012', 'Áo cardigan', 'Áo len cài nút phía trước, có hai túi.', 6, 3, 389000);

INSERT INTO products (article_id, product_code, name, description, product_type_id, colour_id, status)
SELECT a.article_id, '900' || right(a.article_id, 4), a.title, a.description, t.id, c.id, 'ACTIVE'
FROM local_storefront_articles a
JOIN product_types t ON t.source_code = a.type_code
JOIN colours c ON c.source_code = a.colour_code
ON CONFLICT (article_id) DO NOTHING;

INSERT INTO product_variants (product_id, size_id, sku, selling_price, currency_code, stock_quantity, is_active)
SELECT p.id, s.id, a.article_id || '-' || s.code, a.price, 'VND', 20, true
FROM local_storefront_articles a
JOIN products p ON p.article_id = a.article_id
JOIN sizes s ON s.code IN ('S', 'M', 'L')
ON CONFLICT DO NOTHING;
COMMIT;
