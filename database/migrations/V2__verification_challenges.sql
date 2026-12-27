-- Version 2: one simulated verification code for each medium-risk transaction. Only the hash is stored.
CREATE TABLE IF NOT EXISTS verification_challenges (
  transaction_id BIGINT PRIMARY KEY,
  code_hash VARCHAR(255) NOT NULL,
  attempts INT NOT NULL DEFAULT 0,
  expires_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT fk_challenge_transaction FOREIGN KEY (transaction_id) REFERENCES transactions(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT IGNORE INTO schema_version (version, description) VALUES (2, 'Simulated verification codes');
