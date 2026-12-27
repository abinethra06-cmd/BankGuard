# Interview guide

Learn the ideas, not the sentences. Open the named class while you read, and change one thing in the code yourself. An interviewer will ask "why".

## One-minute explanation

"BankGuard is a desktop banking simulation in Java 21 with JavaFX and MySQL. Customers can deposit, withdraw and transfer simulated money. Before any money moves, a fraud engine checks the payment with twelve rules, for example an unusually large amount or a new device. It gives points up to 100 and explains each point. Low scores are approved, medium ones need a code, high ones go to an analyst, and critical ones are blocked. Transfers are ACID transactions with row locks and a ledger, and I tested them with parallel threads on a real MySQL database."

## Two-minute explanation

Say the one-minute version, then add:

"The code has layers. JavaFX controllers call services, services contain the business rules, and repositories contain the SQL. The fraud engine is separate and has no database access, so I can test it easily and use it in a simulation lab. Each rule is its own class behind one interface. That is the Strategy pattern.

For a transfer, I lock both account rows with SELECT FOR UPDATE, always the smaller ID first to avoid deadlocks. Then I check limits and balance, run the engine and write debit, credit and ledger in one commit. An idempotency key stops double payments.

There are three roles. The role is checked in every service method, not only in the menu. Passwords and PINs are hashed with PBKDF2."

## Five-minute technical explanation

1. **Problem (30 seconds).** Balances must stay correct with parallel payments, and a stopped payment needs a reason.
2. **Architecture (1 minute).** Draw the layers: view and controller, service, repository, MySQL. Show the fraud engine at the side.
3. **One transfer (1.5 minutes).** PIN, locks in order, idempotency key, `TransactionPolicy`, engine, decision, `post`, commit, notification. Say what happens after an exception: rollback, then a `FAILED` entry in a new transaction.
4. **Fraud engine (1 minute).** `FraudContext` contains everything that rules may see. Explain the sliding window of rule 2. Show the example 30 + 25 + 20 + 10 = 85.
5. **Investigation (30 seconds).** PriorityQueue, fixed steps, approval checks the balance again, no second approval.
6. **Quality (30 seconds).** Unit tests with a movable clock, MySQL tests with 20 and 40 parallel payments, restricted database user. Then name one limit: no server between desktop and database.

## Demonstration script

See [DEMO_GUIDE.md](DEMO_GUIDE.md). Short version: normal transfer → transfer with code → transfer from a new device in Dubai → analyst rejects it → simulation lab → audit log.

## Resume bullet points

- Built a desktop banking simulation with three roles in Java 21, JavaFX and MySQL, with a service layer, JDBC repositories and constructor injection.
- Designed an explainable fraud engine with 12 configurable rules (Strategy pattern) that scores payments from 0 to 100 before execution.
- Implemented ACID transfers with row locks in fixed order, idempotency keys and an append-only ledger, and tested them with parallel threads.
- Secured logins and PINs with salted PBKDF2 hashes, account lockout, role checks in the service layer and a database user with limited rights.
- Wrote JUnit 5 unit and MySQL integration tests, PDF and CSV reports, and an investigation workflow with a priority queue.

Use only points that you can explain in detail.

## Questions and answers


### Project

**1. What is BankGuard?**

A desktop application in Java that simulates a bank. It checks each withdrawal and transfer with twelve fraud rules before money moves, explains the result, and gives suspicious cases to an analyst.

**2. Which problem does it solve?**

Simple banking projects only change balances. BankGuard shows how to move money safely when many things happen at once, and how to explain why a payment was stopped.

**3. Is it a real bank system?**

No. All money, customers, devices and places are invented. It is a learning project and was not checked for real use.

**4. Does it use AI?**

No. It uses fixed rules with points. I say this clearly, because a rule engine is not machine learning. The advantage is that every decision can be explained and tested.

**5. What was the hardest part?**

Payments at the same time. The test with 20 parallel withdrawals from one account shows that exactly four succeed and the minimum balance is never broken.


### Architecture

**6. Explain the architecture.**

Layers: JavaFX pages call services, services contain the rules, repositories contain the SQL, MySQL stores the data. The fraud engine is separate and has no database access.

**7. Where is MVC?**

Model: the records in `model`. View: the JavaFX parts in `view`. Controller: one class for each page in `controller`. Between controller and database there is a service layer.

**8. Why a service layer?**

Business rules and role checks are in one place. The user interface, the tests and the demo data generator all use the same code.

**9. Why no Spring?**

The project should show the basics: JDBC, transactions and dependency injection by hand. `AppContext` connects the objects in about 40 lines.

**10. How do you inject dependencies?**

Through constructors. For example, `TransactionService` gets the context, the auth service and the fraud engine. Tests pass a `TestClock` instead of the real clock.


### Core Java and OOP

**11. Show the four OOP principles in your code.**

Encapsulation: `Session` can only be created by `SessionManager`. Abstraction: `FraudRule`. Inheritance: `AbstractFraudRule`. Polymorphism: the engine calls `evaluate` and each rule does something different.

**12. Why both an interface and an abstract class for rules?**

The interface is the contract for the engine. The abstract class saves the common part, for example the case that a rule is switched off.

**13. Why records?**

Most objects only carry data. Records are immutable and short. For `User` I replaced `toString`, so a hash can never appear in a log.

**14. Why BigDecimal and not double?**

`double` is binary and cannot store 0.1 exactly. In money, 0.1 + 0.2 must be 0.3. In MySQL I use `DECIMAL(19,2)`.

**15. Checked or unchecked exceptions?**

Unchecked. Business exceptions extend `BankGuardException` and are shown at one place, in `Async`. Checked exceptions would have to be written in every method in between.

**16. What do enums do here besides naming values?**

They contain rules. `TransactionStatus.canBecome` knows which status may follow. `Scenario` contains the start values of the laboratory.

**17. What is try-with-resources?**

It closes connections, statements and files automatically, also after an exception. I use it in `Sql`, `Database` and `ReportWriter`.

**18. Why do you inject a Clock?**

Rules depend on time. With a movable `TestClock` I can test "exactly 24 hours" without waiting.


### Collections and DSA

**19. Where do you use a PriorityQueue?**

In `InvestigationQueue`. The case with the highest score comes first, then the oldest. Insert and remove cost O(log n).

**20. Explain the sliding window.**

For rapid payments I keep the times of the last ten minutes in a Deque. New times enter at the back, old ones leave at the front. Each time enters and leaves once, so the cost is O(n).

**21. HashMap or TreeMap?**

I need access by ID and no sorted order, so HashMap with O(1) on average. The engine uses a `LinkedHashMap` to keep the order of the rules.

**22. Where does a HashSet help?**

Rule 6 counts different receivers. The set keeps each account number only once.

**23. How is the usual place of a customer found?**

Frequency counting: a map from place to number of payments. If the current place has a share below 10 percent, the rule is triggered.

**24. Why paging?**

A table with 100,000 transactions would need much memory and time. MySQL sends 25 rows for each page with `LIMIT` and `OFFSET`.


### Threads

**25. How do you keep the window responsive?**

Database calls and files run in an `ExecutorService` with four threads. The result comes back to the JavaFX thread through a `Task`.

**26. Why can only one thread change the screen?**

JavaFX is not thread-safe. Other threads use `Platform.runLater` or the callbacks of a `Task`.

**27. Difference between Task and Service?**

A `Task` runs once. A `Service` creates a new `Task` for each start. The paged table needs that.

**28. What is a race condition? Example from your project.**

Two withdrawals read the same balance of ₹5,000 and both take ₹4,000. Without a lock, the second write would overwrite the first. The row lock makes the second one wait and read the new balance.

**29. Why not `synchronized`?**

It protects only one Java process. Two computers use the same database, so the lock must be in the database.


### JDBC and MySQL

**30. How does PreparedStatement stop SQL injection?**

SQL text and values travel separately. The input `' OR 1=1` is only a text to compare with. There is a test for this.

**31. What does HikariCP do?**

It keeps up to ten open connections ready. Opening a connection for each query would be slow.

**32. What is ACID in your transfer?**

Atomic: debit, credit and ledger together. Consistent: checks and constraints hold. Isolated: row locks. Durable: after the commit, InnoDB has the data on disk.

**33. When do you roll back?**

After any exception in `Database.inTransaction`. The test `aFailureInTheMiddleRollsEverythingBack` stops after the debit and checks that the money is still there.

**34. What is SELECT FOR UPDATE?**

It reads a row and locks it until the commit. Other payments for this account wait.

**35. How do you prevent deadlocks?**

Both accounts are always locked in the order of their IDs. If MySQL still reports a deadlock, the transaction is repeated up to three times.

**36. Which isolation level, and why?**

READ COMMITTED. After waiting for the lock I must see payments that were committed in the meantime, for the daily limit.

**37. INNER JOIN or LEFT JOIN?**

INNER JOIN returns only pairs. LEFT JOIN keeps all rows of the left table. A deposit has no sender, so the transaction query needs LEFT JOIN. See `queries.sql`, 1 and 2.

**38. WHERE or HAVING?**

WHERE filters rows before grouping, HAVING filters groups after it. See `queries.sql`, 4.

**39. Which indexes did you create and why?**

For example `(sender_account_id, created_at)`, because the daily limit and the statement search for one account in a period. `EXPLAIN` shows that it is used.

**40. Are your tables normalized?**

Yes, third normal form, with three exceptions for speed or history. The most important one is the stored balance, which the ledger can prove.

**41. Why a ledger if you have the balance?**

The ledger shows how the balance was built and is never changed. It is the proof if a balance is questioned.


### Security

**42. How do you store passwords?**

With PBKDF2: 600,000 iterations and an own random salt. The database contains only the hash.

**43. What does a salt do?**

Two people with the same password get different hashes. Prepared tables with hashes become useless.

**44. Why check roles in the service?**

A hidden button is not protection. If somebody calls the method another way, `SessionManager.require` still stops it.

**45. How do you stop a double payment?**

Each form has an idempotency key. The key is checked after the account lock, and the database has a unique constraint as a second barrier.

**46. What is the biggest security weakness?**

The desktop application connects directly to MySQL. Whoever has the `.env` file can read the database. A real system needs a server in between.

**47. Why does the customer not see the risk score?**

Points and weights would help a fraudster to stay just below the border. The customer sees only what was unusual.


### Fraud detection

**48. How is the score calculated?**

Each triggered rule adds its weight. The sum is capped at 100. Below 30 the payment is approved, below 60 a code is needed, below 80 an analyst decides, from 80 it is blocked.

**49. Which design pattern is used for the rules?**

Strategy. Each rule is a class with the same method. A factory creates the list.

**50. What is a false positive? How do you handle it?**

A normal payment that looks suspicious, for example on holiday. An analyst marks it, the receiver does not get a bad mark for it, and the rule report shows how often each rule was wrong.

**51. What if a waiting customer spends the money?**

I do not reserve money. Before the approval, balance and limits are checked again. If the money is gone, the status becomes `FAILED`.

**52. Can an analyst approve twice?**

No. The row lock makes the second click wait. Then the status is `APPROVED`, which has no next status. The test uses six threads.

**53. How do you know that the lab does not change real data?**

`SimulationService` has no access to account code. A test runs all ten scenarios and compares the number of transactions, ledger lines, alerts and the balance before and after.


### Testing and limits

**54. How did you test?**

Unit tests for all pure logic, and integration tests with a real MySQL server in a separate database. The tests refuse to run if the database name does not contain "test".

**55. Unit test or integration test?**

A unit test checks one class without a database and is fast. An integration test checks that Java, SQL and constraints work together.

**56. How do you test borders?**

For each rule, one value just below and one exactly at the threshold. For the score 29 and 30, 59 and 60, 79 and 80.

**57. What are the limits of the project?**

Hand-made weights, no real devices or SMS, no server, no external security check, and it was never used with many users.

**58. What would you do next?**

A REST server between application and database, two-factor login, and weights that are tuned with the results of the investigations.
