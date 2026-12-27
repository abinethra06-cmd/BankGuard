# Fraud rules

The engine uses fixed rules. It is not artificial intelligence and not machine learning. The same input always gives the same result, and every point has a reason.

## The twelve rules

Default values. An analyst can change points, threshold, time window and the on/off switch on the page *Fraud rules*.

| # | ID | Triggered when | Points |
|---|---|---|---|
| 1 | `LARGE_AMOUNT` | The amount is at least 3 times the customer's average | 30 |
| 2 | `RAPID_TRANSACTIONS` | At least 4 payments within 10 minutes | 25 |
| 3 | `FAILED_LOGINS` | At least 3 failed logins in the last 2 hours | 20 |
| 4 | `NEW_DEVICE` | The simulated device is known for less than 24 hours | 20 |
| 5 | `UNUSUAL_LOCATION` | The simulated place was used in less than 10 percent of earlier payments | 20 |
| 6 | `MULTIPLE_BENEFICIARIES` | Transfers to at least 3 different receivers within 60 minutes | 20 |
| 7 | `FREQUENCY_SPIKE` | At least 3 times more payments than on a normal day, and at least 5 | 15 |
| 8 | `UNUSUAL_TIME` | Between 00:00 and 05:00, and less than 10 percent of earlier payments were at night | 10 |
| 9 | `LIMIT_EVASION` | At least 2 amounts from 90 percent of the transaction limit within 24 hours | 25 |
| 10 | `NEW_BENEFICIARY` | ₹25,000 or more to a receiver who is not saved or was saved less than 24 hours ago | 20 |
| 11 | `RAPID_MOVEMENT` | At least 70 percent of a deposit (from ₹10,000) leaves within 2 hours | 25 |
| 12 | `SUSPICIOUS_BENEFICIARY` | The receiver appears in at least 2 fraud alerts of the last 90 days | 30 |

Good to know:

- Rules 1, 5 and 7 need at least five completed payments. Without history there is no "normal".
- The history covers 90 days, at most 2,000 transactions.
- Rule 11 also counts money that arrives from other customers as a deposit.
- Rule 12 ignores alerts that were false positives.
- Deposits are not scored, because they bring money in.
- A new customer always triggers rule 4 on the first day. 20 points alone stay in the category LOW.

## From points to a decision

```text
score = min(100, sum of the points of all triggered rules)
```

| Score | Category | Status |
|---|---|---|
| 0–29 | LOW | `APPROVED` |
| 30–59 | MEDIUM | `VERIFICATION_REQUIRED` |
| 60–79 | HIGH | `PENDING_REVIEW` and an alert |
| 80–100 | CRITICAL | `BLOCKED` and an alert |

The administrator can change the borders under *System settings*. Three wrong verification codes reject a MEDIUM payment and create an alert.

## Allowed status changes

```mermaid
stateDiagram-v2
  [*] --> APPROVED
  [*] --> VERIFICATION_REQUIRED
  [*] --> PENDING_REVIEW
  [*] --> BLOCKED
  [*] --> FAILED
  VERIFICATION_REQUIRED --> APPROVED: right code
  VERIFICATION_REQUIRED --> REJECTED: three wrong codes
  VERIFICATION_REQUIRED --> FAILED: balance or limit changed
  VERIFICATION_REQUIRED --> CANCELLED: by the customer
  PENDING_REVIEW --> APPROVED: analyst
  PENDING_REVIEW --> REJECTED: analyst
  PENDING_REVIEW --> FAILED: balance or limit changed
  PENDING_REVIEW --> CANCELLED: by the customer
```

All other states are final. `TransactionStatus.canBecome` checks this in Java, and the `UPDATE` statement checks the old status again.

## Investigation

`OPEN` → `ASSIGNED` → `UNDER_INVESTIGATION` → `CONFIRMED_FRAUD` or `FALSE_POSITIVE` → `RESOLVED`

- Only the assigned analyst can work on a case.
- A held payment must be approved or rejected before the case gets a result.
- Each step is saved in `investigation_records` and in the audit log.
- The customer gets a message with the result. After confirmed fraud, administrators are informed too.

## Fraud Simulation Lab

The lab uses the same engine, rules, weights and borders as real payments. The customer is invented: 60 payments of ₹1,500 to ₹2,900, one each day, mostly from Chennai.

| Scenario | Expected category with default values |
|---|---|
| Normal transaction | LOW, 0 points |
| Large suspicious transaction | MEDIUM |
| Rapid multiple transactions | MEDIUM |
| Unusual location | LOW, one rule |
| New device | LOW, one rule |
| Multiple failed logins | LOW, one rule |
| New beneficiary fraud | MEDIUM |
| Transaction limit evasion | MEDIUM |
| Rapid movement of deposited funds | MEDIUM |
| Combined critical-risk fraud | CRITICAL |

One warning sign alone often stays LOW on purpose. A person on holiday is not a thief. Several signs together matter. Change a value, for example location *and* device, and watch the score.

## Honest limits

- The weights were chosen by hand. Real banks tune them with large amounts of data.
- A patient thief who stays below all thresholds is not found.
- "Loss prevented" on the dashboard is a simulated estimate: the sum of blocked or rejected payments whose case was confirmed as fraud.
