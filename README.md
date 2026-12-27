# BankGuard – Smart Banking and Fraud Detection System

**Secure Transactions. Intelligent Detection. Trusted Banking.**

A Java desktop application that simulates a bank and checks each payment with twelve explainable fraud rules before any money moves.

> Educational simulation. There is no real bank, no real money, no UPI and no payment gateway. The rules are fixed and do not use machine learning. They cannot guarantee that real fraud is found.

![Investigation of a suspicious transaction](screenshots/investigation.png)

## Contents

[Problem](#problem) · [Solution](#solution) · [Features](#key-features) · [Technology](#technology-stack) · [Quick start](#quick-start-on-windows) · [Demo logins](#demo-logins) · [Architecture](#system-architecture) · [Database](#database-er-diagram) · [Fraud detection](#fraud-detection-workflow) · [Tests](#tests) · [Concepts](#java-and-dsa-concepts) · [Security](#security-features) · [Limitations](#known-limitations) · [Resume text](#resume-ready-description)

## Problem

Many college banking projects only add and subtract balances. A real bank has harder problems: two payments at the same moment, a power failure in the middle of a transfer, a stolen password, and the question why a payment was stopped.

## Solution

BankGuard moves simulated money with full database transactions and an append-only ledger. A separate fraud engine compares each payment with the normal behaviour of the customer. It gives points from 0 to 100, explains every point and then approves, asks for a code, holds for review or blocks. Fraud analysts investigate the alerts in a fixed workflow.

## Key features

| Customer | Bank administrator | Fraud analyst |
|---|---|---|
| Registration, login, profile, password and PIN | Approve, reject, freeze and deactivate accounts | Fraud dashboard with charts |
| Deposit, withdrawal, transfer with receipt | Search customers and transactions | Queue ordered by risk and age |
| Beneficiaries with history | Transaction limits and system settings | Investigation with notes, approve or reject |
| Search, sort and filter transactions | Complaints and unlock requests | Change weight and threshold of each rule |
| PDF and CSV statements | Read-only audit log | Fraud Simulation Lab with 10 scenarios |
| Fraud alerts, reports, notifications | Dashboard and reports | Rule performance and fraud reports |

The window has a light and a dark mode, a collapsible menu and works from 960 x 620 pixels.

## Technology stack

| Part | Technology |
|---|---|
| Language | Java 21 LTS |
| User interface | JavaFX 21, JavaFX CSS, one FXML page (login), JavaFX Charts |
| Database | MySQL 8.4 LTS, InnoDB, JDBC, MySQL Connector/J, HikariCP |
| Security | PBKDF2 with HMAC-SHA256 from the JDK |
| Reports | Apache PDFBox, CSV |
| Logging | SLF4J and Logback |
| Build and tests | Maven (wrapper included), JUnit 5 |

## Prerequisites

- Windows 10 or 11 (Linux and macOS work with the same Maven commands)
- JDK 21 or newer
- MySQL Community Server 8.4
- Internet only for the first start, when Maven downloads the libraries

Never installed Java or MySQL before? Follow [docs/INSTALLATION.md](docs/INSTALLATION.md) step by step.

## Quick start on Windows

Open PowerShell in the project folder:

```powershell
Set-ExecutionPolicy -Scope Process Bypass
.\scripts\setup.ps1
.\scripts\run.ps1
```

`setup.ps1` asks once for your MySQL root password. It creates `.env` with a random password, the database `bankguard_db`, a restricted user, all tables and the demo data. You can run it again without harm.

The same start with Maven:

```powershell
.\mvnw.cmd clean javafx:run
```

```bash
mvn clean javafx:run
```

### MySQL configuration

The application reads real environment variables first and then the file `.env` (see `.env.example`):

```env
DB_HOST=localhost
DB_PORT=3306
DB_NAME=bankguard_db
DB_USER=bankguard_user
DB_PASSWORD=your_mysql_password
BANKGUARD_DEMO=true
```

Manual setup with MySQL Workbench is described in [docs/INSTALLATION.md](docs/INSTALLATION.md).

## Demo logins

For development only. They exist after the demo data is loaded, and the login page shows them only with `BANKGUARD_DEMO=true`.

| Role | Email | Password |
|---|---|---|
| Customer | `customer@bankguard.demo` | `Demo@1234` |
| Bank administrator | `admin@bankguard.demo` | `Demo@1234` |
| Fraud analyst | `analyst@bankguard.demo` | `Demo@1234` |

The transaction PIN of all demo customers is `2580`.

## System architecture

```mermaid
flowchart TB
  subgraph UI["JavaFX user interface"]
    V[view: tables, charts, risk scale] --- C[controller: one class for each page]
  end
  C -->|background thread| S
  subgraph Core["Business logic"]
    S[service: roles, transactions, workflow] --> F[fraud: engine, 12 rules, scoring]
    L[simulation: laboratory] --> F
    S --> SEC[security: sessions, PBKDF2, lock policy]
    S --> RP[report: PDF and CSV]
    S --> N[notification: queue and observers]
  end
  S --> R[repository: PreparedStatement only]
  L --> R
  R --> H[HikariCP pool] --> DB[(MySQL InnoDB)]
  N -. refresh .-> C
```

More in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Database ER diagram

```mermaid
erDiagram
  roles ||--o{ users : has
  users ||--o| customers : "is a"
  customers ||--o{ accounts : owns
  customers ||--o{ devices : uses
  customers ||--o{ beneficiaries : saves
  accounts ||--o{ beneficiaries : "is receiver in"
  accounts ||--o{ transactions : "sends or receives"
  transactions ||--o{ ledger_entries : creates
  accounts ||--o{ ledger_entries : records
  transactions ||--o{ fraud_rule_results : "is checked by"
  fraud_rules ||--o{ fraud_rule_results : gives
  transactions ||--o| fraud_alerts : raises
  transactions ||--o| verification_challenges : "waits for"
  fraud_alerts ||--o{ investigation_records : contains
  users ||--o{ login_attempts : makes
  users ||--o{ audit_logs : causes
  users ||--o{ notifications : receives
  customers ||--o{ customer_complaints : writes
  users ||--o{ account_unlock_requests : sends
  users ||--o{ simulation_records : runs
```

`system_settings` and `schema_version` have no relations. `simulation_records` has no link to accounts or transactions on purpose. Details: [docs/DATABASE.md](docs/DATABASE.md).

## Transaction workflow

```mermaid
flowchart TD
  A[Customer sends the form] --> B{PIN correct?}
  B -- no --> B1[Count the attempt, lock after 5]
  B -- yes --> C[Lock both account rows, smaller id first]
  C --> D{Same idempotency key?}
  D -- yes --> D1[Duplicate: nothing happens]
  D -- no --> E{Status, limits and balance fine?}
  E -- no --> E1[Roll back, save as FAILED]
  E -- yes --> F[Fraud engine]
  F -->|LOW| G[Debit, credit and ledger in one commit]
  F -->|MEDIUM| H[VERIFICATION_REQUIRED: simulated code]
  F -->|HIGH| I[PENDING_REVIEW: analyst decides]
  F -->|CRITICAL| J[BLOCKED and alert]
  H --> K[Check balance and limits again]
  I --> K
  K --> G
```

Money is not reserved while a transaction waits. The balance, the account status and the limits are checked again before the final approval.

## Fraud detection workflow

```mermaid
flowchart LR
  P[Payment] --> X[FraudContext: amount, time, device, place, 90 days of history]
  X --> R[12 rules, each one a class]
  R --> S[Add the points, maximum 100]
  S --> T{Category}
  T --> U[Decision with explanation]
  U --> V[Alert, investigation, result]
```

## Risk scoring

Each triggered rule adds its points. The sum is capped at 100.

| Score | Category | Action |
|---|---|---|
| 0–29 | LOW | Approve |
| 30–59 | MEDIUM | Ask for a simulated verification code |
| 60–79 | HIGH | Hold until an analyst decides |
| 80–100 | CRITICAL | Block and create an alert |

Example: large amount +30, rapid transactions +25, new beneficiary +20 and unusual time +10 make 85 points, so the payment is blocked. This example is a unit test (`FraudEngineTest`). All rules with their default values: [docs/FRAUD_RULES.md](docs/FRAUD_RULES.md).

## Authentication workflow

```mermaid
sequenceDiagram
  participant U as User
  participant A as AuthService
  participant D as MySQL
  U->>A: email, password, simulated device
  A->>D: find the user
  A->>A: compare PBKDF2 hashes
  alt wrong password
    A->>D: count the attempt, lock after 5, audit entry
    A-->>U: "The email or password is wrong."
  else correct
    A->>D: reset the counter, save device, audit entry
    A-->>U: session with role
  end
  Note over U,A: 10 minutes without activity end the session
```

## Project structure

```text
BankGuard/
├── pom.xml, mvnw, mvnw.cmd      Maven configuration and wrapper
├── .env.example                 names of all settings
├── database/                    SQL scripts, demo data, migrations
├── docs/                        eleven guides
├── screenshots/
├── scripts/                     setup, run, test, reset, package (PowerShell)
└── src/
    ├── main/java/com/bankguard/
    │   ├── config/              .env loader, pool, setup program, wiring
    │   ├── model/, dto/         records and enums
    │   ├── repository/          SQL
    │   ├── service/             business logic
    │   ├── security/, validation/, exception/
    │   ├── fraud/               engine, rules, scoring
    │   ├── simulation/          laboratory
    │   ├── report/, notification/, util/
    │   └── controller/, view/   JavaFX
    ├── main/resources/          CSS, FXML, fonts, icons, logback.xml
    └── test/java/               unit tests (*Test) and MySQL tests (*IT)
```

## Tests

```powershell
.\mvnw.cmd clean test                 # unit tests, no database needed
.\scripts\test.ps1 -Integration       # also MySQL tests, in the separate database bankguard_test
```

The integration tests refuse to start if the database name does not contain "test". What was run and what was not is written in [docs/TESTING.md](docs/TESTING.md).

## Java and DSA concepts

| Concept | Where |
|---|---|
| Interface, abstract class, polymorphism (Strategy) | `FraudRule`, `AbstractFraudRule` and 12 rules |
| Records, enums, generics, streams, Optional | `model`, `dto`, `Page<T>`, services |
| Threads, ExecutorService, Task, Service | `Async`, `PagedTable`, `NotificationCenter` |
| PriorityQueue and Comparator | `InvestigationQueue` |
| Sliding window with a Deque | `RapidTransactionsRule` |
| HashMap, HashSet, frequency counting | `FraudEngine`, `MultipleBeneficiariesRule`, `UnusualLocationRule` |
| BlockingQueue (producer and consumer) | `NotificationCenter` |

With explanations, complexity and interview questions: [docs/JAVA_DSA_CONCEPTS.md](docs/JAVA_DSA_CONCEPTS.md).

## Security features

- PBKDF2 with 600,000 iterations and an own salt for each password and PIN
- Login and PIN lock after five failures, automatic logout after inactivity
- Roles are checked in the menu and again in every service method
- PreparedStatement for every value
- A database user who cannot change or delete ledger and audit entries
- Customers do not see risk points or weights

Details and open points: [docs/SECURITY.md](docs/SECURITY.md).

## Known limitations

- This is a learning project, not banking software. It was not checked by a security auditor.
- Fixed rules create false positives and miss new fraud patterns. The default weights are chosen by hand and were not tuned with real data.
- Devices and locations are chosen by the user. The application cannot see real ones.
- Verification codes are shown on the screen, because there is no SMS.
- The desktop application connects directly to MySQL. A real bank would put a server between them.
- A blocked transaction stays blocked, also after a false positive. The customer must send it again.
- The packaged application does not contain MySQL.

## Future enhancements

- A REST server between the desktop application and the database
- Two-factor login with an authenticator app
- Tuning of the weights with the results of the investigations
- Scheduled payments and account interest

## Documentation

[Installation](docs/INSTALLATION.md) · [Demo guide](docs/DEMO_GUIDE.md) · [Interview guide](docs/INTERVIEW_GUIDE.md) · [Architecture](docs/ARCHITECTURE.md) · [Database](docs/DATABASE.md) · [Fraud rules](docs/FRAUD_RULES.md) · [Java and DSA](docs/JAVA_DSA_CONCEPTS.md) · [Services](docs/API_AND_SERVICE_GUIDE.md) · [Tests](docs/TESTING.md) · [Security](docs/SECURITY.md) · [Troubleshooting](docs/TROUBLESHOOTING.md)

## Resume-ready description

> **BankGuard – Smart Banking and Fraud Detection System** (Java 21, JavaFX, MySQL, JDBC, JUnit 5). Desktop banking simulation with three roles, ACID transfers, an append-only ledger and an explainable rule engine of 12 fraud rules that approves, verifies, holds or blocks payments before execution.

More bullet points are in the [interview guide](docs/INTERVIEW_GUIDE.md#resume-bullet-points).

## License

MIT, see [LICENSE](LICENSE). Noto Sans is used under the SIL Open Font License, the icon shapes come from Material Icons under the Apache License 2.0. Both texts are next to the files in `src/main/resources`.
