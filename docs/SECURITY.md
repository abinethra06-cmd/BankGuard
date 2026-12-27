# Security

BankGuard shows good habits for a learning project. It was not tested by security experts and must not be used for real money or real personal data.

| Danger | Protection | Where |
|---|---|---|
| Stolen database shows passwords | PBKDF2-HMAC-SHA256, 600,000 iterations, 16 bytes of random salt for each value | `PasswordHasher` |
| Guessing passwords or PINs | Lock for 15 minutes after 5 failures. Both values can be changed | `LockPolicy`, `AuthService` |
| Finding out which emails exist | Same message and same calculation time for an unknown email. An unlock request always gets the same answer | `AuthService.login`, `SupportService` |
| SQL injection | All values are parameters of a `PreparedStatement`. Sorting uses an enum with fixed SQL texts | `Sql`, `TransactionFilter.Sort` |
| Customer opens admin functions | The service checks the role in each method. A hidden menu entry is not protection | `SessionManager.require` |
| Customer reads other customers' data | Owner check with the customer ID of the session, never with an ID from the form | `SessionManager.requireOwner` |
| Somebody uses an open computer | Logout after 10 minutes, PIN for each payment, password needed to change the PIN | `ShellController`, `AuthService` |
| Double payment | Idempotency key, row locks, unique keys | `TransactionService` |
| Changed ledger or audit log | No update method in Java. The MySQL user has no `UPDATE` or `DELETE` right on both tables | `grants.sql` |
| Secrets in Git | `.env` is ignored. `setup.ps1` creates a random password | `.gitignore` |
| Secrets in logs | Records with secrets hide them in `toString`. Database errors show a general text, details go to the log file | `User`, `TransactionRequest`, `Database` |
| Formulas in CSV files | Texts that start with `=`, `+`, `-` or `@` get an apostrophe | `CsvReportWriter` |
| Helping fraudsters | Customers see which rule was unusual, but no points, weights or borders | `TransactionService.hideInternals` |

## Rights of the database user

`bankguard_user` cannot create or drop tables. It can delete only from `verification_challenges` and `simulation_records`. The setup uses the root user once. The application refuses `root` as `DB_USER` during the setup.

## Audit log

It records logins, logouts, password and PIN changes, account decisions, payments, rule and setting changes, investigations, unlock requests and reports. It never contains passwords, PINs or verification codes. The page for administrators can only read.

## What is missing for a real bank

- **A server.** The desktop application has the database password in `.env`. Anybody with this file can read the database directly and go around the role checks in Java. Real systems put a server in between.
- Encrypted connections. For a remote MySQL server, set `DB_OPTIONS=sslMode=REQUIRED` in `.env`.
- Two-factor login, device certificates, encryption of personal data, backups, penetration tests.
- A Java `String` from a password field stays in memory until the garbage collector removes it.
- After five wrong passwords, the lock message shows that the login exists. The registration form also says if an email is already used.
- The "same time" for unknown emails covers the hash calculation, not every small difference.
