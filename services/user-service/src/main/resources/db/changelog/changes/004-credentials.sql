--liquibase formatted sql

--changeset school:004-password-hash
-- ЛР3: пароли хранятся только как BCrypt-хеш (60 символов). Открытый пароль в БД не попадает.
ALTER TABLE users ADD COLUMN password_hash VARCHAR(100);
--rollback ALTER TABLE users DROP COLUMN password_hash;

--changeset school:004-demo-passwords context:demo
-- Демо-учётки: у всех пароль Passw0rd! (BCrypt, cost=10)
UPDATE users SET password_hash = '$2a$10$EjGQSGBpNlxyZJ.MO/rAGe5qoy2R6T4Y4taD.480XYPIQDIInXbfq' WHERE password_hash IS NULL;
--rollback UPDATE users SET password_hash = NULL;
