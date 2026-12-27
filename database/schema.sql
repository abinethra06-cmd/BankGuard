-- BankGuard schema, version 1. MySQL 8.4 (also runs on 8.0.16 or newer).
-- Workbench: run setup.sql first. This file can be run again without harm.
-- Times are stored in UTC. Money is DECIMAL(19,2), never FLOAT or DOUBLE.
USE bankguard_db;

CREATE TABLE IF NOT EXISTS schema_version (
  version INT PRIMARY KEY,
  description VARCHAR(200) NOT NULL,
  applied_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS roles (
  id INT PRIMARY KEY,
  name VARCHAR(20) NOT NULL,
  CONSTRAINT uq_roles_name UNIQUE (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT IGNORE INTO roles VALUES (1,'CUSTOMER'),(2,'ADMIN'),(3,'ANALYST');

CREATE TABLE IF NOT EXISTS users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  role_id INT NOT NULL,
  full_name VARCHAR(100) NOT NULL,
  email VARCHAR(190) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  failed_attempts INT NOT NULL DEFAULT 0,
  locked_until DATETIME(6) NULL,
  last_login_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_users_email UNIQUE (email),
  CONSTRAINT fk_users_role FOREIGN KEY (role_id) REFERENCES roles(id),
  CONSTRAINT ck_users_attempts CHECK (failed_attempts >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS customers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  customer_code VARCHAR(20) NOT NULL,
  phone VARCHAR(15) NOT NULL,
  date_of_birth DATE NOT NULL,
  address VARCHAR(250) NOT NULL,
  city VARCHAR(80) NOT NULL,
  pin_hash VARCHAR(255) NOT NULL,
  pin_failed_attempts INT NOT NULL DEFAULT 0,
  pin_locked_until DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_customers_user UNIQUE (user_id),
  CONSTRAINT uq_customers_code UNIQUE (customer_code),
  CONSTRAINT uq_customers_phone UNIQUE (phone),
  CONSTRAINT fk_customers_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS accounts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  customer_id BIGINT NOT NULL,
  account_number CHAR(12) NOT NULL,
  account_type VARCHAR(10) NOT NULL,
  status VARCHAR(10) NOT NULL,
  balance DECIMAL(19,2) NOT NULL DEFAULT 0.00,
  minimum_balance DECIMAL(19,2) NOT NULL DEFAULT 0.00,
  status_reason VARCHAR(250) NULL,
  created_at DATETIME(6) NOT NULL,
  approved_at DATETIME(6) NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_accounts_number UNIQUE (account_number),
  CONSTRAINT fk_accounts_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
  CONSTRAINT ck_accounts_type CHECK (account_type IN ('SAVINGS','CURRENT')),
  CONSTRAINT ck_accounts_status CHECK (status IN ('PENDING','ACTIVE','FROZEN','INACTIVE','REJECTED')),
  CONSTRAINT ck_accounts_balance CHECK (balance >= 0),
  CONSTRAINT ck_accounts_minimum CHECK (minimum_balance >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Devices and locations are simulated: the customer picks them in the app.
CREATE TABLE IF NOT EXISTS devices (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  customer_id BIGINT NOT NULL,
  device_name VARCHAR(80) NOT NULL,
  first_seen_at DATETIME(6) NOT NULL,
  last_seen_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_devices UNIQUE (customer_id, device_name),
  CONSTRAINT fk_devices_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS beneficiaries (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  customer_id BIGINT NOT NULL,
  account_id BIGINT NOT NULL,
  nickname VARCHAR(60) NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL,
  removed_at DATETIME(6) NULL,
  CONSTRAINT fk_beneficiaries_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
  CONSTRAINT fk_beneficiaries_account FOREIGN KEY (account_id) REFERENCES accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS transactions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  reference VARCHAR(30) NOT NULL,
  idempotency_key VARCHAR(64) NOT NULL,
  transaction_type VARCHAR(12) NOT NULL,
  amount DECIMAL(19,2) NOT NULL,
  sender_account_id BIGINT NULL,
  receiver_account_id BIGINT NULL,
  initiated_by BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL,
  risk_score INT NULL,
  risk_category VARCHAR(10) NULL,
  explanation VARCHAR(1500) NULL,
  description VARCHAR(200) NULL,
  failure_reason VARCHAR(250) NULL,
  simulated_device VARCHAR(80) NULL,
  simulated_location VARCHAR(80) NULL,
  decided_by BIGINT NULL,
  created_at DATETIME(6) NOT NULL,
  completed_at DATETIME(6) NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_transactions_reference UNIQUE (reference),
  CONSTRAINT uq_transactions_key UNIQUE (idempotency_key),
  CONSTRAINT fk_transactions_sender FOREIGN KEY (sender_account_id) REFERENCES accounts(id),
  CONSTRAINT fk_transactions_receiver FOREIGN KEY (receiver_account_id) REFERENCES accounts(id),
  CONSTRAINT fk_transactions_user FOREIGN KEY (initiated_by) REFERENCES users(id),
  CONSTRAINT fk_transactions_decider FOREIGN KEY (decided_by) REFERENCES users(id),
  CONSTRAINT ck_transactions_amount CHECK (amount > 0),
  CONSTRAINT ck_transactions_score CHECK (risk_score IS NULL OR risk_score BETWEEN 0 AND 100),
  CONSTRAINT ck_transactions_type CHECK (transaction_type IN ('DEPOSIT','WITHDRAWAL','TRANSFER')),
  CONSTRAINT ck_transactions_status CHECK (status IN ('APPROVED','VERIFICATION_REQUIRED','PENDING_REVIEW','BLOCKED','REJECTED','FAILED','CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Append-only: grants.sql gives the application only SELECT and INSERT here.
CREATE TABLE IF NOT EXISTS ledger_entries (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  transaction_id BIGINT NOT NULL,
  account_id BIGINT NOT NULL,
  entry_type VARCHAR(6) NOT NULL,
  amount DECIMAL(19,2) NOT NULL,
  balance_after DECIMAL(19,2) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_ledger_once UNIQUE (transaction_id, account_id, entry_type),
  CONSTRAINT fk_ledger_transaction FOREIGN KEY (transaction_id) REFERENCES transactions(id),
  CONSTRAINT fk_ledger_account FOREIGN KEY (account_id) REFERENCES accounts(id),
  CONSTRAINT ck_ledger_type CHECK (entry_type IN ('DEBIT','CREDIT')),
  CONSTRAINT ck_ledger_amount CHECK (amount > 0),
  CONSTRAINT ck_ledger_balance CHECK (balance_after >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS fraud_rules (
  id VARCHAR(30) PRIMARY KEY,
  name VARCHAR(80) NOT NULL,
  description VARCHAR(300) NOT NULL,
  threshold_label VARCHAR(120) NOT NULL,
  weight INT NOT NULL,
  threshold DECIMAL(19,2) NOT NULL,
  window_minutes INT NOT NULL DEFAULT 0,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  sort_order INT NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT ck_rules_weight CHECK (weight BETWEEN 0 AND 100),
  CONSTRAINT ck_rules_threshold CHECK (threshold >= 0),
  CONSTRAINT ck_rules_window CHECK (window_minutes >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO fraud_rules VALUES
 ('LARGE_AMOUNT','Unusually large transaction','The amount is far above the customer''s own average.','Times the average amount',30,3.00,0,TRUE,1,UTC_TIMESTAMP(6)),
 ('RAPID_TRANSACTIONS','Rapid transactions','Many transactions in a short time.','Transactions',25,4.00,10,TRUE,2,UTC_TIMESTAMP(6)),
 ('FAILED_LOGINS','Failed login activity','Several failed logins shortly before the transaction.','Failed logins',20,3.00,120,TRUE,3,UTC_TIMESTAMP(6)),
 ('NEW_DEVICE','New device (simulated)','The simulated device was first used very recently.','Device age in hours',20,24.00,0,TRUE,4,UTC_TIMESTAMP(6)),
 ('UNUSUAL_LOCATION','Unusual location (simulated)','The simulated location is rare for this customer.','Usual share (percent)',20,10.00,0,TRUE,5,UTC_TIMESTAMP(6)),
 ('MULTIPLE_BENEFICIARIES','Multiple beneficiary transfers','Transfers to several different accounts in a short time.','Receivers',20,3.00,60,TRUE,6,UTC_TIMESTAMP(6)),
 ('FREQUENCY_SPIKE','Sudden frequency increase','Far more transactions than on a normal day.','Times normal day',15,3.00,1440,TRUE,7,UTC_TIMESTAMP(6)),
 ('UNUSUAL_TIME','Unusual transaction time','A transaction at night by a customer who is rarely active then.','Night ends at hour',10,5.00,0,TRUE,8,UTC_TIMESTAMP(6)),
 ('LIMIT_EVASION','Transaction limit evasion','Repeated amounts just below the transaction limit.','Percent of limit',25,90.00,1440,TRUE,9,UTC_TIMESTAMP(6)),
 ('NEW_BENEFICIARY','New beneficiary, high value','A high transfer to a receiver who was added recently.','Amount in ₹',20,25000.00,1440,TRUE,10,UTC_TIMESTAMP(6)),
 ('RAPID_MOVEMENT','Rapid fund movement','Money leaves shortly after a large deposit.','Percent moved',25,70.00,120,TRUE,11,UTC_TIMESTAMP(6)),
 ('SUSPICIOUS_BENEFICIARY','Suspicious beneficiary','The receiver appears in several fraud alerts.','Alerts',30,2.00,129600,TRUE,12,UTC_TIMESTAMP(6));

CREATE TABLE IF NOT EXISTS fraud_rule_results (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  transaction_id BIGINT NOT NULL,
  rule_id VARCHAR(30) NOT NULL,
  triggered BOOLEAN NOT NULL,
  contribution INT NOT NULL,
  explanation VARCHAR(400) NOT NULL,
  CONSTRAINT uq_rule_result UNIQUE (transaction_id, rule_id),
  CONSTRAINT fk_result_transaction FOREIGN KEY (transaction_id) REFERENCES transactions(id),
  CONSTRAINT fk_result_rule FOREIGN KEY (rule_id) REFERENCES fraud_rules(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS fraud_alerts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  transaction_id BIGINT NOT NULL,
  source VARCHAR(20) NOT NULL,
  risk_score INT NOT NULL,
  risk_category VARCHAR(10) NOT NULL,
  status VARCHAR(20) NOT NULL,
  outcome VARCHAR(20) NULL,
  assigned_to BIGINT NULL,
  created_at DATETIME(6) NOT NULL,
  resolved_at DATETIME(6) NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_alert_transaction UNIQUE (transaction_id),
  CONSTRAINT fk_alert_transaction FOREIGN KEY (transaction_id) REFERENCES transactions(id),
  CONSTRAINT fk_alert_analyst FOREIGN KEY (assigned_to) REFERENCES users(id),
  CONSTRAINT ck_alert_source CHECK (source IN ('ENGINE','CUSTOMER_REPORT')),
  CONSTRAINT ck_alert_status CHECK (status IN ('OPEN','ASSIGNED','UNDER_INVESTIGATION','CONFIRMED_FRAUD','FALSE_POSITIVE','RESOLVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS investigation_records (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  alert_id BIGINT NOT NULL,
  analyst_id BIGINT NOT NULL,
  action VARCHAR(40) NOT NULL,
  note VARCHAR(1000) NULL,
  created_at DATETIME(6) NOT NULL,
  CONSTRAINT fk_investigation_alert FOREIGN KEY (alert_id) REFERENCES fraud_alerts(id),
  CONSTRAINT fk_investigation_analyst FOREIGN KEY (analyst_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS login_attempts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  successful BOOLEAN NOT NULL,
  simulated_device VARCHAR(80) NULL,
  attempted_at DATETIME(6) NOT NULL,
  CONSTRAINT fk_login_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Append-only, like the ledger. user_id is NULL for events before a login.
CREATE TABLE IF NOT EXISTS audit_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NULL,
  user_role VARCHAR(20) NULL,
  action VARCHAR(50) NOT NULL,
  entity_type VARCHAR(30) NULL,
  entity_id VARCHAR(40) NULL,
  result VARCHAR(10) NOT NULL,
  details VARCHAR(500) NULL,
  created_at DATETIME(6) NOT NULL,
  CONSTRAINT fk_audit_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT ck_audit_result CHECK (result IN ('SUCCESS','FAILURE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS notifications (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  category VARCHAR(20) NOT NULL,
  title VARCHAR(120) NOT NULL,
  message VARCHAR(500) NOT NULL,
  is_read BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL,
  CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS customer_complaints (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  customer_id BIGINT NOT NULL,
  transaction_id BIGINT NULL,
  category VARCHAR(30) NOT NULL,
  subject VARCHAR(120) NOT NULL,
  message VARCHAR(1000) NOT NULL,
  status VARCHAR(12) NOT NULL DEFAULT 'OPEN',
  response VARCHAR(1000) NULL,
  handled_by BIGINT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT fk_complaint_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
  CONSTRAINT fk_complaint_transaction FOREIGN KEY (transaction_id) REFERENCES transactions(id),
  CONSTRAINT fk_complaint_handler FOREIGN KEY (handled_by) REFERENCES users(id),
  CONSTRAINT ck_complaint_status CHECK (status IN ('OPEN','IN_PROGRESS','RESOLVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- LOGIN: the login is locked. ACCOUNT: a bank account is frozen.
CREATE TABLE IF NOT EXISTS account_unlock_requests (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  account_id BIGINT NULL,
  request_type VARCHAR(10) NOT NULL,
  reason VARCHAR(500) NOT NULL,
  status VARCHAR(10) NOT NULL DEFAULT 'PENDING',
  decided_by BIGINT NULL,
  created_at DATETIME(6) NOT NULL,
  decided_at DATETIME(6) NULL,
  CONSTRAINT fk_unlock_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_unlock_account FOREIGN KEY (account_id) REFERENCES accounts(id),
  CONSTRAINT fk_unlock_decider FOREIGN KEY (decided_by) REFERENCES users(id),
  CONSTRAINT ck_unlock_type CHECK (request_type IN ('LOGIN','ACCOUNT')),
  CONSTRAINT ck_unlock_status CHECK (status IN ('PENDING','APPROVED','REJECTED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS system_settings (
  setting_key VARCHAR(60) PRIMARY KEY,
  setting_value VARCHAR(200) NOT NULL,
  label VARCHAR(120) NOT NULL,
  category VARCHAR(20) NOT NULL,
  min_value DECIMAL(19,2) NOT NULL,
  max_value DECIMAL(19,2) NOT NULL,
  sort_order INT NOT NULL,
  updated_at DATETIME(6) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO system_settings VALUES
 ('limit.per_transaction','100000','Largest withdrawal or transfer (₹)','LIMITS',100,10000000,1,UTC_TIMESTAMP(6)),
 ('limit.daily_withdrawal','100000','Daily withdrawal limit per account (₹)','LIMITS',100,10000000,2,UTC_TIMESTAMP(6)),
 ('limit.daily_transfer','200000','Daily transfer limit per account (₹)','LIMITS',100,50000000,3,UTC_TIMESTAMP(6)),
 ('limit.deposit','1000000','Largest deposit (₹)','LIMITS',100,100000000,4,UTC_TIMESTAMP(6)),
 ('minimum.savings','1000','Minimum balance for new savings accounts (₹)','LIMITS',0,1000000,5,UTC_TIMESTAMP(6)),
 ('minimum.current','5000','Minimum balance for new current accounts (₹)','LIMITS',0,1000000,6,UTC_TIMESTAMP(6)),
 ('risk.medium','30','Score from which verification is needed','RISK',1,98,7,UTC_TIMESTAMP(6)),
 ('risk.high','60','Score from which an analyst must review','RISK',2,99,8,UTC_TIMESTAMP(6)),
 ('risk.critical','80','Score from which a transaction is blocked','RISK',3,100,9,UTC_TIMESTAMP(6)),
 ('login.max_attempts','5','Failed logins before a lock','SECURITY',3,20,10,UTC_TIMESTAMP(6)),
 ('login.lock_minutes','15','Length of a lock (minutes)','SECURITY',1,1440,11,UTC_TIMESTAMP(6)),
 ('session.timeout_minutes','10','Automatic logout after inactivity (minutes)','SECURITY',1,240,12,UTC_TIMESTAMP(6)),
 ('verification.minutes','5','Simulated verification code is valid for (minutes)','SECURITY',1,60,13,UTC_TIMESTAMP(6));

-- The laboratory has its own table without any link to accounts or transactions.
CREATE TABLE IF NOT EXISTS simulation_records (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  scenario VARCHAR(60) NOT NULL,
  amount DECIMAL(19,2) NOT NULL,
  input_summary VARCHAR(600) NOT NULL,
  risk_score INT NOT NULL,
  risk_category VARCHAR(10) NOT NULL,
  decision VARCHAR(24) NOT NULL,
  triggered_rules VARCHAR(500) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  CONSTRAINT fk_simulation_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO schema_version (version, description) VALUES (1, 'Initial schema');
