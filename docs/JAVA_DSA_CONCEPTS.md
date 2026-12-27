# Java and DSA concepts in BankGuard

For each concept: where it is, why it is there, how it works, and a question that an interviewer may ask. Open the class next to this text.

## Core Java

| Concept | Class or method | Why it is used | Interview question |
|---|---|---|---|
| Classes, objects, constructors | `TransactionService` | Each object has one job and gets its helpers through the constructor | Why constructor injection instead of `new` inside the class? |
| Encapsulation | `Session` | The constructor is package-private, so only `SessionManager` can create a login | What would go wrong with a public constructor? |
| Abstraction, interface | `FraudRule` | The engine knows only "a rule can be evaluated" | Interface or abstract class? |
| Abstract class, inheritance | `AbstractFraudRule`, `ReportWriter` | Shared steps are written once | What is the template method pattern? |
| Polymorphism, overriding | `check` in 12 rules, `write` for PDF and CSV | The same call does different work | What is dynamic dispatch? |
| Overloading | `Validator.text`, `Dates.format`, `DataTable.column` | Same action with other parameters | How does the compiler choose the method? |
| Access modifiers | `private`, package-private and `public` in all packages | Small public surface | When do you use package-private? |
| `static` | `Money`, `Validator` | Pure functions without state | Can a static method be overridden? |
| `final` | Most classes and fields | Shows that a value does not change after construction | `final` variable, method and class: what is the difference? |
| Packages | `com.bankguard.*` | One package for each layer | What is a layered architecture? |
| Enums | `TransactionStatus.canBecome`, `Scenario` | Fixed values that carry their own rules | Why not `String` constants? |
| Records | `Transaction`, `Page<T>`, `RuleResult` | Data without setters. `equals` and `toString` come for free | When is a record the wrong choice? |
| Generics | `Page<T>`, `DataTable<T>`, `Sql.list` | One paging class for all lists, checked by the compiler | What is type erasure? |
| Exceptions | `BankGuardException` and its subclasses | Expected problems have a type and a clear text | Checked or unchecked, and why unchecked here? |
| Lambda expressions | `Database.inTransaction(c -> ...)` | The caller passes the work, the method adds commit and rollback | What is a functional interface? |
| Stream API | `FraudEngine.explain`, `ReportService` | Filter, map and collect in readable steps | Difference between `map` and `flatMap`? |
| Optional | `UserRepository.findByEmail` | "Not found" is visible in the type | Why not return `null`? |
| Date and Time API | `Dates`, `FraudContext` | `Instant` for storage, zone only for display and night rule | Why inject a `Clock`? |
| File handling | `ReportWriter.save`, `AppConfig.load` | Temporary file first, then move. A failure never leaves half a report | What does try-with-resources do? |
| JDBC | `Sql`, `Database` | Direct SQL with parameters | How does `PreparedStatement` stop SQL injection? |
| Sealed logic with `switch` | `RiskThresholds.decision` | The compiler reports a missing enum value | What is an exhaustive switch expression? |

## Multithreading

| Concept | Class | How it works |
|---|---|---|
| `ExecutorService` | `Async` | Four worker threads for all slow work. Creating a new thread for each click would be expensive |
| JavaFX `Task` | `Async.run` | Work in the background, result on the JavaFX thread |
| JavaFX `Service` | `PagedTable` | A task that can be started again for each page |
| `Platform.runLater` | `ShellController.onNotification` | Only the JavaFX thread may change the screen |
| Producer and consumer | `NotificationCenter` | Services add events to a `LinkedBlockingQueue`, one thread takes them |
| Thread-safe collections | `ConcurrentHashMap` in `SessionManager`, `CopyOnWriteArrayList` in `NotificationCenter` | Many threads read and write without own locks |
| `volatile` | `SessionManager.timeout` | A change is visible to all threads at once |
| Synchronization | MySQL row locks in `TransactionService.lockInOrder` | A Java lock would protect only one computer. The row lock protects all of them |

**Why not `synchronized` for payments?** Two bank employees may use two computers. `synchronized` works only inside one Java process. The database is the shared place, so the lock must be there.

## Data structures and algorithms

`n` is the number of elements.

### Sliding window with a Deque
- **Where:** `RapidTransactionsRule.busiestWindow`
- **Why:** Count the payments of the last 10 minutes.
- **How:** Times enter at the back. Old times leave at the front. At the end, the size is the count.
- **Cost:** O(n) time, because each element enters and leaves once. O(k) space for k elements in the window. Counting again for each element would cost O(n²).
- **Question:** Why does the inner `while` loop not make it O(n²)?

### PriorityQueue with a Comparator
- **Where:** `InvestigationQueue`
- **Why:** The most dangerous case must come first, then the oldest.
- **How:** A binary heap. `ORDER` compares the score (high first), the time and the ID.
- **Cost:** Insert and remove O(log n), look at the first O(1), all sorted O(n log n).
- **Question:** Is the iteration over a `PriorityQueue` sorted? (No. That is why `drain` uses `poll`.)

### HashMap
- **Where:** `FraudEngine` (rule by ID), `TransactionService.lockInOrder` (account by ID), `Ui.TONES`
- **Why:** Direct access by key.
- **Cost:** O(1) on average, O(log n) in the worst case, because long buckets become trees.
- **Question:** What happens when two keys have the same hash?

### HashSet
- **Where:** `MultipleBeneficiariesRule`
- **Why:** Count *different* receivers. A set ignores duplicates.
- **Cost:** O(n) for all receivers.
- **Question:** Why must `equals` and `hashCode` fit together?

### Frequency counting
- **Where:** `UnusualLocationRule`, `FrequencySpikeRule`
- **Why:** How often does a place appear, how many payments are normal in a day?
- **How:** `groupingBy` with `counting` fills a map from place to number.
- **Cost:** O(n) time, O(p) space for p places.
- **Question:** Solve "first unique character in a string" with the same idea.

### ArrayList
- **Where:** Results of `Sql.list`, history in `FraudContext`
- **Why:** The code adds at the end and reads in order.
- **Cost:** `add` O(1) on average, `get` O(1), insert in the middle O(n).
- **Question:** `ArrayList` or `LinkedList`, and why?

### Queue
- **Where:** `NotificationCenter`
- **Why:** First in, first out. `take` waits without using the processor.
- **Question:** Difference between `poll`, `take` and `remove`?

### Sorting
- **Where:** `DataTable` (click on a header), `lockInOrder` (IDs), `ORDER BY` in MySQL
- **Cost:** O(n log n). Large lists are sorted by MySQL, small visible pages by Java.
- **Question:** Why is the sorted order of locks important?

### Searching
- **Where:** `UserRepository.search`, `TransactionRepository.search`
- **How:** A search by key uses a B+ tree index: O(log n). A search with `LIKE '%text%'` must read all rows: O(n). For this size it is fine.
- **Question:** Why can `LIKE 'abc%'` use an index and `LIKE '%abc'` not?

### Aggregation
- **Where:** `AnalyticsRepository` in SQL, `LargeAmountRule` in Java
- **Why:** Sum, average and count. SQL does it for dashboards, so Java never loads all transactions.
- **Question:** When should the database aggregate, and when Java?

## Caches

There is no cache for balances. Settings and rules are read from MySQL for each payment. A cached balance could be old, and old balances create wrong payments.
