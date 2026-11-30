/*
 * ==========================================================================
 *  GROUP 1 SYSTEM: Automated Accounting System with 12-Column Worksheet
 * ==========================================================================
 *  Made by : Group 1 - BSIT 2nd Year
 *  Members : ______________________
 *            ______________________
 *            ______________________
 *  Subject : ______________________
 *
 *  Tabs: New Transaction | Ledger | Accounts | Transaction History |
 *        Adjustments | Worksheet
 *
 *  How it works:
 *   - Daily entries go to the Unadjusted Trial Balance
 *   - Adjusting entries go to the Adjustments column
 *   - Both are added together for the Adjusted Trial Balance
 *   - Each account is then moved to Income Statement, Owner's Equity
 *     or Balance Sheet depending on its type
 *
 *  Data is saved in "accounting_data.txt" (same folder).
 *
 *  To run:
 *     javac AccountingSystem.java
 *     java AccountingSystem
 *
 * --------------------------------------------------------------------------
 *  FILE MAP  (press Ctrl+F and search the tag, e.g. "[S08]", to jump there)
 * --------------------------------------------------------------------------
 *   [S01] DATA CLASSES ........ Account, Transaction, Rule
 *   [S02] CONSTANTS ........... file name, account types, default accounts,
 *                               adjustment templates, worksheet columns
 *   [S03] VARIABLES ........... data lists, worksheet results, GUI parts
 *   [S04] CONSTRUCTOR ......... builds the window and all the tabs
 *   [S05] DEBUG ............... log() - prints to the console
 *   [S06] SAVE AND LOAD ....... loadData(), saveData()
 *   [S07] HELPER METHODS ...... number format, account lookup, input checks
 *   [S08] GUI HELPERS ......... makePage(), makeTable(), addField()
 *   [S09] WORKSHEET ENGINE .... buildWorksheet() - the accounting logic
 *   [S10] TAB 1: NEW TRANSACTION
 *   [S11] TAB 2: LEDGER
 *   [S12] TAB 3: ACCOUNTS
 *   [S13] TAB 4: TRANSACTION HISTORY
 *   [S14] TAB 5: ADJUSTMENTS
 *   [S15] TAB 6: WORKSHEET
 *   [S16] REFRESH ............. refreshAll() - redraws every tab
 *   [S17] MAIN ................ program starts here
 *
 *  Every tab section has the same order:
 *     build...()    -> creates the buttons, fields and tables
 *     refresh...()  -> fills the tables with the latest data
 *     actions       -> what happens when a button is clicked
 *
 *  DEBUGGING TIPS:
 *   - Set DEBUG = true in [S05] to print every action in the console.
 *   - Wrong numbers in the worksheet?  -> check buildWorksheet() in [S09]
 *   - A button does nothing?           -> find its addActionListener in the
 *                                         build...() method of that tab
 *   - A table doesn't update?          -> check refreshAll() in [S16]
 *   - Data not saved / loaded?         -> check [S06]
 * ==========================================================================
 */

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.*;
import java.time.LocalDate;
import java.util.ArrayList;

public class AccountingSystem2 extends JFrame {

    // ======================================================================
    // [S01] DATA CLASSES
    // ======================================================================

    /** One account in the chart of accounts. */
    static class Account {
        String name;
        String type;

        Account(String name, String type) {
            this.name = name;
            this.type = type;
        }
    }

    /** One journal entry (daily or adjusting). */
    static class Transaction {
        int id;
        String kind;        // "regular" or "adjusting"
        String person;
        String date;
        String description;
        String debit;
        String credit;
        double amount;

        Transaction(int id, String kind, String person, String date, String description,
                    String debit, String credit, double amount) {
            this.id = id;
            this.kind = kind;
            this.person = person;
            this.date = date;
            this.description = description;
            this.debit = debit;
            this.credit = credit;
            this.amount = amount;
        }
    }

    /** A recurring adjustment rule (posted again every period). */
    static class Rule {
        String template;
        String debit;
        String credit;
        double amount;
        String description;
    }

    // ======================================================================
    // [S02] CONSTANTS
    // ======================================================================

    static final String DATA_FILE = "accounting_data.txt";

    // Order of account types in the worksheet
    static final String[] TYPES = {"Asset", "Contra Asset", "Liability", "Equity", "Drawings", "Revenue", "Expense"};

    // Starting accounts (used when there is no save file yet)
    static final String[][] DEFAULT_ACCOUNTS = {
            {"Cash", "Asset"}, {"Accounts Receivable", "Asset"}, {"Supplies", "Asset"},
            {"Prepaid Expenses", "Asset"}, {"Equipment", "Asset"},
            {"Accumulated Depreciation", "Contra Asset"},
            {"Accounts Payable", "Liability"}, {"Salaries Payable", "Liability"}, {"Unearned Revenue", "Liability"},
            {"Owner's Capital", "Equity"}, {"Owner's Drawings", "Drawings"}, {"Sales Revenue", "Revenue"},
            {"Rent Expense", "Expense"}, {"Salaries Expense", "Expense"}, {"Utilities Expense", "Expense"},
            {"Supplies Expense", "Expense"}, {"Insurance Expense", "Expense"}, {"Depreciation Expense", "Expense"}
    };

    // Adjustment templates (one row each):
    //   [0] name            [1] debit account   [2] debit type
    //   [3] credit account  [4] credit type     [5] description
    //   [6] tip (shown in the Adjustments tab: when to use it + what amount to enter)
    // The types let the program create the account if it is missing.
    static final String[][] TEMPLATES = {
            {"Supplies used", "Supplies Expense", "Expense", "Supplies", "Asset",
                    "Supplies used during the period",
                    "Use when supplies were used up. Amount = supplies USED "
                            + "(Supplies balance minus the supplies left on hand)."},
            {"Depreciation of equipment", "Depreciation Expense", "Expense", "Accumulated Depreciation", "Contra Asset",
                    "Depreciation for the period",
                    "Use for the value your equipment lost this period. Amount = depreciation for the period."},
            {"Prepaid expense expired", "Insurance Expense", "Expense", "Prepaid Expenses", "Asset",
                    "Prepaid expense expired",
                    "Use when part of something paid in advance (like insurance) is used up. "
                            + "Amount = the part that expired."},
            {"Unpaid salaries (accrued expense)", "Salaries Expense", "Expense", "Salaries Payable", "Liability",
                    "Salaries earned but not yet paid",
                    "Use when employees already worked but are not paid yet. Amount = unpaid salaries."},
            {"Unearned revenue now earned", "Unearned Revenue", "Liability", "Sales Revenue", "Revenue",
                    "Unearned revenue earned during the period",
                    "Use when you finished work a customer paid for in advance. Amount = the part now earned."},
            {"Earned but not billed (accrued revenue)", "Accounts Receivable", "Asset", "Sales Revenue", "Revenue",
                    "Revenue earned but not yet billed",
                    "Use when you did the work but haven't billed the customer yet. Amount = revenue earned."},
            {"Bad debts estimate", "Bad Debts Expense", "Expense", "Allowance for Doubtful Accounts", "Contra Asset",
                    "Estimated uncollectible accounts",
                    "Use to estimate customer balances that won't be paid. Amount = estimated uncollectible."},
            {"Custom adjustment", "", null, "", null, "",
                    "Choose your own Debit and Credit accounts and type a description."}
    };

    // Worksheet column names (account name + 12 columns)
    static final String[] WS_COLUMNS = {"Account",
            "Unadj. TB Dr", "Unadj. TB Cr",
            "Adjustments Dr", "Adjustments Cr",
            "Adj. TB Dr", "Adj. TB Cr",
            "Income Stmt Dr", "Income Stmt Cr",
            "Owner's Eq. Dr", "Owner's Eq. Cr",
            "Bal. Sheet Dr", "Bal. Sheet Cr"};

    // Smallest size of a page. If the window is smaller than this,
    // scroll bars appear so buttons at the bottom never get hidden.
    static final int PAGE_MIN_W = 850;
    static final int PAGE_MIN_H = 620;

    // ======================================================================
    // [S03] VARIABLES
    // ======================================================================

    // ----- Data (what gets saved) -----
    ArrayList<Account> accounts = new ArrayList<>();
    ArrayList<Transaction> transactions = new ArrayList<>();
    ArrayList<Rule> rules = new ArrayList<>();

    // ----- Worksheet results (filled by buildWorksheet in [S09]) -----
    ArrayList<Account> wsAccounts = new ArrayList<>(); // accounts sorted by type
    double[][] wsRows;                                 // 12 numbers per account
    double[] totals, niRow, endRow, finals;
    double netIncome, endingEquity;
    boolean wsBalanced;

    // ----- GUI: main -----
    JTabbedPane tabs = new JTabbedPane(JTabbedPane.LEFT);
    boolean loading = false; // stops combo box events while we refill them

    // ----- GUI: Tab 1 - New Transaction -----
    JTextField txtPerson, txtDate, txtDesc, txtAmount;
    JComboBox<String> cmbDebit, cmbCredit;

    // ----- GUI: Tab 2 - Ledger -----
    JComboBox<String> cmbLedger;
    JLabel lblLedgerTitle, lblAccountTotals, lblGrandTotals;
    DefaultTableModel ledgerModel;

    // ----- GUI: Tab 3 - Accounts -----
    DefaultTableModel accountsModel;
    JTable tblAccounts;
    JTextField txtNewAcc;
    JComboBox<String> cmbNewType;

    // ----- GUI: Tab 4 - Transaction History -----
    DefaultTableModel historyModel;
    JTable tblHistory;

    // ----- GUI: Tab 5 - Adjustments -----
    JComboBox<String> cmbTemplate, cmbAdjDebit, cmbAdjCredit;
    JTextField txtAdjDate, txtAdjDesc, txtAdjAmount;
    JLabel lblAdjTip, lblAdjBalances;
    DefaultTableModel rulesModel;
    JTable tblRules;

    // ----- GUI: Tab 6 - Worksheet -----
    DefaultTableModel wsModel;
    JLabel lblWsSummary;

    // ======================================================================
    // [S04] CONSTRUCTOR (builds the window)
    // ======================================================================

    public AccountingSystem2() {
        setTitle("Automated Accounting System - Group 1");

        // Window size: 1280 x 720, but never bigger than the screen (minus the taskbar)
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1280, screen.width), Math.min(720, screen.height));
        setMinimumSize(new Dimension(600, 400));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        loadData();

        // The tabs are added in this order (tab 1 to tab 6)
        buildNewTransactionPage();
        buildLedgerPage();
        buildAccountsPage();
        buildHistoryPage();
        buildAdjustmentsPage();
        buildWorksheetPage();

        tabs.setFont(new Font("Segoe UI", Font.BOLD, 13));
        add(tabs);
        refreshAll();
        log("Program started");
    }

    // ======================================================================
    // [S05] DEBUG
    // ======================================================================

    // Change to true to see what the program is doing in the console
    static final boolean DEBUG = false;

    void log(String msg) {
        if (DEBUG) {
            System.out.println("[DEBUG] " + msg);
        }
    }

    // ======================================================================
    // [S06] SAVE AND LOAD
    // ======================================================================
    // File format (one item per line, parts separated by "|"):
    //   ACCOUNT|name|type
    //   TRANS|id|kind|person|date|description|debit|credit|amount
    //   RULE|template|debit|credit|amount|description

    void loadData() {
        File file = new File(DATA_FILE);
        if (file.exists()) {
            try {
                BufferedReader br = new BufferedReader(new FileReader(file));
                String line;
                while ((line = br.readLine()) != null) {
                    String[] p = line.split("\\|", -1);
                    if (p[0].equals("ACCOUNT") && p.length >= 3) {
                        accounts.add(new Account(p[1], p[2]));
                    } else if (p[0].equals("TRANS") && p.length >= 9) {
                        transactions.add(new Transaction(Integer.parseInt(p[1]), p[2], p[3], p[4], p[5],
                                p[6], p[7], Double.parseDouble(p[8])));
                    } else if (p[0].equals("RULE") && p.length >= 6) {
                        Rule r = new Rule();
                        r.template = p[1];
                        r.debit = p[2];
                        r.credit = p[3];
                        r.amount = Double.parseDouble(p[4]);
                        r.description = p[5];
                        rules.add(r);
                    }
                }
                br.close();
            } catch (Exception e) {
                JOptionPane.showMessageDialog(null, "Error reading the save file: " + e.getMessage());
            }
        }
        // No save file (or no accounts in it) -> use the default accounts
        if (accounts.isEmpty()) {
            for (String[] a : DEFAULT_ACCOUNTS) {
                accounts.add(new Account(a[0], a[1]));
            }
        }
        log("Loaded " + accounts.size() + " accounts, " + transactions.size() + " transactions, "
                + rules.size() + " rules");
    }

    void saveData() {
        try {
            PrintWriter pw = new PrintWriter(new FileWriter(DATA_FILE));
            for (Account a : accounts) {
                pw.println("ACCOUNT|" + clean(a.name) + "|" + clean(a.type));
            }
            for (Transaction t : transactions) {
                pw.println("TRANS|" + t.id + "|" + t.kind + "|" + clean(t.person) + "|" + t.date + "|"
                        + clean(t.description) + "|" + clean(t.debit) + "|" + clean(t.credit) + "|" + t.amount);
            }
            for (Rule r : rules) {
                pw.println("RULE|" + clean(r.template) + "|" + clean(r.debit) + "|" + clean(r.credit) + "|"
                        + r.amount + "|" + clean(r.description));
            }
            pw.close();
            log("Saved to " + DATA_FILE);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Error saving: " + e.getMessage());
        }
    }

    // Removes "|" and new lines so they don't break our save file
    String clean(String s) {
        if (s == null) return "";
        return s.replace("|", "/").replace("\n", " ");
    }

    // ======================================================================
    // [S07] HELPER METHODS
    // ======================================================================

    // ----- Numbers -----

    double round2(double x) {
        return Math.round(x * 100.0) / 100.0;
    }

    // 1250.5 -> "1,250.50"
    String fmt(double v) {
        return String.format("%,.2f", v);
    }

    // Negative numbers are shown in parentheses: (1,250.50)
    String money(double v) {
        if (Math.abs(v) < 0.005) return "0.00";
        if (v < 0) return "(" + fmt(-v) + ")";
        return fmt(v);
    }

    // ----- Accounts -----

    // Asset, Drawings and Expense have a normal DEBIT balance
    boolean isDebitNormal(String type) {
        return type.equals("Asset") || type.equals("Drawings") || type.equals("Expense");
    }

    boolean isValidType(String type) {
        if (type == null) return false;
        for (String t : TYPES) {
            if (t.equals(type)) return true;
        }
        return false;
    }

    // Finds an account by name (not case sensitive). Returns null if not found.
    Account findAccount(String name) {
        for (Account a : accounts) {
            if (a.name.equalsIgnoreCase(name.trim())) return a;
        }
        return null;
    }

    // Next transaction number (highest id + 1)
    int nextId() {
        int max = 0;
        for (Transaction t : transactions) {
            if (t.id > max) max = t.id;
        }
        return max + 1;
    }

    // ----- Messages -----

    void warn(String title, String msg) {
        log("WARNING - " + title + ": " + msg);
        JOptionPane.showMessageDialog(this, msg, title, JOptionPane.WARNING_MESSAGE);
    }

    void info(String title, String msg) {
        JOptionPane.showMessageDialog(this, msg, title, JOptionPane.INFORMATION_MESSAGE);
    }

    // ----- Input checking -----

    // Checks the fields used by both daily and adjusting entries.
    // Returns the amount, or -1 if something is wrong.
    double checkEntry(String date, String desc, String debit, String credit, String amountText) {
        try {
            LocalDate.parse(date);
        } catch (Exception e) {
            warn("Bad date", "Date must look like 2026-10-22.");
            return -1;
        }
        if (desc.isEmpty() || debit.isEmpty() || credit.isEmpty()) {
            warn("Missing info", "Enter a description, a debit account and a credit account.");
            return -1;
        }
        if (debit.equalsIgnoreCase(credit)) {
            warn("Same account", "Debit and credit accounts must be different.");
            return -1;
        }
        double amount;
        try {
            amount = Double.parseDouble(amountText.replace(",", "").trim());
        } catch (NumberFormatException e) {
            amount = -1;
        }
        if (amount <= 0) {
            warn("Bad amount", "Amount must be a number greater than 0.");
            return -1;
        }
        return round2(amount);
    }

    // ======================================================================
    // [S08] GUI HELPERS (used by several tabs)
    // ======================================================================

    // Creates a tab with the "PURPOSE" note on top. Returns the panel for the content.
    // The page is inside a JScrollPane, so if the window is smaller than
    // PAGE_MIN_W x PAGE_MIN_H, scroll bars appear instead of hiding the buttons.
    JPanel makePage(String title, String purpose) {
        JPanel page = new JPanel(new BorderLayout(10, 10));
        page.setPreferredSize(new Dimension(PAGE_MIN_W, PAGE_MIN_H));
        page.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        JLabel lbl = new JLabel("<html><div style='width:" + (PAGE_MIN_W - 80) + "px'><i>PURPOSE: "
                + purpose + "</i></div></html>");
        lbl.setForeground(new Color(26, 82, 118));
        page.add(lbl, BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout(8, 8));
        page.add(content, BorderLayout.CENTER);

        JScrollPane scroll = new JScrollPane(page);
        scroll.setBorder(null);
        tabs.addTab("  " + title + "  ", scroll);
        return content;
    }

    // Makes an empty table model with the given column names
    DefaultTableModel makeModel(String[] columns) {
        return new DefaultTableModel(columns, 0);
    }

    // Makes a table; columns starting from rightFrom are right-aligned (-1 = none)
    JTable makeTable(DefaultTableModel model, int[] widths, int rightFrom) {
        JTable table = new JTable(model);
        table.setDefaultEditor(Object.class, null); // user can't type in the cells
        table.setRowHeight(24);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        DefaultTableCellRenderer right = new DefaultTableCellRenderer();
        right.setHorizontalAlignment(SwingConstants.RIGHT);
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
            if (rightFrom >= 0 && i >= rightFrom) {
                table.getColumnModel().getColumn(i).setCellRenderer(right);
            }
        }
        return table;
    }

    // Adds one "label + field" row to a form (GridBagLayout)
    void addField(JPanel form, int row, String label, JComponent field) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.gridy = row;
        g.anchor = GridBagConstraints.WEST;
        g.insets = new Insets(4, 4, 4, 10);
        form.add(new JLabel(label), g);
        g.gridx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        form.add(field, g);
    }

    // Adds a button (or button panel) under the fields of a form
    void addFormButton(JPanel form, int row, JComponent button) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 1;
        g.gridy = row;
        g.anchor = GridBagConstraints.WEST;
        g.insets = new Insets(10, 4, 4, 4);
        form.add(button, g);
    }

    // Wraps a panel so it stays on the upper left instead of stretching
    JPanel leftAlign(JComponent c) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        p.add(c);
        return p;
    }

    // Gets the text of a combo box (works for editable and non-editable)
    String comboText(JComboBox<String> cmb) {
        Object o = cmb.isEditable() ? cmb.getEditor().getItem() : cmb.getSelectedItem();
        return o == null ? "" : o.toString().trim();
    }

    // Puts all account names into a combo box, keeping the old choice if possible
    void fillCombo(JComboBox<String> cmb) {
        String old = comboText(cmb);
        loading = true;
        cmb.removeAllItems();
        for (Account a : accounts) {
            cmb.addItem(a.name);
        }
        if (cmb.isEditable()) {
            cmb.setSelectedItem(old);
        } else if (!old.isEmpty() && findAccount(old) != null) {
            cmb.setSelectedItem(old);
        } else {
            cmb.setSelectedIndex(-1);
        }
        loading = false;
    }

    // ======================================================================
    // [S09] WORKSHEET ENGINE (the accounting part)
    // ======================================================================
    // Column numbers in wsRows, totals, niRow, endRow and finals:
    //    0-1  Unadjusted TB    |  2-3  Adjustments     |  4-5   Adjusted TB
    //    6-7  Income Statement |  8-9  Owner's Equity  |  10-11 Balance Sheet
    //   (even number = Debit, odd number = Credit)
    //
    // Steps:
    //   1. Sort the accounts by type
    //   2. For each account, add up its daily and adjusting debits/credits
    //   3. Fill Unadjusted TB, Adjustments, Adjusted TB
    //   4. Copy the Adjusted TB balance to IS, OE or BS
    //   5. Add the Net Income row and the Ending Owner's Equity row
    //   6. Check if every Debit/Credit pair is equal

    void buildWorksheet() {
        // ----- Step 1: sort accounts by type (Asset first ... Expense last) -----
        wsAccounts = new ArrayList<>();
        for (String type : TYPES) {
            for (Account a : accounts) {
                if (a.type.equals(type)) wsAccounts.add(a);
            }
        }
        for (Account a : accounts) {
            if (!isValidType(a.type)) wsAccounts.add(a);
        }

        wsRows = new double[wsAccounts.size()][12];
        totals = new double[12];

        for (int r = 0; r < wsAccounts.size(); r++) {
            Account acc = wsAccounts.get(r);

            // ----- Step 2: add up the debits and credits of this account -----
            double regDr = 0, regCr = 0, adjDr = 0, adjCr = 0;
            for (Transaction t : transactions) {
                boolean isAdj = t.kind.equals("adjusting");
                if (t.debit.equals(acc.name)) {
                    if (isAdj) adjDr += t.amount;
                    else regDr += t.amount;
                }
                if (t.credit.equals(acc.name)) {
                    if (isAdj) adjCr += t.amount;
                    else regCr += t.amount;
                }
            }

            // ----- Step 3: Unadjusted TB, Adjustments, Adjusted TB -----
            double[] row = wsRows[r];
            putBalance(row, 0, regDr - regCr);
            row[2] = round2(adjDr);
            row[3] = round2(adjCr);
            putBalance(row, 4, regDr - regCr + adjDr - adjCr);

            // ----- Step 4: copy the adjusted balance to IS, OE or BS -----
            int target;
            if (acc.type.equals("Revenue") || acc.type.equals("Expense")) {
                target = 6;  // Income Statement
            } else if (acc.type.equals("Equity") || acc.type.equals("Drawings")) {
                target = 8;  // Owner's Equity
            } else {
                target = 10; // Balance Sheet
            }
            row[target] = row[4];
            row[target + 1] = row[5];

            for (int k = 0; k < 12; k++) {
                totals[k] += row[k];
            }
        }
        for (int k = 0; k < 12; k++) {
            totals[k] = round2(totals[k]);
        }

        // ----- Step 5a: Net Income row (balances IS, goes to OE) -----
        netIncome = round2(totals[7] - totals[6]);
        niRow = new double[12];
        if (netIncome >= 0) {
            niRow[6] = netIncome;
            niRow[9] = netIncome;
        } else {
            niRow[7] = -netIncome;
            niRow[8] = -netIncome;
        }

        finals = totals.clone();
        for (int k = 6; k <= 9; k++) {
            finals[k] = round2(finals[k] + niRow[k]);
        }

        // ----- Step 5b: Ending Owner's Equity row (balances OE, goes to BS) -----
        endingEquity = round2(finals[9] - finals[8]);
        endRow = new double[12];
        if (endingEquity >= 0) {
            endRow[8] = endingEquity;
            endRow[11] = endingEquity;
        } else {
            endRow[9] = -endingEquity;
            endRow[10] = -endingEquity;
        }
        for (int k = 8; k <= 11; k++) {
            finals[k] = round2(finals[k] + endRow[k]);
        }

        // ----- Step 6: check if every Debit/Credit pair is equal -----
        wsBalanced = true;
        for (int k = 0; k < 12; k += 2) {
            if (Math.abs(finals[k] - finals[k + 1]) >= 0.005) wsBalanced = false;
        }

        log("Worksheet built: net income = " + netIncome + ", ending equity = " + endingEquity
                + ", balanced = " + wsBalanced);
    }

    // Positive net -> Debit column, negative net -> Credit column
    void putBalance(double[] row, int col, double net) {
        net = round2(net);
        if (net > 0) {
            row[col] = net;
        } else {
            row[col + 1] = -net;
        }
    }

    // ======================================================================
    // [S10] TAB 1: NEW TRANSACTION
    // ======================================================================

    // ----- Build -----
    void buildNewTransactionPage() {
        JPanel content = makePage("New Transaction",
                "Record a DAILY transaction: who is recording it, the date, a description, the account to DEBIT, "
                        + "the account to CREDIT, and the amount. It is posted to the Ledger, History and Unadjusted "
                        + "Trial Balance automatically. (End-of-period adjustments go on the Adjustments tab.)");

        txtPerson = new JTextField(30);
        txtDate = new JTextField(LocalDate.now().toString(), 30);
        txtDesc = new JTextField(30);
        cmbDebit = new JComboBox<>();
        cmbCredit = new JComboBox<>();
        txtAmount = new JTextField(30);

        JButton btnRecord = new JButton("Record Transaction");
        btnRecord.addActionListener(e -> recordTransaction());

        JPanel form = new JPanel(new GridBagLayout());
        addField(form, 0, "Person (who is inputting):", txtPerson);
        addField(form, 1, "Date (YYYY-MM-DD):", txtDate);
        addField(form, 2, "Description:", txtDesc);
        addField(form, 3, "Debit Account:", cmbDebit);
        addField(form, 4, "Credit Account:", cmbCredit);
        addField(form, 5, "Amount:", txtAmount);
        addFormButton(form, 6, btnRecord);

        content.add(leftAlign(form), BorderLayout.NORTH);
    }

    // ----- Refresh -----
    // (the debit/credit combo boxes are refilled in refreshAll)

    // ----- Actions -----
    void recordTransaction() {
        String person = txtPerson.getText().trim();
        String date = txtDate.getText().trim();
        String desc = txtDesc.getText().trim();
        String debit = comboText(cmbDebit);
        String credit = comboText(cmbCredit);

        if (person.isEmpty()) {
            warn("Missing info", "Please enter the person.");
            return;
        }
        double amount = checkEntry(date, desc, debit, credit, txtAmount.getText());
        if (amount < 0) return;

        transactions.add(new Transaction(nextId(), "regular", person, date, desc, debit, credit, amount));
        log("Recorded: Dr " + debit + " / Cr " + credit + " = " + amount);
        saveData();

        // Clear the form (person and date stay for the next entry)
        txtDesc.setText("");
        txtAmount.setText("");
        cmbDebit.setSelectedIndex(-1);
        cmbCredit.setSelectedIndex(-1);

        refreshAll();
        info("Saved", "Transaction recorded and posted to the Ledger and Worksheet.");
    }

    // ======================================================================
    // [S11] TAB 2: LEDGER
    // ======================================================================

    // ----- Build -----
    void buildLedgerPage() {
        JPanel content = makePage("Ledger",
                "Choose an account to see its ledger. Each transaction is posted to the account debited "
                        + "(Debit column) and the account credited (Credit column). Adjusting entries are marked [ADJ].");

        // Top: account chooser and title
        JLabel lblAcc = new JLabel("Account:");
        lblAcc.setFont(new Font("Arial", Font.BOLD, 13));
        cmbLedger = new JComboBox<>();
        cmbLedger.setFont(new Font("Arial", Font.PLAIN, 16));
        cmbLedger.setMaximumRowCount(15);
        cmbLedger.addActionListener(e -> {
            if (!loading) showAccountLedger();
        });
        lblLedgerTitle = new JLabel();
        lblLedgerTitle.setFont(new Font("Arial", Font.BOLD, 14));

        JPanel top = new JPanel(new BorderLayout(8, 8));
        top.add(lblAcc, BorderLayout.WEST);
        top.add(cmbLedger, BorderLayout.CENTER);
        top.add(lblLedgerTitle, BorderLayout.SOUTH);
        content.add(top, BorderLayout.NORTH);

        // Middle: the ledger table
        ledgerModel = makeModel(new String[]{"Date", "Description", "Debit", "Credit", "Balance"});
        JTable tblLedger = makeTable(ledgerModel, new int[]{100, 430, 130, 130, 140}, 2);
        content.add(new JScrollPane(tblLedger), BorderLayout.CENTER);

        // Bottom: totals
        lblAccountTotals = new JLabel("", SwingConstants.RIGHT);
        lblAccountTotals.setFont(new Font("Arial", Font.BOLD, 13));
        lblGrandTotals = new JLabel("", SwingConstants.RIGHT);
        lblGrandTotals.setFont(new Font("Arial", Font.BOLD, 13));

        JPanel bottom = new JPanel(new GridLayout(2, 1));
        bottom.add(lblAccountTotals);
        bottom.add(lblGrandTotals);
        content.add(bottom, BorderLayout.SOUTH);
    }

    // ----- Refresh -----
    void refreshLedger() {
        fillCombo(cmbLedger);
        if (cmbLedger.getSelectedIndex() == -1 && cmbLedger.getItemCount() > 0) {
            loading = true;
            cmbLedger.setSelectedIndex(0);
            loading = false;
        }
        showAccountLedger();

        double grand = 0;
        for (Transaction t : transactions) {
            grand += t.amount;
        }
        lblGrandTotals.setText("All Accounts - Total Debit: " + fmt(grand) + "    Total Credit: " + fmt(grand));
    }

    // Fills the table with the chosen account's entries and a running balance
    void showAccountLedger() {
        ledgerModel.setRowCount(0);
        Account acc = findAccount(comboText(cmbLedger));
        if (acc == null) {
            lblLedgerTitle.setText("No account selected");
            lblAccountTotals.setText("");
            return;
        }
        lblLedgerTitle.setText(acc.name + "  (" + acc.type + ")");

        // Sort entries by date (bubble sort). Same date = keeps the order they were entered.
        ArrayList<Transaction> sorted = new ArrayList<>(transactions);
        for (int i = 0; i < sorted.size() - 1; i++) {
            for (int j = 0; j < sorted.size() - 1 - i; j++) {
                if (sorted.get(j).date.compareTo(sorted.get(j + 1).date) > 0) {
                    Transaction temp = sorted.get(j);
                    sorted.set(j, sorted.get(j + 1));
                    sorted.set(j + 1, temp);
                }
            }
        }

        boolean debitNormal = isDebitNormal(acc.type);
        double totalDr = 0, totalCr = 0, balance = 0;

        for (Transaction t : sorted) {
            boolean isDr = t.debit.equals(acc.name);
            if (!isDr && !t.credit.equals(acc.name)) continue; // not this account

            // Balance goes up if the entry is on the normal side, down if not
            if (isDr == debitNormal) balance += t.amount;
            else balance -= t.amount;

            if (isDr) totalDr += t.amount;
            else totalCr += t.amount;

            String tag = t.kind.equals("adjusting") ? "[ADJ] " : "";
            ledgerModel.addRow(new Object[]{
                    t.date, tag + t.description,
                    isDr ? fmt(t.amount) : "",
                    isDr ? "" : fmt(t.amount),
                    money(balance)});
        }
        lblAccountTotals.setText("Total Debit: " + fmt(totalDr) + "    Total Credit: " + fmt(totalCr)
                + "    Balance: " + money(balance));
    }

    // ======================================================================
    // [S12] TAB 3: ACCOUNTS
    // ======================================================================

    // ----- Build -----
    void buildAccountsPage() {
        JPanel content = makePage("Accounts",
                "Every account and its current balance (daily + adjusting entries). You can add or delete accounts. "
                        + "The type decides the worksheet columns: Asset / Contra Asset / Liability -> Balance Sheet, "
                        + "Equity / Drawings -> Owner's Equity, Revenue / Expense -> Income Statement.");

        // Middle: accounts table
        accountsModel = makeModel(new String[]{"Account", "Type", "Total Debit", "Total Credit", "Balance"});
        tblAccounts = makeTable(accountsModel, new int[]{260, 120, 140, 140, 140}, 2);
        content.add(new JScrollPane(tblAccounts), BorderLayout.CENTER);

        // Bottom: add / delete
        txtNewAcc = new JTextField(20);
        cmbNewType = new JComboBox<>(TYPES);
        JButton btnAdd = new JButton("Add Account");
        JButton btnDelete = new JButton("Delete Selected Account");
        btnAdd.addActionListener(e -> addAccount());
        btnDelete.addActionListener(e -> deleteAccount());

        JPanel addRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));    // row 1: add
        addRow.add(new JLabel("New account name:"));
        addRow.add(txtNewAcc);
        addRow.add(new JLabel("Type:"));
        addRow.add(cmbNewType);
        addRow.add(btnAdd);

        JPanel deleteRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4)); // row 2: delete
        deleteRow.add(btnDelete);

        JPanel bottom = new JPanel(new GridLayout(2, 1));
        bottom.add(addRow);
        bottom.add(deleteRow);
        content.add(bottom, BorderLayout.SOUTH);
    }

    // ----- Refresh -----
    void refreshAccounts() {
        accountsModel.setRowCount(0);
        for (Account acc : accounts) {
            double dr = 0, cr = 0;
            for (Transaction t : transactions) {
                if (t.debit.equals(acc.name)) dr += t.amount;
                if (t.credit.equals(acc.name)) cr += t.amount;
            }
            accountsModel.addRow(new Object[]{acc.name, acc.type, fmt(dr), fmt(cr), money(accountBalance(acc))});
        }
    }

    // Balance of one account on its normal side (also used by the Adjustments tab)
    double accountBalance(Account acc) {
        double dr = 0, cr = 0;
        for (Transaction t : transactions) {
            if (t.debit.equals(acc.name)) dr += t.amount;
            if (t.credit.equals(acc.name)) cr += t.amount;
        }
        double balance = isDebitNormal(acc.type) ? dr - cr : cr - dr;
        return round2(balance);
    }

    // ----- Actions -----
    void addAccount() {
        String name = txtNewAcc.getText().trim();
        if (name.isEmpty()) {
            warn("Missing name", "Enter an account name.");
            return;
        }
        if (findAccount(name) != null) {
            warn("Duplicate", "That account already exists.");
            return;
        }
        String type = (String) cmbNewType.getSelectedItem();
        accounts.add(new Account(name, type));
        log("Added account: " + name + " (" + type + ")");
        saveData();
        txtNewAcc.setText("");
        refreshAll();
    }

    void deleteAccount() {
        int idx = tblAccounts.getSelectedRow(); // row number = index in accounts list
        if (idx == -1) {
            warn("No selection", "Click an account in the list first.");
            return;
        }
        Account acc = accounts.get(idx);

        // Can't delete an account that is still used
        for (Transaction t : transactions) {
            if (t.debit.equals(acc.name) || t.credit.equals(acc.name)) {
                warn("Account in use", "'" + acc.name + "' has recorded transactions and can't be deleted.\n"
                        + "Delete those transactions first (Transaction History tab).");
                return;
            }
        }
        for (Rule r : rules) {
            if (r.debit.equals(acc.name) || r.credit.equals(acc.name)) {
                warn("Account in use", "'" + acc.name + "' is used by a recurring adjustment rule. "
                        + "Delete the rule first.");
                return;
            }
        }

        int ans = JOptionPane.showConfirmDialog(this, "Delete account '" + acc.name + "' (" + acc.type + ")?",
                "Confirm delete", JOptionPane.YES_NO_OPTION);
        if (ans != JOptionPane.YES_OPTION) return;

        accounts.remove(idx);
        log("Deleted account: " + acc.name);
        saveData();
        refreshAll();
        info("Deleted", "Account deleted.");
    }

    // ======================================================================
    // [S13] TAB 4: TRANSACTION HISTORY
    // ======================================================================

    // ----- Build -----
    void buildHistoryPage() {
        JPanel content = makePage("Transaction History",
                "Every entry as it was entered (daily and adjusting), including who entered it. "
                        + "Use it to check past entries or to delete a wrong one.");

        historyModel = makeModel(new String[]{"No.", "Type", "Date", "Person", "Description",
                "Debit Account", "Credit Account", "Amount"});
        tblHistory = makeTable(historyModel, new int[]{50, 80, 100, 130, 300, 180, 180, 110}, 7);
        content.add(new JScrollPane(tblHistory), BorderLayout.CENTER);

        JButton btnDelete = new JButton("Delete Selected Transaction");
        btnDelete.addActionListener(e -> deleteTransaction());
        content.add(leftAlign(btnDelete), BorderLayout.SOUTH);
    }

    // ----- Refresh -----
    void refreshHistory() {
        historyModel.setRowCount(0);
        for (int i = transactions.size() - 1; i >= 0; i--) { // newest first
            Transaction t = transactions.get(i);
            historyModel.addRow(new Object[]{
                    t.id, t.kind.equals("adjusting") ? "Adjusting" : "Daily", t.date, t.person,
                    t.description, t.debit, t.credit, fmt(t.amount)});
        }
    }

    // ----- Actions -----
    void deleteTransaction() {
        int row = tblHistory.getSelectedRow();
        if (row == -1) {
            warn("No selection", "Click a transaction in the list first.");
            return;
        }
        int transId = Integer.parseInt(historyModel.getValueAt(row, 0).toString());
        int ans = JOptionPane.showConfirmDialog(this, "Delete transaction No. " + transId + "?\n"
                        + "This also removes it from the Ledger, the Worksheet and the account balances.",
                "Confirm delete", JOptionPane.YES_NO_OPTION);
        if (ans != JOptionPane.YES_OPTION) return;

        for (int i = 0; i < transactions.size(); i++) {
            if (transactions.get(i).id == transId) {
                transactions.remove(i);
                break;
            }
        }
        // Renumber so there are no gaps
        for (int i = 0; i < transactions.size(); i++) {
            transactions.get(i).id = i + 1;
        }
        log("Deleted transaction No. " + transId);
        saveData();
        refreshAll();
        info("Deleted", "Transaction deleted.");
    }

    // ======================================================================
    // [S14] TAB 5: ADJUSTMENTS
    // ======================================================================
    // HOW THIS TAB WORKS:
    //   Step 1. Pick what you want to adjust (example: "Supplies used").
    //           -> the Debit and Credit accounts are filled in for you
    //           -> a tip explains when to use it and what amount to enter
    //   Step 2. Check the entry (accounts, description, current balances).
    //   Step 3. Enter the date and amount, then click "Post Adjustment".
    //
    //   The entry is saved with kind = "adjusting", so the worksheet puts it
    //   in the Adjustments columns (not in the Unadjusted Trial Balance).
    //
    //   RECURRING RULES: if an adjustment is the same every period (example:
    //   depreciation of 1,000 every month), click "Save as Recurring Rule".
    //   Next period, just click "Post All Rules" - every rule is posted on
    //   the date in Step 3. Rules already posted on that date are skipped.

    // ----- Build -----
    void buildAdjustmentsPage() {
        JPanel content = makePage("Adjustments",
                "Post end-of-period ADJUSTING entries by following Steps 1 to 3. "
                        + "They go to the Adjustments columns of the Worksheet.");

        // ----- Step 1: choose the adjustment -----
        cmbTemplate = new JComboBox<>();
        for (String[] t : TEMPLATES) {
            cmbTemplate.addItem(t[0]);
        }
        cmbTemplate.addActionListener(e -> applyTemplate());
        lblAdjTip = new JLabel();
        lblAdjTip.setForeground(new Color(26, 82, 118));

        // ----- Step 2: check the entry -----
        cmbAdjDebit = new JComboBox<>();
        cmbAdjDebit.setEditable(true);
        cmbAdjDebit.addActionListener(e -> showBalances());
        cmbAdjCredit = new JComboBox<>();
        cmbAdjCredit.setEditable(true);
        cmbAdjCredit.addActionListener(e -> showBalances());
        txtAdjDesc = new JTextField(35);
        lblAdjBalances = new JLabel();

        // ----- Step 3: date and amount -----
        txtAdjDate = new JTextField(LocalDate.now().toString(), 35);
        txtAdjAmount = new JTextField(35);

        JButton btnPost = new JButton("Post Adjustment");
        JButton btnSaveRule = new JButton("Save as Recurring Rule");
        btnPost.addActionListener(e -> postAdjustment());
        btnSaveRule.addActionListener(e -> saveRule());
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        btns.add(btnPost);
        btns.add(Box.createHorizontalStrut(10));
        btns.add(btnSaveRule);

        // ----- Put the form together -----
        JPanel form = new JPanel(new GridBagLayout());
        addStepTitle(form, 0, "STEP 1: What do you want to adjust?");
        addField(form, 1, "Adjustment:", cmbTemplate);
        addField(form, 2, "Tip:", lblAdjTip);
        addStepTitle(form, 3, "STEP 2: Check the entry");
        addField(form, 4, "Debit:", cmbAdjDebit);
        addField(form, 5, "Credit:", cmbAdjCredit);
        addField(form, 6, "Description:", txtAdjDesc);
        addField(form, 7, "Current balances:", lblAdjBalances);
        addStepTitle(form, 8, "STEP 3: Enter the date and amount, then post");
        addField(form, 9, "Date (YYYY-MM-DD):", txtAdjDate);
        addField(form, 10, "Amount:", txtAdjAmount);
        addFormButton(form, 11, btns);
        content.add(leftAlign(form), BorderLayout.NORTH);

        // ----- Recurring rules (bottom part) -----
        JLabel lblRules = new JLabel("RECURRING RULES  (adjustments that repeat every period, "
                + "posted using the date in Step 3)");
        lblRules.setFont(new Font("Arial", Font.BOLD, 13));
        rulesModel = makeModel(new String[]{"Adjustment", "Debit", "Credit", "Amount", "Description"});
        tblRules = makeTable(rulesModel, new int[]{250, 180, 200, 110, 350}, -1);

        JButton btnApply = new JButton("Post All Rules");
        JButton btnDelRule = new JButton("Delete Selected Rule");
        btnApply.addActionListener(e -> applyRules());
        btnDelRule.addActionListener(e -> deleteRule());
        JPanel rbtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 6));
        rbtns.add(btnApply);
        rbtns.add(Box.createHorizontalStrut(10));
        rbtns.add(btnDelRule);

        JPanel rulesPanel = new JPanel(new BorderLayout(4, 4));
        rulesPanel.add(lblRules, BorderLayout.NORTH);
        rulesPanel.add(new JScrollPane(tblRules), BorderLayout.CENTER);
        rulesPanel.add(rbtns, BorderLayout.SOUTH);
        content.add(rulesPanel, BorderLayout.CENTER);

        applyTemplate(); // fill the form with the first adjustment
    }

    // Adds a bold "STEP" title row to the form
    void addStepTitle(JPanel form, int row, String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(new Font("Arial", Font.BOLD, 13));
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.gridy = row;
        g.gridwidth = 2;
        g.anchor = GridBagConstraints.WEST;
        g.insets = new Insets(row == 0 ? 0 : 10, 4, 2, 4);
        form.add(lbl, g);
    }

    // ----- Refresh -----
    void refreshAdjustments() {
        fillCombo(cmbAdjDebit);
        fillCombo(cmbAdjCredit);
        showBalances();
        rulesModel.setRowCount(0);
        for (Rule r : rules) {
            rulesModel.addRow(new Object[]{r.template, r.debit, r.credit, fmt(r.amount), r.description});
        }
    }

    // Shows the current balance of the debit and credit accounts (Step 2)
    void showBalances() {
        if (loading || lblAdjBalances == null) return;
        String debit = comboText(cmbAdjDebit);
        String credit = comboText(cmbAdjCredit);
        lblAdjBalances.setText(balanceText(debit) + "     |     " + balanceText(credit));
    }

    // "Supplies = 5,000.00"  or  "Supplies = (new account)"
    String balanceText(String name) {
        if (name.isEmpty()) return "-";
        Account acc = findAccount(name);
        if (acc == null) return name + " = (new account)";
        return acc.name + " = " + money(accountBalance(acc));
    }

    // ----- Actions -----

    // Step 1: fills in the accounts, description and tip of the chosen adjustment
    void applyTemplate() {
        int i = cmbTemplate.getSelectedIndex();
        if (i < 0) return;
        String[] t = TEMPLATES[i];
        cmbAdjDebit.setSelectedItem(t[1]);
        cmbAdjCredit.setSelectedItem(t[3]);
        txtAdjDesc.setText(t[5]);
        lblAdjTip.setText("<html><div style='width:420px'>" + t[6] + "</div></html>");

        // The accounts can only be changed for "Custom adjustment"
        boolean custom = t[1].isEmpty();
        cmbAdjDebit.setEnabled(custom);
        cmbAdjCredit.setEnabled(custom);
        showBalances();
    }

    // Reads and checks the form. Returns a Rule (no date yet) or null if something is wrong.
    Rule readAdjustmentForm() {
        String date = txtAdjDate.getText().trim();
        String desc = txtAdjDesc.getText().trim();
        String debit = comboText(cmbAdjDebit);
        String credit = comboText(cmbAdjCredit);
        double amount = checkEntry(date, desc, debit, credit, txtAdjAmount.getText());
        if (amount < 0) return null;

        Rule r = new Rule();
        r.template = (String) cmbTemplate.getSelectedItem();
        r.debit = debit;
        r.credit = credit;
        r.amount = amount;
        r.description = desc;
        return r;
    }

    // Returns the type of an account used in the templates
    // (example: "Bad Debts Expense" -> "Expense"), or null if it's not in any template
    String templateType(String name) {
        for (String[] t : TEMPLATES) {
            if (t[1].equalsIgnoreCase(name)) return t[2];
            if (t[3].equalsIgnoreCase(name)) return t[4];
        }
        return null;
    }

    // Finds the account, or creates it if it's a template account that doesn't exist yet
    Account getOrCreateAccount(String name) {
        Account acc = findAccount(name);
        if (acc == null) {
            acc = new Account(name.trim(), templateType(name));
            accounts.add(acc);
            log("Auto-created account: " + acc.name + " (" + acc.type + ")");
        }
        return acc;
    }

    // Posts one adjusting entry. Returns an error message, or null if OK.
    String postEntry(Rule r, String date) {
        if (r.debit.equalsIgnoreCase(r.credit)) {
            return "Debit and credit accounts must be different.";
        }
        // Check BOTH accounts first, so we don't create one and then stop
        if (findAccount(r.debit) == null && templateType(r.debit) == null) {
            return "Account '" + r.debit + "' doesn't exist. Add it in the Accounts tab first.";
        }
        if (findAccount(r.credit) == null && templateType(r.credit) == null) {
            return "Account '" + r.credit + "' doesn't exist. Add it in the Accounts tab first.";
        }
        Account dAcc = getOrCreateAccount(r.debit);
        Account cAcc = getOrCreateAccount(r.credit);

        transactions.add(new Transaction(nextId(), "adjusting", "System (Adjusting)", date,
                r.description, dAcc.name, cAcc.name, r.amount));
        log("Posted adjustment: Dr " + dAcc.name + " / Cr " + cAcc.name + " = " + r.amount);
        return null;
    }

    // "Post Adjustment" button
    void postAdjustment() {
        Rule r = readAdjustmentForm();
        if (r == null) return;
        String err = postEntry(r, txtAdjDate.getText().trim());
        if (err != null) {
            warn("Cannot post", err);
            return;
        }
        saveData();
        txtAdjAmount.setText("");
        refreshAll();
        info("Posted", "Adjusting entry posted:\n\n"
                + "   Debit   " + r.debit + "   " + fmt(r.amount) + "\n"
                + "   Credit  " + r.credit + "   " + fmt(r.amount) + "\n\n"
                + "You can see it in the Adjustments columns of the Worksheet.");
    }

    // "Save as Recurring Rule" button
    void saveRule() {
        Rule r = readAdjustmentForm();
        if (r == null) return;
        rules.add(r);
        log("Saved rule: " + r.template);
        saveData();
        refreshAll();
        info("Rule saved", "Saved as a recurring rule (it was NOT posted yet).\n"
                + "Click \"Post All Rules\" to post it.");
    }

    // "Delete Selected Rule" button
    void deleteRule() {
        int row = tblRules.getSelectedRow();
        if (row == -1) {
            warn("No selection", "Click a rule in the list first.");
            return;
        }
        rules.remove(row);
        log("Deleted rule No. " + (row + 1));
        saveData();
        refreshAll();
    }

    // "Post All Rules" button: posts every rule on the date in Step 3
    // (skips the ones already posted on that date)
    void applyRules() {
        String date = txtAdjDate.getText().trim();
        try {
            LocalDate.parse(date);
        } catch (Exception e) {
            warn("Bad date", "Enter a valid date (YYYY-MM-DD) in Step 3 first.");
            return;
        }
        if (rules.isEmpty()) {
            info("No rules", "There are no recurring rules yet.");
            return;
        }

        int posted = 0, skipped = 0;
        String errors = "";
        for (Rule r : rules) {
            if (alreadyPosted(r, date)) {
                skipped++;
            } else {
                String err = postEntry(r, date);
                if (err != null) errors += err + "\n";
                else posted++;
            }
        }
        saveData();
        refreshAll();

        String msg = "Posted " + posted + " adjusting entry(ies) dated " + date + ".";
        if (skipped > 0) msg += "\nSkipped " + skipped + " because already posted on that date.";
        if (!errors.isEmpty()) msg += "\n\nProblems:\n" + errors;
        info("Rules posted", msg);
    }

    // True if the same adjustment (date, description, accounts, amount) is already posted
    boolean alreadyPosted(Rule r, String date) {
        for (Transaction t : transactions) {
            if (t.kind.equals("adjusting") && t.date.equals(date) && t.description.equals(r.description)
                    && t.debit.equalsIgnoreCase(r.debit) && t.credit.equalsIgnoreCase(r.credit)
                    && Math.abs(t.amount - r.amount) < 0.005) {
                return true;
            }
        }
        return false;
    }

    // ======================================================================
    // [S15] TAB 6: WORKSHEET
    // ======================================================================

    // ----- Build -----
    void buildWorksheetPage() {
        JPanel content = makePage("Worksheet",
                "The 12-column worksheet, built automatically from your entries. Net income is pulled into the "
                        + "Owner's Equity columns, and ending owner's equity is pulled into the Balance Sheet columns.");

        // Column widths: 230 for the account name, 110 for each of the 12 columns
        int[] widths = new int[13];
        widths[0] = 230;
        for (int i = 1; i < 13; i++) {
            widths[i] = 110;
        }
        wsModel = makeModel(WS_COLUMNS);
        JTable tblWs = makeTable(wsModel, widths, 1);
        tblWs.setAutoResizeMode(JTable.AUTO_RESIZE_OFF); // so it can scroll sideways
        content.add(new JScrollPane(tblWs), BorderLayout.CENTER);

        lblWsSummary = new JLabel();
        lblWsSummary.setFont(new Font("Arial", Font.BOLD, 13));
        content.add(lblWsSummary, BorderLayout.SOUTH);
    }

    // ----- Refresh -----
    void refreshWorksheet() {
        wsModel.setRowCount(0);
        for (int r = 0; r < wsAccounts.size(); r++) {
            addWsRow(wsAccounts.get(r).name, wsRows[r]);
        }
        addWsRow("TOTALS", totals);
        addWsRow(netIncome >= 0 ? "Net Income" : "Net Loss", niRow);
        addWsRow("Ending Owner's Equity", endRow);
        addWsRow("FINAL TOTALS", finals);

        lblWsSummary.setText((netIncome >= 0 ? "Net Income: " : "Net Loss: ") + fmt(Math.abs(netIncome))
                + "     Ending Owner's Equity: " + money(endingEquity)
                + "     Worksheet: " + (wsBalanced ? "BALANCED" : "OUT OF BALANCE"));

        // Green text if balanced, red if not
        if (wsBalanced) {
            lblWsSummary.setForeground(new Color(30, 132, 73));
        } else {
            lblWsSummary.setForeground(Color.RED);
        }
    }

    // Adds one worksheet row (zeros are left blank)
    void addWsRow(String name, double[] values) {
        Object[] row = new Object[13];
        row[0] = name;
        for (int k = 0; k < 12; k++) {
            row[k + 1] = Math.abs(values[k]) < 0.005 ? "" : fmt(values[k]);
        }
        wsModel.addRow(row);
    }

    // ======================================================================
    // [S16] REFRESH (call this after ANY change to the data)
    // ======================================================================

    void refreshAll() {
        fillCombo(cmbDebit);       // Tab 1 combo boxes
        fillCombo(cmbCredit);
        buildWorksheet();          // compute first, the tabs below use the result
        refreshLedger();           // Tab 2
        refreshAccounts();         // Tab 3
        refreshHistory();          // Tab 4
        refreshAdjustments();      // Tab 5
        refreshWorksheet();        // Tab 6
        log("All tabs refreshed");
    }

    // ======================================================================
    // [S17] MAIN (program starts here)
    // ======================================================================

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            // just use the default look
        }
        SwingUtilities.invokeLater(() -> new AccountingSystem().setVisible(true));
    }
}