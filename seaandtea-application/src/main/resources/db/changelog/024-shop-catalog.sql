--liquibase formatted sql

--changeset seaandtea:024-shop-catalog
--comment Publish the shop catalog when products have not been loaded yet.
--preconditions onFail:MARK_RAN
--precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM products

INSERT INTO products (id, name, description, current_price, original_price, category, rating, review_count, is_best_seller, is_active, created_at, updated_at) VALUES
(1, 'Ceylon Orange Pekoe 100g', 'Loose-leaf black tea from the Dimbula region. Bright, citrus, and malty.', 18.00, 24.00, 'TEA', 4.80, 86, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2, 'Nuwara Eliya Silver Tips', 'High-grown white tips with a light floral cup. Packed in a sealed tin.', 32.00, NULL, 'TEA', 4.90, 41, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(3, 'Ceylon Cinnamon Quills', 'Hand-rolled Alba quills. Use whole in curries or steep for tea.', 12.00, 15.00, 'SPICES', 4.70, 54, FALSE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(4, 'Handloom Beach Sarong', 'Cotton sarong woven in the south. Light enough for the beach and the train.', 28.00, NULL, 'SEA', 4.60, 33, FALSE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(5, 'Kandy Wooden Mask', 'Small painted mask based on hill-country dance designs.', 45.00, 55.00, 'SOUVENIRS', 4.80, 22, FALSE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(6, 'Virgin Coconut Hair Oil', 'Cold-pressed coconut oil in a 200ml bottle for hair and skin.', 16.00, NULL, 'BEAUTY', 4.50, 19, FALSE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(7, 'Batik Cotton Shirt', 'Short-sleeve batik shirt dyed in a Colombo workshop.', 38.00, 48.00, 'CLOTHING', 4.40, 17, FALSE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO product_images (id, product_id, image_url, is_primary, alt_text, sort_order, created_at) VALUES
(1, 1, 'https://images.unsplash.com/photo-1564890369478-c89ca6d9cde9?auto=format&fit=crop&w=800&q=60', TRUE, 'Ceylon black tea', 0, CURRENT_TIMESTAMP),
(2, 2, 'https://images.unsplash.com/photo-1571934811356-5cc061b6821f?auto=format&fit=crop&w=800&q=60', TRUE, 'Silver tips tea', 0, CURRENT_TIMESTAMP),
(3, 3, 'https://images.unsplash.com/photo-1596040033229-a9821ebd058d?auto=format&fit=crop&w=800&q=60', TRUE, 'Cinnamon and spices', 0, CURRENT_TIMESTAMP),
(4, 4, 'https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&w=800&q=60', TRUE, 'Beach sarong', 0, CURRENT_TIMESTAMP),
(5, 5, 'https://images.unsplash.com/photo-1577083552431-6e5fd01988ec?auto=format&fit=crop&w=800&q=60', TRUE, 'Wooden mask', 0, CURRENT_TIMESTAMP),
(6, 6, 'https://images.unsplash.com/photo-1474979266404-7eaacbcd87c5?auto=format&fit=crop&w=800&q=60', TRUE, 'Coconut oil', 0, CURRENT_TIMESTAMP),
(7, 7, 'https://images.unsplash.com/photo-1523381210434-271e8be1f52b?auto=format&fit=crop&w=800&q=60', TRUE, 'Batik shirt', 0, CURRENT_TIMESTAMP);

--changeset seaandtea:024-shop-catalog-identity dbms:postgresql
SELECT setval(pg_get_serial_sequence('products', 'id'), GREATEST((SELECT MAX(id) FROM products), 1));
SELECT setval(pg_get_serial_sequence('product_images', 'id'), GREATEST((SELECT MAX(id) FROM product_images), 1));
