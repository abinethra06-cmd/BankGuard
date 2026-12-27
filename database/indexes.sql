-- Extra indexes. Unique and foreign keys already have one, for example account_number, reference,
-- customer_id and beneficiaries.account_id. Each block creates an index only if it is missing.
USE bankguard_db;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'transactions' AND index_name = 'ix_tx_created') = 0, 'CREATE INDEX ix_tx_created ON transactions (created_at)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'transactions' AND index_name = 'ix_tx_status') = 0, 'CREATE INDEX ix_tx_status ON transactions (status, created_at)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'transactions' AND index_name = 'ix_tx_risk') = 0, 'CREATE INDEX ix_tx_risk ON transactions (risk_score)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'transactions' AND index_name = 'ix_tx_sender_time') = 0, 'CREATE INDEX ix_tx_sender_time ON transactions (sender_account_id, created_at)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'transactions' AND index_name = 'ix_tx_receiver_time') = 0, 'CREATE INDEX ix_tx_receiver_time ON transactions (receiver_account_id, created_at)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'transactions' AND index_name = 'ix_tx_user_time') = 0, 'CREATE INDEX ix_tx_user_time ON transactions (initiated_by, created_at)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'ledger_entries' AND index_name = 'ix_ledger_account') = 0, 'CREATE INDEX ix_ledger_account ON ledger_entries (account_id, id)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'fraud_alerts' AND index_name = 'ix_alert_status') = 0, 'CREATE INDEX ix_alert_status ON fraud_alerts (status, risk_score)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'login_attempts' AND index_name = 'ix_login_user_time') = 0, 'CREATE INDEX ix_login_user_time ON login_attempts (user_id, attempted_at)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'audit_logs' AND index_name = 'ix_audit_created') = 0, 'CREATE INDEX ix_audit_created ON audit_logs (created_at)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'notifications' AND index_name = 'ix_note_user') = 0, 'CREATE INDEX ix_note_user ON notifications (user_id, is_read, id)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'accounts' AND index_name = 'ix_account_status') = 0, 'CREATE INDEX ix_account_status ON accounts (status)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'customer_complaints' AND index_name = 'ix_complaint_status') = 0, 'CREATE INDEX ix_complaint_status ON customer_complaints (status)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @s = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'fraud_rule_results' AND index_name = 'ix_result_rule') = 0, 'CREATE INDEX ix_result_rule ON fraud_rule_results (rule_id, triggered)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;
