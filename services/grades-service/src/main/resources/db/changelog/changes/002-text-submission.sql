--liquibase formatted sql

--changeset grades:002-text-submission
-- В ЛР3 решение хранится текстом. Имя колонки оставлено совместимым с существующими БД.
ALTER TABLE grades ALTER COLUMN content_url TYPE VARCHAR(5000);
--rollback ALTER TABLE grades ALTER COLUMN content_url TYPE VARCHAR(500);
