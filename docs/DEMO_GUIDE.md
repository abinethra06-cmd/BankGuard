# Demo guide

About ten minutes. Start with fresh data: `.\scripts\reset-demo.ps1`, then `.\scripts\run.ps1`.

## 1. A normal payment (customer, 2 minutes)

1. Click **Customer** on the login page.
2. Dashboard: "Every number comes from MySQL." Point at the two waiting transactions.
3. **Transfer money** → choose a saved beneficiary → amount `500` → PIN `2580` → *Check and send*.
4. Show the receipt with the reference and the status *Approved*.

## 2. A payment that needs a code (2 minutes)

1. Amount `9000`, same beneficiary, PIN `2580`.
2. Status *Verification required*: "The amount is far above her average, so rule 1 gives 30 points."
3. **Enter code** → type a wrong code first → then the right one.
4. Say: "The code is simulated. Only its hash is in the database."

## 3. A suspicious payment (1 minute)

1. Amount `30000`, device *Unknown device*, location *Dubai*, PIN `2580`.
2. Status *Pending review*: large amount 30, new device 20 and unusual place 20 make 70 points.
3. Show that the balance did not change.

## 4. Investigation (analyst, 3 minutes)

1. Log out, click **Fraud analyst**.
2. **Investigation queue**: the highest score is at the top.
3. Open the new case (₹30,000) → *Take this case* → *Start investigation*.
4. Explain the risk scale: each block is one rule, the dotted lines are the borders.
5. Compare with *Normal behaviour of the customer*. Write a note.
6. *Reject transaction* → *Confirm fraud* → *Close the case*.

## 5. Fraud Simulation Lab (2 minutes)

1. **Simulation lab** → *Combined critical-risk fraud* → *Compare with a normal payment*.
2. Change one value, for example the time to `14:30`, and run again.
3. Say: "This uses the same engine, but it cannot touch a balance."

## 6. Administrator (1 minute)

1. Log in as **Administrator** → *Account approvals* → approve an application.
2. **Audit log**: show the entries of the last minutes.
3. **Reports** → *Monthly transaction report* → *Save as PDF*.

## Good questions to invite

- "What happens if the power fails in the middle of a transfer?"
- "What if I click twice?"
- "Why does a customer not see the points?"

The answers are in [INTERVIEW_GUIDE.md](INTERVIEW_GUIDE.md).

## If something goes wrong

- Reset the data and start again. It takes about one minute.
- The rules look at the last 10 minutes to 24 hours. After many test payments, more rules are triggered than in this script. Reset the data before the real presentation.
- Take screenshots before the presentation as a backup.
