-- Run ONCE as the MySQL administrator (root) on the database server, before the first start:
--   mysql -u root -p < database/create_database.sql
-- Then start the backend: Flyway creates the tables, triggers and views automatically.

CREATE DATABASE IF NOT EXISTS attendance_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- Application account (tier 2 only). CHANGE THE PASSWORD and put the same value in DB_PASSWORD.
CREATE USER IF NOT EXISTS 'attendance_app'@'localhost' IDENTIFIED BY 'change-me';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, DROP, REFERENCES, CREATE VIEW, SHOW VIEW, TRIGGER, EXECUTE
      ON attendance_db.* TO 'attendance_app'@'localhost';

-- Triggers (audit hash chain, append-only history) can be created by a non-SUPER account only with this
-- option when binary logging is on (MySQL 8 default). Also add it under [mysqld] in my.cnf / my.ini:
--   log_bin_trust_function_creators = 1
SET GLOBAL log_bin_trust_function_creators = 1;

FLUSH PRIVILEGES;
