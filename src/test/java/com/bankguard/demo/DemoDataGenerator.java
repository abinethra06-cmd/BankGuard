package com.bankguard.demo;

import com.bankguard.TestClock;
import com.bankguard.config.AppConfig;
import com.bankguard.config.AppContext;
import com.bankguard.config.Database;
import com.bankguard.config.DemoMode;
import com.bankguard.dto.AlertFilter;
import com.bankguard.dto.RegistrationRequest;
import com.bankguard.dto.TransactionRequest;
import com.bankguard.exception.BankGuardException;
import com.bankguard.model.Account;
import com.bankguard.model.AccountStatus;
import com.bankguard.model.AccountType;
import com.bankguard.model.Customer;
import com.bankguard.model.FraudAlert;
import com.bankguard.model.Notification;
import com.bankguard.model.Role;
import com.bankguard.model.Transaction;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import com.bankguard.model.User;
import com.bankguard.repository.AccountRepository;
import com.bankguard.repository.Sql;
import com.bankguard.repository.UserRepository;
import com.bankguard.security.PasswordHasher;
import com.bankguard.security.Session;
import com.bankguard.simulation.Scenario;
import com.bankguard.util.Dates;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Creates database/seed.sql. This is a tool for developers. Normal users only load the finished file.
 * It plays half a year of invented banking through the real services with a movable clock, so all balances, ledger lines and
 * fraud scores come from the same code as in the application. It works only in the test database.
 * The random numbers only choose the everyday amounts and dates of the invented customers. The fraud results are calculated.
 */
public final class DemoDataGenerator {
    private static final LocalDate END = LocalDate.of(2026, 12, 27);
    private static final int DAYS = 175;
    private static final String[] PEOPLE = {"Priya Raman|Chennai", "Arjun Mehta|Mumbai", "Kavya Nair|Kochi", "Rohan Desai|Pune", "Sneha Iyer|Chennai", "Vikram Rao|Hyderabad", "Ananya Gupta|Delhi", "Karthik Subramani|Coimbatore",
            "Meera Joshi|Pune", "Aditya Kulkarni|Pune", "Divya Pillai|Kochi", "Sanjay Verma|Delhi", "Lakshmi Narayan|Chennai", "Rahul Bose|Kolkata", "Nisha Agarwal|Delhi", "Suresh Babu|Bengaluru", "Pooja Shetty|Bengaluru",
            "Manoj Tiwari|Delhi", "Deepa Krishnan|Coimbatore", "Imran Sheikh|Mumbai", "Fathima Beevi|Kochi", "George Thomas|Kochi", "Harini Venkat|Chennai", "Nikhil Jain|Mumbai", "Ritu Malhotra|Delhi", "Ganesh Murthy|Bengaluru",
            "Swathi Reddy|Hyderabad", "Tarun Chawla|Delhi", "Usha Menon|Kochi", "Yusuf Khan|Hyderabad", "Bhavna Patel|Mumbai", "Dinesh Kumar|Coimbatore", "Leena Dsouza|Mumbai", "Mohan Das|Kolkata"};
    private static final String[] PAYMENTS = {"House rent", "Groceries", "School fees", "Electricity bill", "Shared dinner", "Family support", "Course fee", "Travel share", "Insurance", "Gift"};
    private static final String[] TABLES = {"users", "customers", "accounts", "devices", "beneficiaries", "transactions", "ledger_entries", "fraud_rule_results", "fraud_alerts", "investigation_records", "login_attempts",
            "audit_logs", "notifications", "customer_complaints", "account_unlock_requests", "simulation_records"};

    /** One invented customer. */
    private static final class Person {
        String name;
        String email;
        String city;
        int salary;
        int usual;
        long userId;
        long customerId;
        LocalDate joined;
        List<Account> accounts = List.of();
        final List<Person> friends = new ArrayList<>();
        boolean active = true;
    }

    private final TestClock clock = new TestClock(at(END.minusDays(DAYS), 9, 0));
    private final Random random = new Random(20261227);
    private final Database db;
    private final AppContext app;
    private final PasswordHasher hasher = new PasswordHasher();
    private final List<Person> people = new ArrayList<>();
    private User admin;
    private User analyst;
    private User secondAnalyst;

    private DemoDataGenerator(Database db) {
        this.db = db;
        this.app = new AppContext(db, clock, hasher);
    }

    public static void main(String[] args) throws Exception {
        AppConfig config = AppConfig.load();
        String name = config.get("DB_TEST_NAME").orElse("bankguard_test");
        if (!name.contains("test")) throw new IllegalStateException("The generator works only in the test database.");
        try (Database db = new Database(config.jdbcUrl("DB_TEST_NAME"), config.require("DB_USER"), config.require("DB_PASSWORD"))) {
            DemoDataGenerator g = new DemoDataGenerator(db);
            g.clear();
            g.play();
            Files.writeString(Path.of(args[0]), g.dump());
            g.clear();
            g.app.close();
        }
    }

    private void clear() {
        db.inTransaction(c -> {
            for (int i = TABLES.length - 1; i >= 0; i--) {
                if (TABLES[i].equals("transactions")) Sql.update(c, "DELETE FROM verification_challenges");
                Sql.update(c, "DELETE FROM " + TABLES[i]);
                Sql.update(c, "ALTER TABLE " + TABLES[i] + " AUTO_INCREMENT = 1");
            }
            return null;
        });
    }

    private static Instant at(LocalDate day, int hour, int minute) { return day.atTime(hour, minute).atZone(AppConfig.ZONE).toInstant(); }
    private void minutes(long m) { clock.advance(Duration.ofMinutes(m).plusSeconds(random.nextInt(50))); }

    private Session session(User u) {
        app.sessions().setTimeout(Duration.ofDays(4000));
        return app.sessions().open(u, null, "Office desktop");
    }

    private Session session(Person p) {
        app.sessions().setTimeout(Duration.ofDays(4000));
        User u = db.read(c -> new UserRepository().findById(c, p.userId)).orElseThrow();
        return app.sessions().open(u, p.customerId, "Personal laptop");
    }

    private void reload(Person p) { p.accounts = db.read(c -> new AccountRepository().ofCustomer(c, p.customerId)); }

    // ---- the story

    private void play() {
        admin = staff(Role.ADMIN, "Asha Menon", DemoMode.ADMIN.email());
        analyst = staff(Role.ANALYST, "Vivek Shah", DemoMode.ANALYST.email());
        secondAnalyst = staff(Role.ANALYST, "Neha Kapoor", "analyst2@bankguard.demo");
        for (int day = DAYS; day >= 1; day--) {
            LocalDate date = END.minusDays(day);
            clock.set(at(date, 9, random.nextInt(50)));
            newcomers(DAYS - day);
            missingFriends();
            for (Person p : people) if (p.active) everyday(p, date, day);
            incidents(day, date);
        }
        List<String> overview = db.read(c -> Sql.list(c, r -> r.getString(1) + ": " + r.getLong(2), "SELECT CONCAT('status ', status), COUNT(*) FROM transactions GROUP BY 1 UNION ALL SELECT CONCAT('risk ', risk_category), COUNT(*) FROM transactions GROUP BY 1 "
                + "UNION ALL SELECT CONCAT('alert ', status, ' ', COALESCE(outcome, '')), COUNT(*) FROM fraud_alerts GROUP BY 1 UNION ALL SELECT CONCAT('account ', status), COUNT(*) FROM accounts GROUP BY 1"));
        overview.forEach(System.out::println);
        if (db.read(c -> new AccountRepository().unbalancedAccounts(c)) != 0) throw new IllegalStateException("Ledger and balances differ.");
    }

    private User staff(Role role, String name, String email) {
        return db.inTransaction(c -> {
            UserRepository users = new UserRepository();
            return users.findById(c, users.insertUser(c, role, name, email, hasher.hash(DemoMode.PASSWORD.toCharArray()), clock.instant())).orElseThrow();
        });
    }

    /** The first 20 customers join in the first two weeks, the others later. */
    private void newcomers(int dayNumber) {
        while (people.size() < PEOPLE.length && dayNumber >= (people.size() < 20 ? people.size() / 2 : 12 + (people.size() - 20) * 10)) {
            int i = people.size();
            String[] parts = PEOPLE[i].split("\\|");
            Person p = new Person();
            p.name = parts[0];
            p.city = parts[1];
            p.email = i == 0 ? DemoMode.CUSTOMER.email() : parts[0].toLowerCase().replace(" ", ".") + "@bankguard.demo";
            p.salary = 28000 + random.nextInt(12) * 5000;
            p.usual = 500 + random.nextInt(6) * 250;
            p.joined = Dates.date(clock.instant());
            Customer q = app.auth().register(new RegistrationRequest(p.name, p.email, String.valueOf(9000000000L + 1234567L * (i + 1)), LocalDate.of(1975 + random.nextInt(28), 1 + random.nextInt(12), 1 + random.nextInt(28)),
                    (10 + random.nextInt(190)) + " " + new String[]{"Lake Road", "Gandhi Street", "Temple Road", "Park Avenue", "Station Road"}[random.nextInt(5)], p.city, i % 7 == 3 ? AccountType.CURRENT : AccountType.SAVINGS,
                    DemoMode.PASSWORD.toCharArray(), DemoMode.PASSWORD.toCharArray(), DemoMode.PIN.toCharArray()));
            p.customerId = q.id();
            p.userId = q.userId();
            people.add(p);
            reload(p);
            minutes(12);
            if (i == PEOPLE.length - 1 || i == PEOPLE.length - 2) { p.active = false; continue; }   // still waiting for approval
            if (i == PEOPLE.length - 3) {
                app.accounts().changeStatus(session(admin), p.accounts.getFirst().id(), AccountStatus.REJECTED, "The documents could not be verified");
                p.active = false;
                continue;
            }
            app.accounts().changeStatus(session(admin), p.accounts.getFirst().id(), AccountStatus.ACTIVE, null);
            minutes(5);
            pay(p, TransactionType.DEPOSIT, 0, null, 20000 + random.nextInt(20) * 1000, "First deposit", p.city, "Personal laptop");
            for (int k = 0; k < 3 && people.size() > 4; k++) {
                Person f = people.get((i * 7 + k * 3 + 1) % (people.size() - 1));
                if (f != p && f.active && !p.friends.contains(f)) befriend(p, f);
            }
            if (i % 3 == 0) {
                minutes(20);
                app.accounts().openAccount(session(p), i % 2 == 0 ? AccountType.CURRENT : AccountType.SAVINGS);
                reload(p);
                app.accounts().changeStatus(session(admin), p.accounts.get(1).id(), AccountStatus.ACTIVE, null);
                minutes(5);
                pay(p, TransactionType.DEPOSIT, 1, null, 9000 + random.nextInt(9) * 1000, "Opening deposit", p.city, "Personal laptop");
            }
        }
    }

    /** The very first customers had nobody to pay yet. */
    private void missingFriends() {
        if (people.size() < 9) return;
        for (int i = 0; i < 9; i++) {
            Person p = people.get(i);
            if (p.friends.isEmpty()) for (int k = 1; k <= 3; k++) befriend(p, people.get((i + k) % 9));
        }
    }

    private void befriend(Person p, Person f) {
        minutes(3);
        app.accounts().addBeneficiary(session(p), f.accounts.getFirst().number(), f.name.split(" ")[0]);
        p.friends.add(f);
    }

    private void everyday(Person p, LocalDate date, int daysLeft) {
        if (date.getDayOfMonth() == 1 && date.isAfter(p.joined)) {
            clock.set(at(date, 10, random.nextInt(55)));
            pay(p, TransactionType.DEPOSIT, 0, null, p.salary, "Salary", p.city, "Personal laptop");
        }
        boolean demo = people.indexOf(p) == 0;
        if (random.nextInt(100) >= (demo ? 26 : 12)) return;
        clock.set(at(date, 11 + random.nextInt(9), random.nextInt(59)));
        int amount = p.usual * (60 + random.nextInt(90)) / 100 / 10 * 10;
        if (demo && random.nextInt(3) == 0) app.auth().login(p.email, DemoMode.PASSWORD.toCharArray(), "Personal laptop");
        if (random.nextInt(4) == 0 || p.friends.isEmpty()) pay(p, TransactionType.WITHDRAWAL, 0, null, amount / 100 * 100 + 100, "Cash", p.city, "Personal laptop");
        else pay(p, TransactionType.TRANSFER, 0, p.friends.get(random.nextInt(p.friends.size())), amount, PAYMENTS[random.nextInt(PAYMENTS.length)], p.city, "Personal laptop");
    }

    private Transaction pay(Person p, TransactionType type, int account, Person to, int amount, String text, String location, String device) {
        String receiver = to == null ? null : to.accounts.getFirst().number();
        try {
            return app.transactions().submit(session(p), new TransactionRequest(type, p.accounts.get(account).id(), receiver, new BigDecimal(amount), DemoMode.PIN.toCharArray(), text, device, location, UUID.randomUUID().toString())).transaction();
        } catch (BankGuardException e) {
            return null;   // recorded as FAILED by the service
        }
    }

    // ---- unusual events

    private Person person(String firstName) { return people.stream().filter(p -> p.name.startsWith(firstName)).findFirst().orElseThrow(); }

    private void wrongPasswords(Person p, int times) {
        for (int i = 0; i < times; i++) {
            minutes(1);
            try { app.auth().login(p.email, "Guess@000".toCharArray(), "Unknown device"); } catch (BankGuardException expected) { continue; }
            throw new IllegalStateException("A wrong password was accepted.");
        }
    }

    private void confirm(Person p, Transaction t) {
        if (t == null || t.status() != TransactionStatus.VERIFICATION_REQUIRED) return;
        minutes(1);
        app.transactions().confirm(session(p), t.id(), app.transactions().issueCode(session(p), t.id()));
    }

    /** @param approve null if the transaction does not wait for a decision */
    private void investigate(Transaction t, User who, Boolean approve, boolean fraud, String note, boolean close) {
        Session s = session(who);
        minutes(35);
        FraudAlert a = app.investigations().alerts(s, AlertFilter.none()).stream().filter(x -> x.transactionId() == t.id()).findFirst().orElseThrow(() -> new IllegalStateException("No alert for " + t));
        app.investigations().take(s, a.id());
        minutes(8);
        app.investigations().start(s, a.id());
        minutes(15);
        app.investigations().addNote(s, a.id(), "Compared the payment with the last three months and called the customer.");
        minutes(10);
        if (t.status() == TransactionStatus.PENDING_REVIEW && approve != null) app.transactions().decide(s, t.id(), approve, approve ? "The customer confirmed the payment by phone." : "The customer did not order this payment.");
        app.investigations().conclude(s, a.id(), fraud, note);
        minutes(5);
        if (close) app.investigations().resolve(s, a.id(), "Case documented.");
    }

    /** A stolen login: wrong passwords, new device, foreign place, high amount, unknown receiver. */
    private Transaction takeover(Person victim, Person mule, int amount, String place) {
        wrongPasswords(victim, 4);
        minutes(3);
        return pay(victim, TransactionType.TRANSFER, 0, mule, amount, "Urgent", place, "Unknown device");
    }

    private void incidents(int daysLeft, LocalDate date) {
        clock.set(at(date, 20, 40));
        Person mule = people.size() > 19 ? person("Imran") : null;
        switch (daysLeft) {
            case 128 -> investigate(takeover(person("Sneha"), mule, 27000, "Dubai"), analyst, false, true, "Login was stolen by a phishing message.", true);
            case 117 -> { Person p = person("Rohan"); Transaction t = pay(p, TransactionType.TRANSFER, 0, p.friends.getFirst(), 9500, "Laptop share", p.city, "New phone"); confirm(p, t); }
            case 109 -> investigate(takeover(person("Vikram"), mule, 26000, "Singapore"), secondAnalyst, false, true, "Same receiver as in an earlier case.", true);
            case 98 -> {
                Person p = person("Meera");
                Transaction t = pay(p, TransactionType.TRANSFER, 0, person("Pooja"), 25500, "Used scooter", p.city, "New phone");
                investigate(t, analyst, true, false, "The customer bought a scooter on a trip and used a new phone.", true);
            }
            case 90 -> {   // four quick payments to different people
                Person p = person("Aditya");
                for (Person f : List.of(person("Sanjay"), person("Rahul"), person("Nisha"), person("Suresh"), person("Manoj"))) { minutes(1); confirm(p, pay(p, TransactionType.TRANSFER, 0, f, 900, "Trip refund", p.city, "Personal laptop")); }
            }
            case 82 -> investigate(takeover(person("Lakshmi"), mule, 31000, "Dubai"), analyst, null, true, "Blocked in time. The customer has a new password.", true);
            case 74 -> { Person p = person("Kavya"); pay(p, TransactionType.WITHDRAWAL, 0, null, 95000, "Cash", p.city, "Personal laptop"); pay(p, TransactionType.TRANSFER, 0, p.friends.getFirst(), 150000, "Car", p.city, "Personal laptop"); }
            case 66 -> {   // large deposit that leaves at once
                Person p = person("Yusuf");
                pay(p, TransactionType.DEPOSIT, 0, null, 60000, "Cash deposit", p.city, "Personal laptop");
                minutes(25);
                Transaction t = pay(p, TransactionType.TRANSFER, 0, mule, 48000, "Transfer", p.city, "Personal laptop");
                investigate(t, secondAnalyst, false, true, "Typical money mule pattern.", true);
            }
            case 61 -> app.accounts().changeStatus(session(admin), mule.accounts.getFirst().id(), AccountStatus.FROZEN, "Receiver of several fraudulent transfers");
            case 57 -> {   // near the limit
                Person p = person("Nikhil");
                pay(p, TransactionType.DEPOSIT, 0, null, 400000, "Sale of a plot", p.city, "Personal laptop");
                minutes(200);
                Transaction t = null;
                for (int i = 0; i < 2; i++) { minutes(30); t = pay(p, TransactionType.TRANSFER, 0, p.friends.getFirst(), 96000 + i * 1000, "Part " + (i + 1), p.city, "Personal laptop"); confirm(p, t); }
                if (t != null && t.status() == TransactionStatus.PENDING_REVIEW) investigate(t, analyst, true, false, "Payment for building work, invoice seen.", true);
            }
            case 49 -> { Person p = person("Deepa"); clock.set(at(date, 2, 20)); confirm(p, pay(p, TransactionType.TRANSFER, 0, p.friends.getFirst(), 6500, "Hospital", p.city, "Personal laptop")); }
            case 43 -> investigate(takeover(person("Ritu"), person("Tarun"), 29500, "Dubai"), analyst, null, false, "The customer was on holiday in Dubai and mistyped the password.", true);
            case 36 -> {
                Person p = person("Divya");
                Transaction t = pay(p, TransactionType.TRANSFER, 0, p.friends.getFirst(), 700, "Lunch", p.city, "Personal laptop");
                minutes(30);
                app.investigations().report(session(p), t.reference(), "I do not remember this payment. Please check it.");
                investigate(t, secondAnalyst, null, false, "The customer remembered the payment during the call.", true);
            }
            case 31 -> {
                Person p = person("Harini");
                app.accounts().changeStatus(session(admin), p.accounts.getFirst().id(), AccountStatus.FROZEN, "Customer reported a lost phone");
                minutes(90);
                app.support().requestAccountUnlock(session(p), p.accounts.getFirst().id(), "I have a new phone and a new SIM card now.");
                minutes(60);
                app.support().decideUnlock(session(admin), app.support().unlockRequests(session(admin), "PENDING").getFirst().id(), true);
            }
            case 27 -> { Person p = person("Leena"); app.accounts().changeStatus(session(admin), person("Usha").accounts.getFirst().id(), AccountStatus.INACTIVE, "Closed at the wish of the customer"); person("Usha").active = false; }
            case 24 -> app.support().complain(session(person("Rahul")), "SERVICE", "Statement by post", "Please send my yearly statement by post as well.");
            case 22 -> { app.support().answer(session(admin), app.support().complaints(session(admin), "OPEN", "Statement by post").getFirst().id(), true, "You can download the statement as a PDF. A paper copy is on its way."); }
            case 19 -> investigate(takeover(person("Ganesh"), person("Yusuf"), 28500, "Singapore"), secondAnalyst, null, true, "The device and the place do not belong to the customer.", false);
            case 15 -> { Person p = person("Swathi"); Transaction t = pay(p, TransactionType.TRANSFER, 0, p.friends.getFirst(), 7000, "Festival", p.city, "Personal laptop"); if (t != null && t.status().isOpen()) app.transactions().cancel(session(p), t.id()); }
            case 12 -> {
                Person p = person("George");
                app.accounts().changeStatus(session(admin), p.accounts.getFirst().id(), AccountStatus.FROZEN, "Unusual cash activity");
                minutes(200);
                app.support().requestAccountUnlock(session(p), p.accounts.getFirst().id(), "The cash came from my shop. I can show the bills.");
                p.active = false;
            }
            case 9 -> app.support().complain(session(person("Nisha")), "TECHNICAL", "Receipt not readable", "The receipt of my last payment was too small on my screen.");
            case 7 -> takeover(person("Manoj"), person("Yusuf"), 30500, "Dubai");
            case 5 -> {
                Person p = person("Suresh");
                Transaction t = pay(p, TransactionType.TRANSFER, 0, person("Tarun"), 26000, "Furniture", p.city, "New phone");
                Session s = session(analyst);
                minutes(40);
                long id = app.investigations().alerts(s, AlertFilter.none()).stream().filter(a -> a.transactionId() == t.id()).findFirst().orElseThrow().id();
                app.investigations().take(s, id);
                app.investigations().start(s, id);
                app.investigations().addNote(s, id, "Customer did not answer the first call. Second call planned for tomorrow.");
            }
            case 4 -> { Person p = people.getFirst(); clock.set(at(date, 18, 5)); pay(p, TransactionType.TRANSFER, 0, person("Tarun"), 25500, "Used furniture", p.city, "New phone"); }
            case 3 -> {
                Person p = people.getFirst();
                Transaction t = pay(p, TransactionType.TRANSFER, 0, p.friends.getFirst(), 5200, "Concert tickets", p.city, "Personal laptop");
                if (t == null || t.status() != TransactionStatus.VERIFICATION_REQUIRED) throw new IllegalStateException("Expected a waiting transaction, got " + t);
                Transaction small = pay(p, TransactionType.TRANSFER, 0, p.friends.getFirst(), 450, "Taxi share", p.city, "Personal laptop");
                minutes(50);
                app.investigations().report(session(p), small.reference(), "I think this payment was sent twice. Please check it.");
            }
            case 2 -> { takeover(person("Swathi"), person("Yusuf"), 27500, "Singapore"); app.support().complain(session(people.getFirst()), "ACCOUNT", "Change of my address", "I moved last month. Is a new proof of address needed?"); }
            case 1 -> {
                Session s = session(analyst);
                for (Scenario x : List.of(Scenario.NORMAL, Scenario.NEW_BENEFICIARY, Scenario.COMBINED)) { minutes(2); app.simulation().run(s, x.input(), true); }
                for (Notification n : app.support().notifications(session(people.getFirst()), null, true).stream().skip(5).toList()) app.support().markRead(session(people.getFirst()), n.id());
            }
            default -> { }
        }
    }

    // ---- file

    private String dump() {
        StringBuilder b = new StringBuilder("""
                -- Fictional demonstration data. No real person, account or bank is shown.
                -- Created by src/test/java/com/bankguard/demo/DemoDataGenerator.java: all risk scores come from the real fraud engine.
                -- Load it only into an empty database. All demo logins use the password Demo@1234 and the PIN 2580 (stored as PBKDF2 hashes).
                -- Easier: scripts\\setup.ps1
                USE bankguard_db;

                -- A second run stops here with "Table 'demo_database' already exists", so nothing is inserted twice.
                CREATE TABLE demo_database (note VARCHAR(100) NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                INSERT INTO demo_database VALUES ('This database contains demonstration data and may be reset.');

                """);
        Map<String, List<String>> times = new TreeMap<>();
        for (String table : TABLES) {
            db.read(c -> {
                try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT * FROM " + table + " ORDER BY id")) {
                    ResultSetMetaData m = r.getMetaData();
                    List<String> columns = new ArrayList<>();
                    for (int i = 1; i <= m.getColumnCount(); i++) {
                        columns.add(m.getColumnName(i));
                        if (m.getColumnType(i) == java.sql.Types.TIMESTAMP) times.computeIfAbsent(table, k -> new ArrayList<>()).add(m.getColumnName(i));
                    }
                    int n = 0;
                    while (r.next()) {
                        b.append(n % 100 == 0 ? (n == 0 ? "" : ";\n") + "INSERT INTO " + table + " (" + String.join(", ", columns) + ") VALUES\n" : ",\n").append("(");
                        for (int i = 1; i <= columns.size(); i++) b.append(i == 1 ? "" : ",").append(literal(r.getObject(i), r, i));
                        b.append(")");
                        n++;
                    }
                    if (n > 0) b.append(";\n\n");
                }
                return null;
            });
        }
        b.append("-- Move all dates forward, so that the last entry is always from yesterday and the charts are never empty.\n");
        b.append("SET @days = GREATEST(0, DATEDIFF(DATE(UTC_TIMESTAMP() + INTERVAL 330 MINUTE), '" + END + "'));\n");
        times.forEach((table, columns) -> b.append("UPDATE ").append(table).append(" SET ").append(columns.stream().map(x -> x + " = " + x + " + INTERVAL @days DAY").collect(Collectors.joining(", "))).append(";\n"));
        return b.toString();
    }

    private static String literal(Object v, ResultSet r, int i) throws SQLException {
        if (v == null) return "NULL";
        if (v instanceof Boolean x) return x ? "TRUE" : "FALSE";
        if (v instanceof Number) return v.toString();
        return "'" + r.getString(i).replace("\\", "\\\\").replace("'", "''") + "'";
    }
}
