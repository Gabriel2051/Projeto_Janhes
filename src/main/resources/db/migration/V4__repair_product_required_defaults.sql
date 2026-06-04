UPDATE products SET low_stock_threshold = 5 WHERE low_stock_threshold IS NULL;
UPDATE products SET stock_quantity = 0 WHERE stock_quantity IS NULL;
UPDATE products SET active = TRUE WHERE active IS NULL;
UPDATE products SET category = 'OUTROS' WHERE category IS NULL;
UPDATE products SET price = 0.01 WHERE price IS NULL;

ALTER TABLE products ALTER COLUMN low_stock_threshold SET DEFAULT 5;
ALTER TABLE products ALTER COLUMN stock_quantity SET DEFAULT 0;
ALTER TABLE products ALTER COLUMN active SET DEFAULT TRUE;
ALTER TABLE products ALTER COLUMN category SET DEFAULT 'OUTROS';

ALTER TABLE products ALTER COLUMN low_stock_threshold SET NOT NULL;
ALTER TABLE products ALTER COLUMN stock_quantity SET NOT NULL;
ALTER TABLE products ALTER COLUMN active SET NOT NULL;
ALTER TABLE products ALTER COLUMN category SET NOT NULL;
ALTER TABLE products ALTER COLUMN price SET NOT NULL;
