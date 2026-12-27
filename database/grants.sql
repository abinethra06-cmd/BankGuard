-- Rights of the application user. It cannot create, change or drop tables,
-- and it cannot change or delete ledger entries, audit logs or other financial records.
GRANT SELECT ON bankguard_db.* TO 'bankguard_user'@'localhost';
GRANT INSERT ON bankguard_db.ledger_entries TO 'bankguard_user'@'localhost';
GRANT INSERT ON bankguard_db.audit_logs TO 'bankguard_user'@'localhost';
GRANT INSERT ON bankguard_db.login_attempts TO 'bankguard_user'@'localhost';
GRANT INSERT ON bankguard_db.fraud_rule_results TO 'bankguard_user'@'localhost';
GRANT INSERT ON bankguard_db.investigation_records TO 'bankguard_user'@'localhost';
GRANT INSERT, UPDATE ON bankguard_db.users TO 'bankguard_user'@'localhost';
GRANT INSERT, UPDATE ON bankguard_db.customers TO 'bankguard_user'@'localhost';
GRANT INSERT, UPDATE ON bankguard_db.accounts TO 'bankguard_user'@'localhost';
GRANT INSERT, UPDATE ON bankguard_db.devices TO 'bankguard_user'@'localhost';
GRANT INSERT, UPDATE ON bankguard_db.beneficiaries TO 'bankguard_user'@'localhost';
GRANT INSERT, UPDATE ON bankguard_db.transactions TO 'bankguard_user'@'localhost';
GRANT INSERT, UPDATE ON bankguard_db.fraud_alerts TO 'bankguard_user'@'localhost';
GRANT INSERT, UPDATE ON bankguard_db.notifications TO 'bankguard_user'@'localhost';
GRANT INSERT, UPDATE ON bankguard_db.customer_complaints TO 'bankguard_user'@'localhost';
GRANT INSERT, UPDATE ON bankguard_db.account_unlock_requests TO 'bankguard_user'@'localhost';
GRANT INSERT, UPDATE, DELETE ON bankguard_db.verification_challenges TO 'bankguard_user'@'localhost';
GRANT INSERT, DELETE ON bankguard_db.simulation_records TO 'bankguard_user'@'localhost';
GRANT UPDATE ON bankguard_db.fraud_rules TO 'bankguard_user'@'localhost';
GRANT UPDATE ON bankguard_db.system_settings TO 'bankguard_user'@'localhost';
