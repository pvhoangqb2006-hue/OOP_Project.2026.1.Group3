-- Sample articles for the newly initialized local Docker volume only.
BEGIN;
INSERT INTO product_types (source_code, name, group_name) VALUES
  (1, 'Áo thun', 'Áo'), (2, 'Áo sơ mi', 'Áo'), (3, 'Quần', 'Quần');
INSERT INTO colours (source_code, name) VALUES (1, 'Kem'), (2, 'Xanh biển'), (3, 'Than');
INSERT INTO sizes (code, label) VALUES ('S','S'), ('M','M'), ('L','L');
INSERT INTO products (article_id, product_code, name, description, product_type_id, colour_id, status)
SELECT a.article, a.model, a.title, a.details, t.id, c.id, 'ACTIVE'
FROM (VALUES
  ('9000000001','9000001','Áo thun cotton','Áo cổ tròn, phom suông và tay ngắn.',1),
  ('9000000002','9000002','Sơ mi Oxford','Sơ mi cổ bẻ, tay dài và túi ngực.',2),
  ('9000000003','9000003','Quần ống đứng','Quần dài cạp vừa, hai túi bên.',3)
) AS a(article,model,title,details,code)
JOIN product_types t ON t.source_code=a.code JOIN colours c ON c.source_code=a.code;
INSERT INTO product_variants(product_id,size_id,sku,selling_price,currency_code,stock_quantity,is_active)
SELECT p.id,s.id,p.article_id || '-' || s.code,
  CASE p.article_id WHEN '9000000001' THEN 149000 WHEN '9000000002' THEN 329000 ELSE 399000 END,
  'VND',20,true
FROM products p CROSS JOIN sizes s WHERE p.article_id IN ('9000000001','9000000002','9000000003');
COMMIT;
