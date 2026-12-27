# Services

BankGuard has no web API. The "API" are the public methods of the service classes. Every method gets a `Session`, checks the role first and throws a `BankGuardException` with a clear text if something is wrong.

```java
AppContext app = new AppContext(Database.connect(AppConfig.load()), Clock.systemUTC(), new PasswordHasher());
Session session = app.auth().login("customer@bankguard.demo", password, "Personal laptop");
Page<Transaction> newest = app.transactions().history(session, null, TransactionFilter.none(), 0, 25);
```

## Overview

| Service | Role | Main methods |
|---|---|---|
| `AuthService` | All | `register`, `login`, `logout`, `changePassword`, `changePin` |
| `AccountService` | Customer | `myAccounts`, `openAccount`, `receiverName`, `beneficiaries`, `addBeneficiary`, `removeBeneficiary` |
| | Administrator | `search`, `changeStatus`, `setMinimumBalance` |
| `TransactionService` | Customer | `submit`, `issueCode`, `confirm`, `cancel`, `history` |
| | Analyst | `decide` |
| | Staff | `all` |
| | All | `details` (content depends on the role) |
| `InvestigationService` | Analyst | `alerts`, `queue`, `take`, `start`, `addNote`, `conclude`, `resolve`, `pattern`, `rules`, `updateRule`, `performance` |
| | Customer | `myAlerts`, `report` |
| `SupportService` | Customer | `profile`, `updateProfile`, `complain`, `requestAccountUnlock` |
| | Administrator | `complaints`, `answer`, `unlockRequests`, `decideUnlock` |
| | All | `notifications`, `unread`, `markRead`, `markAllRead` |
| | Without login | `requestLoginUnlock` |
| `AdminService` | Administrator | `customers`, `accountsOf`, `setLoginActive`, `settings`, `updateSettings`, `auditLog` |
| `AnalyticsService` | One method for each role | `customer`, `admin`, `analyst` |
| `SimulationService` | Analyst | `run`, `history`, `reset` |
| `ReportService` | Depends on the report | `create`, `receipt` |

## `TransactionService.submit`

```java
TransactionDetails submit(Session session, TransactionRequest request)
```

| Result | Meaning |
|---|---|
| Status `APPROVED` | Money was moved |
| Status `VERIFICATION_REQUIRED` | Call `issueCode`, then `confirm` |
| Status `PENDING_REVIEW` | An analyst must call `decide` |
| Status `BLOCKED` | Final. An alert was created |
| `InsufficientBalanceException`, `TransactionLimitExceededException`, `AccountFrozenException`, `AccountInactiveException` | Nothing moved. A transaction with the status `FAILED` was saved |
| `DuplicateTransactionException` | The idempotency key was already used |
| `AuthenticationException` | Wrong PIN, or the session has ended |
| `InvalidAccountException` | The receiver does not exist or cannot receive money |

## Exceptions

All expected problems extend `BankGuardException`. Their text can be shown to the user. `DatabaseOperationException` hides the SQL details and writes them to the log. All other exceptions are programming errors: `Async.message` logs them and shows a general text.

## Transactions

Services never open connections by themselves:

```java
db.inTransaction(connection -> {
    // all repository calls with this connection belong together
    return result;   // commit
});                  // any exception: rollback
```

If MySQL reports a deadlock, the complete block runs again, at most three times. So a block must not do anything outside the database, for example show a message.
