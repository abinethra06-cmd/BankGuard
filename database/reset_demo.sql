-- Deletes all users, accounts and transactions of a DEMO database. Then run seed.sql again.
-- Easier: scripts\reset-demo.ps1
-- Two safety checks:
--   1. The database must contain the marker table demo_database, which only seed.sql creates.
--   2. You must change 'NO' in the next line to 'DELETE DEMO DATA'.
SET @confirm = 'NO';
USE bankguard_db;

DROP PROCEDURE IF EXISTS reset_demo;
DELIMITER $$
CREATE PROCEDURE reset_demo(IN confirmation VARCHAR(40))
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    RESIGNAL;
  END;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'demo_database') = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Stopped: this is not a demo database. Nothing was deleted.';
  END IF;
  IF confirmation IS NULL OR confirmation <> 'DELETE DEMO DATA' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Stopped: change the confirmation text first. Nothing was deleted.';
  END IF;
  START TRANSACTION;
  DELETE FROM simulation_records;
  DELETE FROM verification_challenges;
  DELETE FROM account_unlock_requests;
  DELETE FROM customer_complaints;
  DELETE FROM notifications;
  DELETE FROM audit_logs;
  DELETE FROM login_attempts;
  DELETE FROM investigation_records;
  DELETE FROM fraud_alerts;
  DELETE FROM fraud_rule_results;
  DELETE FROM ledger_entries;
  DELETE FROM transactions;
  DELETE FROM beneficiaries;
  DELETE FROM devices;
  DELETE FROM accounts;
  DELETE FROM customers;
  DELETE FROM users;
  COMMIT;
  DROP TABLE demo_database;   -- seed.sql creates it again
END$$
DELIMITER ;

CALL reset_demo(@confirm);
DROP PROCEDURE IF EXISTS reset_demo;
