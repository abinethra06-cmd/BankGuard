# Architecture

## The big picture

BankGuard has layers. Each layer talks only to the one below it.

| Layer | Package | Job | Must not |
|---|---|---|---|
| View | `view` | Reusable JavaFX parts: tables, charts, risk scale, dialogs | Know any business rule |
| Controller | `controller` | One class for each page: read the form, call a service, show the result | Contain SQL |
| Service | `service`, `simulation` | Business rules, role checks, database transactions | Use JavaFX |
| Domain | `model`, `dto`, `fraud`, `security`, `validation` | Data and pure calculations | Open a database connection |
| Repository | `repository` | SQL and mapping of rows to records | Decide about business rules |
| Infrastructure | `config`, `notification`, `report` | Pool, settings, events, files | – |

This is MVC with a service layer: *model* are the records, *view* is JavaFX, *controller* connects both.

## What happens when a customer sends money

1. `PaymentController` checks the fields and shows the receiver's shortened name.
2. `Async.run` moves the work to a background thread, so the window never freezes.
3. `TransactionService.submit` checks the session and the role, then the PIN.
4. `Database.inTransaction` opens one database transaction and passes the connection to the repositories.
5. Both account rows are locked with `SELECT ... FOR UPDATE`, always the smaller id first.
6. `TransactionPolicy` checks status, limits and balance.
7. `FraudEngine` calculates the score.
8. Transaction, rule results, balances, ledger, alert, audit entry and notifications are saved together, or not at all.
9. After the commit, `NotificationCenter` tells the open windows to refresh.

## Design patterns

| Pattern | Where | Why |
|---|---|---|
| Strategy | `FraudRule` with 12 classes | A new rule does not change the engine |
| Template method | `AbstractFraudRule.evaluate`, `ReportWriter.save` | Common steps once, special steps in the subclass |
| Factory | `FraudRuleFactory`, `ReportWriter.forFile` | One place decides which class is created |
| Observer | `NotificationCenter`, `NotificationListener` | Services do not know the user interface |
| Repository | `repository` | All SQL in one package |
| Dependency injection | Constructors, connected in `AppContext` | Tests can pass another clock or database |
| MVC | `model`, `view`, `controller` | Screens can change without changing rules |

There is no framework for dependency injection. `AppContext` creates all objects by hand in about 40 lines, which is enough for this size and easy to explain.

## Threads

| Thread | Work |
|---|---|
| JavaFX Application Thread | Only drawing and events |
| `worker-1` to `worker-4` | Database calls, fraud checks, PDF and CSV files |
| `notifications` | Takes events from a queue and informs listeners |

`Async` uses a JavaFX `Task`. `PagedTable` uses a JavaFX `Service`, which can be started again for each page. When the window closes, `Async.shutdown` waits up to three seconds for running work, then the pool is closed.

## Important decisions

**Pending money is not reserved.** While a payment waits for a code or an analyst, the balance does not change. The balance and all limits are checked again before the final step. Advantage: no blocked money after a cancelled payment. Disadvantage: an approved payment can still fail because the customer spent the money in the meantime. The status is then `FAILED` with a reason.

**READ COMMITTED.** After waiting for a row lock, the code must see the newest committed data, for example the transfers of today. With MySQL's default (`REPEATABLE READ`) a normal `SELECT` could show an older state.

**The laboratory shares only the engine.** `SimulationService` has no access to account or transaction code. It builds an invented history in memory.

**Programmatic screens, one FXML page.** Most pages repeat the same building blocks, so methods in `Ui` are shorter than many FXML files. The login page uses FXML with a controller factory to show how FXML and constructor injection work together.

## Adding a new fraud rule

1. Create a class in `fraud/rules` that extends `AbstractFraudRule` and implements `check`.
2. Add it to `FraudRuleFactory`.
3. Add a migration that inserts a row into `fraud_rules`.
4. Write two tests in `FraudRulesTest`: just below and just above the threshold.
