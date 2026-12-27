# Tests

## Commands

| Command | What it does | Needs MySQL |
|---|---|---|
| `.\mvnw.cmd clean test` | Unit tests (`*Test`) with Surefire | No |
| `.\scripts\test.ps1 -Integration` | Creates `bankguard_test`, then runs unit and MySQL tests (`*IT`) with Failsafe | Yes |
| `.\mvnw.cmd -Pintegration clean verify` | The same without creating the database again | Yes |

## Protection of the main database

The MySQL tests delete all data before each test. So `MySqlTestBase` checks three things: the name in `DB_TEST_NAME` (default `bankguard_test`) contains "test", it differs from `DB_NAME`, and the connected database really has this name. Otherwise the tests stop.

## Unit tests

| Class | Checks |
|---|---|
| `PasswordHasherTest` | Hash, verify, salt, damaged hashes |
| `SessionManagerTest` | Roles, owner check, timeout, logout |
| `LockPolicyTest` | Lock after five failures, end of the lock, masking |
| `ValidatorTest` | Registration, email, phone, password, PIN, age |
| `MoneyTest` | Indian format, invalid amounts, wildcards in searches |
| `TransactionPolicyTest` | Deposit, withdrawal, transfer, limits, minimum balance |
| `FraudRulesTest` | Each of the 12 rules just below and just above its threshold |
| `FraudEngineTest` | Score, cap at 100, borders 29/30, 59/60, 79/80, example with 85 points, all 10 scenarios |
| `WorkflowTest` | Status changes and order of the queue |
| `NotificationCenterTest` | Observer, background thread, broken listener |
| `ReportWriterTest` | PDF with ₹ and page numbers, CSV protection, saving |
| `AppConfigTest` | `.env` file, SQL script splitter, error texts |

`TestClock` moves the time by hand. So a test can check "after exactly 24 hours" at once.

## MySQL tests

`BankingIT`: connection, registration, unique email and phone, login lock and unlock, password and PIN, deposit, withdrawal, transfer, insufficient balance, frozen account, duplicate key, eight clicks at the same moment, rollback in the middle, negative balance refused by MySQL, 20 parallel withdrawals, 40 opposite transfers, beneficiaries, access to foreign data, SQL injection.

`FraudIT`: waiting payments move no money, approval once, six parallel approvals, second balance check, rejection, verification code (right, wrong, expired), blocking, customer report, isolation of the laboratory, changes of rules and settings, all reports and dashboards, complaints.

## Results on 27 December 2026

These checks were run during development on Linux, with JDK 21, MySQL 8.0.46, JavaFX 11, HikariCP 2.7.9, PDFBox 2.0.29, Logback 1.2.11 and the MariaDB JDBC driver, because Maven Central could not be reached there.

| Check | Result |
|---|---|
| Compile with JDK 21 | No errors |
| Unit tests | 117 of 117 passed |
| MySQL integration tests | 34 of 34 passed |
| Setup program: first run, second run, demo data, reset | Worked. The second run changed nothing |
| Rights of the application user | Delete and update on ledger and audit log refused by MySQL |
| All ledger sums equal the balances in the demo data | Yes |
| All required screens of the three roles opened in the real application | No errors |
| Click test through registration, payments, verification, investigation, laboratory and reports | Passed |
| All 8 reports as PDF and CSV | Created. Six PDF files were also checked by eye |
| `queries.sql` | All queries ran |
| Packaging with `jpackage` as a Linux folder | Started |
| PowerShell scripts | Only the syntax was checked |

## Not verified

- The Maven commands with the exact versions in `pom.xml` (JavaFX 21, HikariCP 5.1, PDFBox 2.0.35, Logback 1.5)
- MySQL 8.4 and MySQL Connector/J
- Windows: the scripts, the look of the window, `BankGuard.exe` and the `.msi` installer
- Many users at the same time over a network

The first start on your computer checks most of these points. If something fails, see [TROUBLESHOOTING.md](TROUBLESHOOTING.md).

## Check by hand

1. Register a customer, approve the account as administrator, deposit money.
2. Follow [DEMO_GUIDE.md](DEMO_GUIDE.md).
3. Run query 11 in `database/queries.sql`. It must return no row.
