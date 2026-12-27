# Database

MySQL 8.4 LTS, InnoDB, `utf8mb4`. The scripts also run on MySQL 8.0.16 or newer, because `CHECK` constraints work since that version.

## Files

| File | Content |
|---|---|
| `setup.sql` | Creates database and user. For manual setup in Workbench |
| `schema.sql` | Version 1: 20 tables, default rules and settings |
| `migrations/V2__...sql` | Version 2: table for simulated verification codes |
| `indexes.sql` | Extra indexes |
| `grants.sql` | Rights of the application user |
| `seed.sql` | Demo data |
| `queries.sql` | Example queries: joins, grouping, subqueries, window functions |
| `reset_demo.sql` | Deletes the demo data, with two safety checks |

`scripts\setup.ps1` runs them in the right order through the Java class `DatabaseSetup`. Tables are created with `IF NOT EXISTS`, default rows with `INSERT IGNORE`, and demo data only into an empty database. So the setup can be repeated.

## Tables

| Table | Meaning |
|---|---|
| `roles`, `users` | Login, hash, failed attempts, lock |
| `customers` | Personal data, transaction PIN hash |
| `accounts` | Number, type, status, balance, minimum balance |
| `transactions` | Every attempt with status, score and explanation |
| `ledger_entries` | Debits and credits. Never changed |
| `beneficiaries` | Saved receivers. Removed ones stay as history |
| `devices`, `login_attempts` | Input for the fraud rules |
| `fraud_rules`, `fraud_rule_results` | Settings and the result of each rule for each transaction |
| `fraud_alerts`, `investigation_records` | Cases and their steps |
| `verification_challenges` | Hash of a simulated code, attempts, expiry |
| `notifications`, `audit_logs` | Messages and security log |
| `customer_complaints`, `account_unlock_requests` | Support |
| `system_settings` | Limits, risk borders, lock time |
| `simulation_records` | Laboratory runs, without any link to real data |
| `schema_version` | Applied versions |

## Money

`DECIMAL(19,2)` in MySQL and `BigDecimal` in Java. `double` cannot store 0.10 exactly, and small errors would add up.

Two facts are saved for each payment: the new balance in `accounts` and a line in `ledger_entries`. They are written in the same database transaction. Query 11 in `queries.sql` proves that both always match.

## Normalization

The tables are in third normal form: each fact is stored once. Three values are stored twice on purpose:

- `accounts.balance` could be calculated from the ledger. It is stored, because a sum over all entries for each payment would be slow. The row lock protects it.
- `transactions.explanation` could be built from the rule results. It is stored, because it must stay the same when an analyst changes a rule later.
- `fraud_alerts.risk_score` repeats the score of the transaction, so the queue can be sorted with one index.

## Safety in the database itself

- `CHECK (balance >= 0)`: a negative balance is impossible, even with a bug in Java.
- `UNIQUE (idempotency_key)`: the same request cannot be saved twice.
- `UNIQUE (transaction_id, account_id, entry_type)`: a transaction cannot be booked twice.
- Foreign keys without `ON DELETE CASCADE`: deleting a customer never deletes financial records silently.
- `grants.sql`: the application user has only `SELECT` and `INSERT` on `ledger_entries` and `audit_logs`.

## Indexes

An index is like the index of a book: MySQL finds rows without reading the whole table. Each index makes writing a little slower, so only often used searches have one.

| Search | Index |
|---|---|
| Account number, reference, idempotency key | Unique keys |
| Customer ID, beneficiary account ID | Foreign keys |
| Payments of an account in a period | `ix_tx_sender_time`, `ix_tx_receiver_time` |
| Date, status, risk score | `ix_tx_created`, `ix_tx_status`, `ix_tx_risk` |
| Open alerts by risk | `ix_alert_status` |
| Unread messages | `ix_note_user` |

## Time zone

All times are stored in UTC as `DATETIME(6)`. The application shows them in Indian time (`Asia/Kolkata`). SQL reports add 330 minutes, because India has no summer time.

## Demo data

`seed.sql` has 34 customers, 45 accounts and 796 transactions over almost six months. It was created by `DemoDataGenerator`, which plays the story through the real services. So all scores come from the real engine, and all balances match the ledger. Laboratory runs and everyday amounts are invented. At the end, the script moves all dates forward so that the last entry is from yesterday.

To create the file again (for developers, needs the test database):

```powershell
.\mvnw.cmd test-compile exec:java "-Dexec.mainClass=com.bankguard.demo.DemoDataGenerator" "-Dexec.classpathScope=test" "-Dexec.args=database/seed.sql"
```

## Changing the schema later

Never edit `schema.sql` for a database that is already in use. Add `migrations/V3__short_name.sql`, insert its number into `schema_version`, and add the file name in `DatabaseSetup.create`.
