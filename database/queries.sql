-- Example queries for learning and for interviews. They only read data. Run them in MySQL Workbench.
USE bankguard_db;

-- 1. INNER JOIN: accounts with their owners. Only customers who have an account appear.
SELECT c.customer_code, u.full_name, a.account_number, a.account_type, a.status, a.balance
FROM customers c
INNER JOIN users u ON u.id = c.user_id
INNER JOIN accounts a ON a.customer_id = c.id
ORDER BY u.full_name;

-- 2. LEFT JOIN: all customers, also those without a saved beneficiary (count 0).
SELECT u.full_name, COUNT(b.id) AS beneficiaries
FROM customers c
INNER JOIN users u ON u.id = c.user_id
LEFT JOIN beneficiaries b ON b.customer_id = c.id AND b.active
GROUP BY c.id, u.full_name
ORDER BY beneficiaries, u.full_name;

-- 3. GROUP BY with aggregate functions: number, sum, average and largest amount for each type.
SELECT transaction_type, COUNT(*) AS number, SUM(amount) AS total, ROUND(AVG(amount), 2) AS average, MAX(amount) AS largest
FROM transactions
WHERE status = 'APPROVED'
GROUP BY transaction_type;

-- 4. HAVING: customers with more than ten completed payments. WHERE filters rows, HAVING filters groups.
SELECT u.full_name, COUNT(*) AS payments, SUM(t.amount) AS spent
FROM transactions t
INNER JOIN accounts a ON a.id = t.sender_account_id
INNER JOIN customers c ON c.id = a.customer_id
INNER JOIN users u ON u.id = c.user_id
WHERE t.status = 'APPROVED'
GROUP BY c.id, u.full_name
HAVING COUNT(*) > 10
ORDER BY spent DESC;

-- 5. Subquery: accounts whose balance is above the average of all active accounts.
SELECT account_number, balance
FROM accounts
WHERE status = 'ACTIVE' AND balance > (SELECT AVG(balance) FROM accounts WHERE status = 'ACTIVE')
ORDER BY balance DESC;

-- 6. Correlated subquery with EXISTS: customers with a confirmed fraud case.
SELECT u.full_name, c.customer_code
FROM customers c
INNER JOIN users u ON u.id = c.user_id
WHERE EXISTS (
  SELECT 1 FROM fraud_alerts f
  INNER JOIN transactions t ON t.id = f.transaction_id
  INNER JOIN accounts a ON a.id = t.sender_account_id
  WHERE a.customer_id = c.id AND COALESCE(f.outcome, f.status) = 'CONFIRMED_FRAUD');

-- 7. Transaction analytics: value for each month. UTC plus 330 minutes is Indian time.
SELECT DATE_FORMAT(created_at + INTERVAL 330 MINUTE, '%Y-%m') AS month, COUNT(*) AS number, SUM(amount) AS value
FROM transactions
WHERE status = 'APPROVED'
GROUP BY month
ORDER BY month;

-- 8. Fraud analytics: how often each rule was triggered, and how many points it gave.
SELECT r.name, SUM(x.triggered) AS hits, SUM(x.contribution) AS points
FROM fraud_rules r
LEFT JOIN fraud_rule_results x ON x.rule_id = r.id
GROUP BY r.id, r.name
ORDER BY hits DESC;

-- 9. Fraud analytics: share of each risk category (window function over the groups).
SELECT risk_category, COUNT(*) AS number, ROUND(100 * COUNT(*) / SUM(COUNT(*)) OVER (), 1) AS percent
FROM transactions
WHERE risk_category IS NOT NULL
GROUP BY risk_category;

-- 10. Customer spending pattern: each payment compared with the average of the three payments before it.
SELECT u.full_name, t.created_at, t.amount,
       ROUND(AVG(t.amount) OVER (PARTITION BY a.customer_id ORDER BY t.created_at ROWS BETWEEN 3 PRECEDING AND 1 PRECEDING), 2) AS average_before
FROM transactions t
INNER JOIN accounts a ON a.id = t.sender_account_id
INNER JOIN customers c ON c.id = a.customer_id
INNER JOIN users u ON u.id = c.user_id
WHERE t.status = 'APPROVED'
ORDER BY u.full_name, t.created_at
LIMIT 100;

-- 11. Consistency check: this must return no row. Each balance equals the sum of its ledger entries.
SELECT a.account_number, a.balance, COALESCE(SUM(IF(l.entry_type = 'CREDIT', l.amount, -l.amount)), 0) AS ledger_sum
FROM accounts a
LEFT JOIN ledger_entries l ON l.account_id = a.id
GROUP BY a.id, a.account_number, a.balance
HAVING a.balance <> ledger_sum;

-- 12. Consistency check: this must return no row. Each approved transfer has exactly one debit and one credit.
SELECT t.reference, COUNT(l.id) AS entries
FROM transactions t
LEFT JOIN ledger_entries l ON l.transaction_id = t.id
WHERE t.status = 'APPROVED' AND t.transaction_type = 'TRANSFER'
GROUP BY t.id, t.reference
HAVING COUNT(l.id) <> 2;

-- 13. EXPLAIN shows that the search uses the index ix_tx_sender_time instead of reading the whole table.
EXPLAIN SELECT * FROM transactions WHERE sender_account_id = 1 AND created_at >= UTC_TIMESTAMP() - INTERVAL 1 DAY;
