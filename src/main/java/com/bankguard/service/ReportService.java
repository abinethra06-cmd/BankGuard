package com.bankguard.service;

import com.bankguard.dto.AdminDashboard;
import com.bankguard.dto.AlertFilter;
import com.bankguard.dto.RulePerformance;
import com.bankguard.dto.RuleResult;
import com.bankguard.dto.TransactionFilter;
import com.bankguard.exception.InvalidAccountException;
import com.bankguard.exception.ValidationException;
import com.bankguard.model.Account;
import com.bankguard.model.AlertStatus;
import com.bankguard.model.FraudAlert;
import com.bankguard.model.InvestigationRecord;
import com.bankguard.model.LedgerEntry;
import com.bankguard.model.RiskCategory;
import com.bankguard.model.Role;
import com.bankguard.model.Transaction;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import com.bankguard.report.ReportData;
import com.bankguard.report.ReportType;
import com.bankguard.security.Masking;
import com.bankguard.security.Session;
import com.bankguard.util.Dates;
import com.bankguard.util.Money;
import com.bankguard.util.Text;
import com.bankguard.validation.Validator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** Collects the content of each report. Checks the role and, for customers, the owner of the account. */
public final class ReportService {
    private static final int MAX_ROWS = 5000;
    private final ServiceContext x;
    private final InvestigationService investigations;
    private final AnalyticsService analytics;

    public ReportService(ServiceContext x, InvestigationService investigations, AnalyticsService analytics) {
        this.x = x;
        this.investigations = investigations;
        this.analytics = analytics;
    }

    /** @param accountNumber only for reports about one account */
    public ReportData create(Session s, ReportType type, String accountNumber, LocalDate from, LocalDate to) {
        x.sessions().require(s, type.roles());
        if (from == null || to == null || from.isAfter(to)) throw new ValidationException("Choose a start date that is not after the end date.");
        ReportData d = switch (type) {
            case STATEMENT -> statement(s, accountNumber, from, to);
            case ACCOUNT_ACTIVITY -> activity(s, accountNumber, from, to);
            case DAILY -> transactions(s, type, from, from);
            case MONTHLY -> transactions(s, type, from.withDayOfMonth(1), YearMonth.from(from).atEndOfMonth());
            case SUSPICIOUS -> suspicious(s, from, to);
            case INVESTIGATION -> investigation(s, from, to);
            case RULE_PERFORMANCE -> rules(s, from, to);
            case ADMIN_SUMMARY -> summary(s);
        };
        x.db().inTransaction(c -> { x.system().audit(c, s, "REPORT_CREATED", "REPORT", type.name(), true, d.rows().size() + " rows", x.now()); return null; });
        return d;
    }

    /** Receipt of one transaction. The details call checks who may see it. */
    public ReportData receipt(Session s, TransactionService transactions, long transactionId) {
        Transaction t = transactions.details(s, transactionId).transaction();
        List<List<String>> rows = new ArrayList<>(List.of(List.of("Transaction ID", "" + t.id()), List.of("Reference", t.reference()), List.of("Type", Text.label(t.type())), List.of("Amount", Money.format(t.amount())),
                List.of("Status", Text.label(t.status())), List.of("Created", Dates.format(t.createdAt())), List.of("Completed", Dates.format(t.completedAt()))));
        if (t.senderNumber() != null) rows.add(List.of("From", t.senderName() + ", " + Masking.account(t.senderNumber())));
        if (t.receiverNumber() != null) rows.add(List.of("To", t.receiverName() + ", " + Masking.account(t.receiverNumber())));
        if (t.description() != null) rows.add(List.of("Description", t.description()));
        if (t.failureReason() != null) rows.add(List.of("Reason", t.failureReason()));
        return new ReportData("Transaction receipt", s.name(), x.now(), List.of(), List.of(), List.of(ReportData.Column.text("Field", 1), ReportData.Column.text("Value", 3)), rows,
                t.status() == TransactionStatus.APPROVED ? "This simulated transaction was completed." : "No money was moved for this transaction.");
    }

    private Account account(Session s, String number) {
        if (number == null || number.isBlank()) throw new ValidationException("Choose an account.");
        String n = Validator.accountNumber(number);
        Account a = x.db().read(c -> x.accounts().findByNumber(c, n)).orElseThrow(() -> new InvalidAccountException("No BankGuard account has this number."));
        if (s.role() == Role.CUSTOMER) x.sessions().requireOwner(s, a.customerId());
        return a;
    }

    private static String period(LocalDate from, LocalDate to) { return from.equals(to) ? Dates.format(from) : Dates.format(from) + " to " + Dates.format(to); }
    private static String[] pair(String a, String b) { return new String[]{a, b}; }
    private static String limited(int rows) { return rows >= MAX_ROWS ? "The table shows the first " + MAX_ROWS + " entries. Choose a shorter period to see all." : null; }

    private ReportData statement(Session s, String number, LocalDate from, LocalDate to) {
        Account a = account(s, number);
        Instant start = Dates.startOfDay(from);
        Instant end = Dates.startOfDay(to.plusDays(1));
        List<LedgerEntry> ledger = x.db().read(c -> x.accounts().ledger(c, a.id(), start, end, MAX_ROWS));
        BigDecimal opening = x.db().read(c -> x.accounts().balanceBefore(c, a.id(), start));
        BigDecimal closing = x.db().read(c -> x.accounts().balanceBefore(c, a.id(), end));
        List<List<String>> rows = ledger.stream().map(l -> List.of(Dates.format(l.createdAt()), l.reference(),
                Text.label(l.type()) + (l.counterparty() == null ? "" : l.entryType().equals("DEBIT") ? " to " + l.counterparty() : " from " + l.counterparty()) + (l.description() == null ? "" : ", " + l.description()),
                l.entryType().equals("DEBIT") ? Money.format(l.amount()) : "", l.entryType().equals("CREDIT") ? Money.format(l.amount()) : "", Money.format(l.balanceAfter()))).toList();
        return new ReportData(ReportType.STATEMENT.title(), s.name(), x.now(),
                List.of(pair("Account holder", a.ownerName()), pair("Account", Masking.account(a.number()) + ", " + Text.label(a.type())), pair("Period", period(from, to))),
                List.of(pair("Opening balance", Money.format(opening)), pair("Money in", Money.format(sum(ledger, "CREDIT"))), pair("Money out", Money.format(sum(ledger, "DEBIT"))), pair("Closing balance", Money.format(closing))),
                List.of(ReportData.Column.text("Date", 2.7), ReportData.Column.text("Reference", 2.4), ReportData.Column.text("Details", 3.1), ReportData.Column.number("Debit", 1.7), ReportData.Column.number("Credit", 1.8), ReportData.Column.number("Balance", 1.8)), rows, limited(rows.size()));
    }

    private static BigDecimal sum(List<LedgerEntry> ledger, String type) {
        return ledger.stream().filter(l -> l.entryType().equals(type)).map(LedgerEntry::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** All attempts of one account, also failed and blocked ones that never reached the ledger. */
    private ReportData activity(Session s, String number, LocalDate from, LocalDate to) {
        Account a = account(s, number);
        TransactionFilter f = new TransactionFilter(null, null, null, null, from, to, null, null, TransactionFilter.Sort.OLDEST);
        List<Transaction> list = x.db().read(c -> x.transactions().search(c, a.customerId(), a.id(), f, 0, MAX_ROWS)).rows();
        List<List<String>> rows = list.stream().map(t -> List.of(Dates.format(t.createdAt()), t.reference(), Text.label(t.type()), side(t, a), Money.format(t.amount()), Text.label(t.status()))).toList();
        return new ReportData(ReportType.ACCOUNT_ACTIVITY.title(), s.name(), x.now(),
                List.of(pair("Account holder", a.ownerName()), pair("Account", Masking.account(a.number()) + ", " + Text.label(a.type()) + ", " + Text.label(a.status())), pair("Period", period(from, to))),
                List.of(pair("All attempts", "" + list.size()), pair("Approved", "" + count(list, TransactionStatus.APPROVED)), pair("Failed", "" + count(list, TransactionStatus.FAILED)), pair("Blocked or rejected", "" + (count(list, TransactionStatus.BLOCKED) + count(list, TransactionStatus.REJECTED)))),
                List.of(ReportData.Column.text("Date", 2.7), ReportData.Column.text("Reference", 2.4), ReportData.Column.text("Type", 1.4), ReportData.Column.text("Other side", 2.2), ReportData.Column.number("Amount", 1.7), ReportData.Column.text("Status", 2.1)), rows, limited(rows.size()));
    }

    private static String side(Transaction t, Account own) {
        if (t.type() != TransactionType.TRANSFER) return "–";
        return t.senderId() == own.id() ? "to " + Text.orDash(t.receiverName()) : "from " + Text.orDash(t.senderName());
    }

    private static long count(List<Transaction> list, TransactionStatus status) { return list.stream().filter(t -> t.status() == status).count(); }

    private ReportData transactions(Session s, ReportType type, LocalDate from, LocalDate to) {
        TransactionFilter f = new TransactionFilter(null, null, null, null, from, to, null, null, TransactionFilter.Sort.OLDEST);
        List<Transaction> list = x.db().read(c -> x.transactions().search(c, null, null, f, 0, MAX_ROWS)).rows();
        BigDecimal value = list.stream().filter(t -> t.status() == TransactionStatus.APPROVED).map(Transaction::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<List<String>> rows = list.stream().map(t -> List.of(Dates.format(t.createdAt()), t.reference(), Text.label(t.type()), t.senderNumber() == null ? "–" : t.senderName() + ", " + Masking.account(t.senderNumber()),
                t.receiverNumber() == null ? "–" : t.receiverName() + ", " + Masking.account(t.receiverNumber()), Money.format(t.amount()), t.riskScore() == null ? "–" : "" + t.riskScore(), Text.label(t.status()))).toList();
        return new ReportData(type.title(), s.name(), x.now(), List.<String[]>of(pair("Period", period(from, to))),
                List.of(pair("Transactions", "" + list.size()), pair("Approved value", Money.format(value)), pair("Failed", "" + count(list, TransactionStatus.FAILED)), pair("Blocked", "" + count(list, TransactionStatus.BLOCKED))),
                List.of(ReportData.Column.text("Date", 1.8), ReportData.Column.text("Reference", 1.7), ReportData.Column.text("Type", 1.1), ReportData.Column.text("Sender", 2.3), ReportData.Column.text("Receiver", 2.3), ReportData.Column.number("Amount", 1.5), ReportData.Column.number("Risk", 0.6), ReportData.Column.text("Status", 1.5)), rows, limited(rows.size()));
    }

    private static AlertFilter between(LocalDate from, LocalDate to) { return new AlertFilter(null, null, null, from, to); }

    private ReportData suspicious(Session s, LocalDate from, LocalDate to) {
        List<FraudAlert> list = x.db().read(c -> x.fraud().alerts(c, null, between(from, to), false, MAX_ROWS));
        List<List<String>> rows = x.db().read(c -> {
            List<List<String>> out = new ArrayList<>();
            for (FraudAlert a : list) {
                String names = x.transactions().rules(c, a.transactionId()).stream().filter(RuleResult::triggered).map(r -> r.ruleName() + " +" + r.contribution()).collect(Collectors.joining(", "));
                out.add(List.of(Dates.format(a.createdAt()), a.reference(), a.customerName(), Money.format(a.amount()), a.riskScore() + " " + Text.label(a.category()), names.isEmpty() ? "Customer report" : names, Text.label(a.transactionStatus())));
            }
            return out;
        });
        return new ReportData(ReportType.SUSPICIOUS.title(), s.name(), x.now(), List.<String[]>of(pair("Period", period(from, to))),
                List.of(pair("Alerts", "" + list.size()), pair("Critical", "" + list.stream().filter(a -> a.category() == RiskCategory.CRITICAL).count()), pair("High", "" + list.stream().filter(a -> a.category() == RiskCategory.HIGH).count()),
                        pair("Total amount", Money.format(list.stream().map(FraudAlert::amount).reduce(BigDecimal.ZERO, BigDecimal::add)))),
                List.of(ReportData.Column.text("Date", 1.7), ReportData.Column.text("Reference", 1.6), ReportData.Column.text("Customer", 1.6), ReportData.Column.number("Amount", 1.4), ReportData.Column.text("Risk", 1.1), ReportData.Column.text("Triggered rules", 3.8), ReportData.Column.text("Transaction", 1.4)), rows,
                "A suspicious transaction is not proof of fraud. The score comes from fixed rules.");
    }

    private ReportData investigation(Session s, LocalDate from, LocalDate to) {
        List<FraudAlert> list = x.db().read(c -> x.fraud().alerts(c, null, between(from, to), false, MAX_ROWS));
        List<List<String>> rows = x.db().read(c -> {
            List<List<String>> out = new ArrayList<>();
            for (FraudAlert a : list) {
                String notes = x.fraud().steps(c, a.id()).stream().filter(i -> i.note() != null).map(InvestigationRecord::note).collect(Collectors.joining(" / "));
                out.add(List.of(a.reference(), a.customerName(), "" + a.riskScore(), Text.label(a.status()), Text.label(a.outcome()), Text.orDash(a.analystName()), Text.cut(Text.orDash(notes), 260)));
            }
            return out;
        });
        long confirmed = list.stream().filter(a -> a.outcome() == AlertStatus.CONFIRMED_FRAUD).count();
        long falsePositive = list.stream().filter(a -> a.outcome() == AlertStatus.FALSE_POSITIVE).count();
        return new ReportData(ReportType.INVESTIGATION.title(), s.name(), x.now(), List.<String[]>of(pair("Period of the alerts", period(from, to))),
                List.of(pair("Cases", "" + list.size()), pair("Still open", "" + list.stream().filter(a -> a.status().isActive()).count()), pair("Confirmed fraud", "" + confirmed), pair("False positives", "" + falsePositive)),
                List.of(ReportData.Column.text("Reference", 1.7), ReportData.Column.text("Customer", 1.6), ReportData.Column.number("Risk", 0.6), ReportData.Column.text("Status", 1.5), ReportData.Column.text("Outcome", 1.3), ReportData.Column.text("Analyst", 1.4), ReportData.Column.text("Notes", 4)), rows, limited(rows.size()));
    }

    private ReportData rules(Session s, LocalDate from, LocalDate to) {
        List<RulePerformance> list = investigations.performance(s, from, to);
        List<List<String>> rows = list.stream().map(r -> {
            long decided = r.confirmed() + r.falsePositives();
            return List.of(r.name(), "" + r.evaluated(), "" + r.triggered(), percent(r.triggered(), r.evaluated()), "" + r.confirmed(), "" + r.falsePositives(), percent(r.confirmed(), decided));
        }).toList();
        return new ReportData(ReportType.RULE_PERFORMANCE.title(), s.name(), x.now(), List.<String[]>of(pair("Period", period(from, to))),
                List.of(pair("Rules", "" + list.size()), pair("Checked transactions", "" + list.stream().mapToLong(RulePerformance::evaluated).max().orElse(0)), pair("Rule hits", "" + list.stream().mapToLong(RulePerformance::triggered).sum())),
                List.of(ReportData.Column.text("Rule", 3), ReportData.Column.number("Checked", 1), ReportData.Column.number("Triggered", 1), ReportData.Column.number("Hit rate", 1), ReportData.Column.number("Confirmed fraud", 1.4), ReportData.Column.number("False positives", 1.3), ReportData.Column.number("Precision", 1.1)), rows,
                "Precision is the share of confirmed fraud among all finished cases in which the rule was triggered.");
    }

    private static String percent(long part, long all) { return all == 0 ? "–" : BigDecimal.valueOf(part * 100).divide(BigDecimal.valueOf(all), 1, RoundingMode.HALF_UP) + " %"; }

    private ReportData summary(Session s) {
        AdminDashboard d = analytics.admin(s);
        List<List<String>> rows = new ArrayList<>();
        d.accountStatus().forEach(v -> rows.add(List.of("Accounts by status", Text.label(v.name()), v.value().toPlainString())));
        d.volume().forEach(v -> rows.add(List.of("Approved value by month", v.name(), Money.format(v.value()))));
        d.registrations().forEach(v -> rows.add(List.of("New customers by month", v.name(), v.value().toPlainString())));
        d.depositsWithdrawals().forEach(v -> rows.add(List.of("Deposits / withdrawals by month", v.month().toString(), Money.format(v.first()) + " / " + Money.format(v.second()))));
        return new ReportData(ReportType.ADMIN_SUMMARY.title(), s.name(), x.now(), List.<String[]>of(pair("Scope", "The whole bank, months of the last half year")),
                List.of(pair("Customers", "" + d.customers()), pair("Accounts", "" + d.accounts()), pair("Active accounts", "" + d.activeAccounts()), pair("Frozen accounts", "" + d.frozenAccounts()),
                        pair("Transactions", "" + d.transactions()), pair("Approved value", Money.format(d.value())), pair("Failed", "" + d.failed()), pair("Waiting", "" + d.pending())),
                List.of(ReportData.Column.text("Topic", 3), ReportData.Column.text("Item", 2), ReportData.Column.number("Value", 3)), rows, null);
    }
}
