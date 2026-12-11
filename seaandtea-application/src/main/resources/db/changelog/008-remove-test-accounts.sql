--liquibase formatted sql

--changeset seaandtea:008-remove-test-accounts
--comment Remove seeded guide and tourist accounts and the rows that belong to them. admin@seaandtea.com stays.

CREATE TEMPORARY TABLE test_account_emails (email VARCHAR(255));

INSERT INTO test_account_emails (email) VALUES
('local.dev@seaandtea.com'),
('guide1@seaandtea.com'),
('guide2@seaandtea.com'),
('guide3@seaandtea.com'),
('guide4@seaandtea.com'),
('guide5@seaandtea.com'),
('tourist1@example.com'),
('tourist2@example.com'),
('tourist3@example.com'),
('tourist4@example.com');

DELETE FROM payments
WHERE booking_id IN (
    SELECT b.id
    FROM bookings b
    WHERE b.tourist_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))
       OR b.guide_id IN (SELECT g.id FROM guides g WHERE g.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails)))
       OR b.tour_id IN (
            SELECT t.id FROM tours t
            WHERE t.guide_id IN (SELECT g.id FROM guides g WHERE g.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))))
);

DELETE FROM reviews
WHERE tourist_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))
   OR guide_id IN (SELECT g.id FROM guides g WHERE g.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails)));

DELETE FROM messages
WHERE sender_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))
   OR receiver_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))
   OR booking_id IN (
        SELECT b.id FROM bookings b
        WHERE b.tourist_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))
           OR b.guide_id IN (SELECT g.id FROM guides g WHERE g.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))));

DELETE FROM bookings
WHERE tourist_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))
   OR guide_id IN (SELECT g.id FROM guides g WHERE g.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails)))
   OR tour_id IN (
        SELECT t.id FROM tours t
        WHERE t.guide_id IN (SELECT g.id FROM guides g WHERE g.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))));

DELETE FROM wishlists
WHERE user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))
   OR tour_id IN (
        SELECT t.id FROM tours t
        WHERE t.guide_id IN (SELECT g.id FROM guides g WHERE g.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))));

DELETE FROM cart_items
WHERE cart_id IN (
    SELECT c.id FROM carts c
    WHERE c.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails)));

DELETE FROM carts
WHERE user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails));

DELETE FROM news_post_comments
WHERE user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))
   OR post_id IN (SELECT id FROM news_posts WHERE title = 'A new guide is waiting for review');

DELETE FROM news_post_likes
WHERE user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))
   OR post_id IN (SELECT id FROM news_posts WHERE title = 'A new guide is waiting for review');

DELETE FROM news_posts
WHERE title = 'A new guide is waiting for review';

DELETE FROM tour_thing_links
WHERE tour_id IN (
    SELECT t.id FROM tours t
    WHERE t.guide_id IN (SELECT g.id FROM guides g WHERE g.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))));

DELETE FROM tour_images
WHERE tour_id IN (
    SELECT t.id FROM tours t
    WHERE t.guide_id IN (SELECT g.id FROM guides g WHERE g.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails))));

DELETE FROM tours
WHERE guide_id IN (SELECT g.id FROM guides g WHERE g.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails)));

DELETE FROM guide_languages
WHERE guide_id IN (SELECT g.id FROM guides g WHERE g.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails)));

DELETE FROM guide_specialties
WHERE guide_id IN (SELECT g.id FROM guides g WHERE g.user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails)));

DELETE FROM guides
WHERE user_id IN (SELECT id FROM users WHERE email IN (SELECT email FROM test_account_emails));

DELETE FROM users
WHERE email IN (SELECT email FROM test_account_emails);

DROP TABLE test_account_emails;
