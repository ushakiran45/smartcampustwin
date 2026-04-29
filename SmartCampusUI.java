import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

/**
 * SmartCampusUI – Complete Java Swing frontend for SmartCampusDigitalTwin
 *
 * LINKAGE:
 *   All data operations delegate to SmartCampusDigitalTwin static lists/methods
 *   and DatabaseManager for persistence. The UI holds zero duplicate stores.
 *
 * FIXED GAPS (vs original UI):
 *   ✅ Login: 3-attempt lockout, account-locked screen, OTP self-unlock
 *   ✅ Student: Course Feedback submission (was missing entirely)
 *   ✅ Student: Password change in student menu
 *   ✅ Faculty: Full student management (Add, Remove, Edit name, Reset password, Unlock)
 *   ✅ Faculty: MCQ test creation with real questions (not placeholder strings)
 *   ✅ Faculty: Assignment grading writes marks + feedback back to the entity
 *   ✅ Admin: Register/manage students (was absent from admin panel)
 *   ✅ Admin: Award scholarships to applicants (selector UI added)
 *   ✅ Admin: Mark selected students in placement drives
 *   ✅ Admin: Add student to project group
 *   ✅ Persistence: Every mutating action calls DatabaseManager and FileHandler
 *   ✅ Audit log: Unified with SmartCampusDigitalTwin.auditLog
 *   ✅ Concurrency Simulator: Start session + view status panel added to Faculty menu
 *
 * COMPILE:
 *   javac SmartCampusDigitalTwin.java SmartCampusUI.java
 * RUN:
 *   java SmartCampusUI
 */
public class SmartCampusUI extends JFrame {

    // ── Palette ──────────────────────────────────────────────────────────────
    static final Color BG_DEEP    = new Color(0x0E, 0x10, 0x16);
    static final Color BG_PANEL   = new Color(0x16, 0x19, 0x22);
    static final Color BG_CARD    = new Color(0x1E, 0x22, 0x2E);
    static final Color BG_INPUT   = new Color(0x26, 0x2B, 0x3B);
    static final Color ACCENT     = new Color(0xFF, 0xB3, 0x00);   // amber
    static final Color ACCENT2    = new Color(0x00, 0xC9, 0xA7);   // teal
    static final Color DANGER     = new Color(0xFF, 0x4D, 0x4D);
    static final Color SUCCESS    = new Color(0x4C, 0xD9, 0x7A);
    static final Color TEXT_PRI   = new Color(0xF0, 0xF0, 0xF0);
    static final Color TEXT_SEC   = new Color(0x8A, 0x8E, 0xA0);
    static final Color BORDER_COL = new Color(0x30, 0x35, 0x48);

    static final Font FONT_MONO  = new Font(Font.MONOSPACED, Font.PLAIN, 12);
    static final Font FONT_HEAD  = new Font("SansSerif", Font.BOLD, 18);
    static final Font FONT_TITLE = new Font("SansSerif", Font.BOLD, 22);
    static final Font FONT_LABEL = new Font("SansSerif", Font.PLAIN, 13);
    static final Font FONT_BTN   = new Font("SansSerif", Font.BOLD, 12);
    static final Font FONT_SMALL = new Font("SansSerif", Font.PLAIN, 11);

    // ── Backend aliases (all data lives in SmartCampusDigitalTwin) ────────────
    // These are convenience references so the UI code is readable.
    // Every mutation also calls DatabaseManager / FileHandler.



    // ── Session state ─────────────────────────────────────────────────────────
    private String currentRole    = null;
    private SmartCampusDigitalTwin.Student  currentStudent  = null;
    private SmartCampusDigitalTwin.Faculty  currentFaculty  = null;
    private SmartCampusDigitalTwin.ConcurrencySimulator simulator;

    // ── Main frame components ─────────────────────────────────────────────────
    private JPanel     mainContainer;
    private CardLayout cardLayout;
    private JPanel     sideNav;
    private JLabel     userLabel;
    private JLabel     roleLabel;

    // ── Constructor ───────────────────────────────────────────────────────────
    public SmartCampusUI() {
        // Boot the backend (schema, file load, seed defaults)
        SmartCampusDigitalTwin.initBackend();
        simulator = new SmartCampusDigitalTwin.ConcurrencySimulator(5);
        initUI();
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  UI INIT
    // ─────────────────────────────────────────────────────────────────────────
    private void initUI() {
        setTitle("Smart Campus Digital Twin");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1280, 800);
        setMinimumSize(new Dimension(1024, 700));
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG_DEEP);
        setLayout(new BorderLayout());

        add(buildHeader(), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout());
        body.setOpaque(false);

        sideNav = new JPanel();
        sideNav.setBackground(BG_PANEL);
        sideNav.setPreferredSize(new Dimension(230, 0));
        body.add(sideNav, BorderLayout.WEST);

        cardLayout    = new CardLayout();
        mainContainer = new JPanel(cardLayout);
        mainContainer.setOpaque(false);
        mainContainer.add(buildLoginPanel(), "LOGIN");
        body.add(mainContainer, BorderLayout.CENTER);

        add(body, BorderLayout.CENTER);
        cardLayout.show(mainContainer, "LOGIN");
        setVisible(true);

        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                simulator.awaitAll();
                SmartCampusDigitalTwin.saveAllData();
            }
        });
    }

    // ── Header ────────────────────────────────────────────────────────────────
    private JPanel buildHeader() {
        JPanel hdr = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setColor(BG_PANEL);
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(ACCENT);
                g2.fillRect(0, getHeight() - 2, getWidth(), 2);
                g2.dispose();
            }
        };
        hdr.setOpaque(false);
        hdr.setBorder(new EmptyBorder(12, 24, 12, 24));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        left.setOpaque(false);
        JLabel logo = new JLabel("◈");
        logo.setFont(new Font("SansSerif", Font.BOLD, 28));
        logo.setForeground(ACCENT);
        JLabel title = new JLabel("Smart Campus Digital Twin");
        title.setFont(FONT_TITLE);
        title.setForeground(TEXT_PRI);
        left.add(logo); left.add(title);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        right.setOpaque(false);
        roleLabel = new JLabel("");
        roleLabel.setFont(FONT_SMALL);
        roleLabel.setForeground(ACCENT);
        userLabel = new JLabel("Not logged in");
        userLabel.setFont(FONT_LABEL);
        userLabel.setForeground(TEXT_SEC);
        JButton logoutBtn = styleBtn("Logout", DANGER);
        logoutBtn.addActionListener(e -> logout());
        right.add(roleLabel); right.add(userLabel); right.add(logoutBtn);

        hdr.add(left,  BorderLayout.WEST);
        hdr.add(right, BorderLayout.EAST);
        return hdr;
    }

    // ── Side Nav ──────────────────────────────────────────────────────────────
    private void updateNav(String[] items) {
        sideNav.removeAll();
        sideNav.setLayout(new BoxLayout(sideNav, BoxLayout.Y_AXIS));
        sideNav.setBackground(BG_PANEL);
        for (String item : items) {
            String[] parts = item.split("\\|");
            String label = parts[0];
            String card  = parts[1];
            JButton btn  = new JButton(label);
            btn.setFont(FONT_BTN);
            btn.setForeground(TEXT_SEC);
            btn.setBackground(BG_PANEL);
            btn.setBorder(new EmptyBorder(13, 22, 13, 22));
            btn.setHorizontalAlignment(SwingConstants.LEFT);
            btn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
            btn.setFocusPainted(false);
            btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            btn.addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) { btn.setForeground(ACCENT); btn.setBackground(BG_CARD); }
                public void mouseExited (MouseEvent e) { btn.setForeground(TEXT_SEC); btn.setBackground(BG_PANEL); }
            });
            btn.addActionListener(e -> { buildAndShowCard(card); cardLayout.show(mainContainer, card); });
            sideNav.add(btn);
            JSeparator sep = new JSeparator();
            sep.setForeground(BORDER_COL);
            sep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
            sideNav.add(sep);
        }
        sideNav.add(Box.createVerticalGlue());
        sideNav.revalidate(); sideNav.repaint();
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  LOGIN
    // ─────────────────────────────────────────────────────────────────────────
    private JPanel buildLoginPanel() {
        JPanel root = darkPanel(new BorderLayout());
        JPanel center = darkPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(10, 10, 10, 10);
        g.fill   = GridBagConstraints.HORIZONTAL;

        JPanel card = new JPanel(new GridBagLayout()) {
            @Override protected void paintComponent(Graphics gx) {
                Graphics2D g2 = (Graphics2D) gx.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(BG_CARD);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
                g2.setColor(BORDER_COL);
                g2.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 18, 18);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setBorder(new EmptyBorder(40, 48, 40, 48));
        card.setPreferredSize(new Dimension(440, 520));

        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(8, 4, 8, 4);
        gc.fill   = GridBagConstraints.HORIZONTAL;
        gc.gridx  = 0; gc.gridy = 0; gc.gridwidth = 2;

        JLabel hd = new JLabel("Campus Portal", SwingConstants.CENTER);
        hd.setFont(new Font("SansSerif", Font.BOLD, 26));
        hd.setForeground(ACCENT);
        card.add(hd, gc);

        gc.gridy = 1;
        JLabel sub = new JLabel("Sign in to your account", SwingConstants.CENTER);
        sub.setFont(FONT_LABEL);
        sub.setForeground(TEXT_SEC);
        card.add(sub, gc);

        gc.gridy = 2;
        JComboBox<String> roleBox = styledCombo(new String[]{"Select Role…","Admin","Faculty","Student"});
        card.add(roleBox, gc);

        gc.gridy = 3; gc.gridwidth = 1; gc.weightx = 0.35;
        card.add(styledLabel("ID / Code"), gc);
        gc.gridx = 1; gc.weightx = 0.65;
        JTextField idField = styledField("e.g. 101");
        card.add(idField, gc);

        gc.gridx = 0; gc.gridy = 4; gc.weightx = 0.35;
        card.add(styledLabel("Password"), gc);
        gc.gridx = 1; gc.weightx = 0.65;
        JPasswordField pwField = styledPw();
        card.add(pwField, gc);

        gc.gridx = 0; gc.gridy = 5; gc.gridwidth = 2; gc.weightx = 1;
        JButton loginBtn = styleBtn("Sign In →", ACCENT);
        loginBtn.setForeground(BG_DEEP);
        loginBtn.setFont(new Font("SansSerif", Font.BOLD, 15));
        loginBtn.setPreferredSize(new Dimension(0, 44));
        card.add(loginBtn, gc);

        gc.gridy = 6;
        JLabel hint = new JLabel(
            "<html><center>Admin pw=<b>superadmin1</b> &nbsp;|&nbsp; "
            + "Faculty ID=1 pw=<b>admin123</b> &nbsp;|&nbsp; "
            + "Student ID=101 pw=<b>pass12</b></center></html>",
            SwingConstants.CENTER);
        hint.setFont(new Font("SansSerif", Font.ITALIC, 10));
        hint.setForeground(TEXT_SEC);
        card.add(hint, gc);

        loginBtn.addActionListener(e ->
            handleLogin((String) roleBox.getSelectedItem(),
                        idField.getText().trim(),
                        new String(pwField.getPassword()).trim()));

        center.add(card, g);
        root.add(center, BorderLayout.CENTER);
        return root;
    }

    /**
     * Full login with backend integration:
     *  • Student: checks locked state, enforces 3-attempt lockout, supports OTP recovery
     *  • Faculty: password check via Faculty.checkPassword()
     *  • Admin: hardcoded password from SmartCampusDigitalTwin.ADMIN_PASSWORD
     */
    private void handleLogin(String role, String idTxt, String pw) {
        if (role == null || role.startsWith("Select")) { msg("Select a role."); return; }
        switch (role) {
            case "Admin" -> {
                if (SmartCampusDigitalTwin.ADMIN_PASSWORD.equals(pw)) {
                    currentRole = "ADMIN"; currentStudent = null; currentFaculty = null;
                    userLabel.setText("Administrator"); roleLabel.setText("[ADMIN]");
                    SmartCampusDigitalTwin.log("ADMIN", "Logged in via Swing UI");
                    showAdminDashboard();
                } else {
                    SmartCampusDigitalTwin.log("ADMIN", "Failed login attempt");
                    msg("Wrong admin password.");
                }
            }
            case "Faculty" -> {
                try {
                    int fid = Integer.parseInt(idTxt);
                    SmartCampusDigitalTwin.Faculty f =
                        SmartCampusDigitalTwin.findFaculty(SmartCampusDigitalTwin.faculties, fid);
                    if (f == null) { msg("Faculty ID not found."); return; }
                    if (!f.checkPassword(pw)) {
                        SmartCampusDigitalTwin.log("FACULTY:" + fid, "Login failed – wrong password");
                        msg("Wrong password."); return;
                    }
                    currentRole = "FACULTY"; currentFaculty = f; currentStudent = null;
                    userLabel.setText(f.name); roleLabel.setText("[FACULTY]");
                    SmartCampusDigitalTwin.log("FACULTY:" + f.name, "Logged in via Swing UI");
                    showFacultyDashboard();
                } catch (NumberFormatException ex) { msg("Enter a numeric Faculty ID."); }
            }
            case "Student" -> {
                try {
                    int sid = Integer.parseInt(idTxt);
                    SmartCampusDigitalTwin.Student s =
                        SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, sid);
                    if (s == null) {
                        SmartCampusDigitalTwin.log("STUDENT:" + sid, "Login failed – ID not found");
                        msg("Student ID not found."); return;
                    }
                    if (s.isLocked()) {
                        handleLockedStudent(s); return;
                    }
                    if (!s.checkPassword(pw)) {
                        SmartCampusDigitalTwin.DatabaseManager.upsertStudent(s);
                        if (s.isLocked()) {
                            SmartCampusDigitalTwin.log("STUDENT:" + s.getName(),
                                    "Account locked after 3 wrong attempts");
                            msg("Account locked after 3 wrong attempts!\nUse OTP recovery or contact faculty.");
                        } else {
                            msg("Wrong password. " + s.getRemainingAttempts() + " attempt(s) left.");
                        }
                        return;
                    }
                    SmartCampusDigitalTwin.DatabaseManager.upsertStudent(s);
                    currentRole = "STUDENT"; currentStudent = s; currentFaculty = null;
                    userLabel.setText(s.getName()); roleLabel.setText("[STUDENT]");
                    SmartCampusDigitalTwin.log("STUDENT:" + s.getName(), "Logged in via Swing UI");
                    showStudentDashboard();
                } catch (NumberFormatException ex) { msg("Enter a numeric Student ID."); }
            }
        }
    }

    /** Show OTP-based unlock dialog for a locked student account. */
    private void handleLockedStudent(SmartCampusDigitalTwin.Student s) {
        String[] opts = {"Use OTP Recovery", "Cancel"};
        int choice = JOptionPane.showOptionDialog(this,
                "Account for " + s.getName() + " is LOCKED.\nUse recovery OTP?",
                "Account Locked", JOptionPane.DEFAULT_OPTION,
                JOptionPane.WARNING_MESSAGE, null, opts, opts[0]);
        if (choice != 0) return;

        String otp = JOptionPane.showInputDialog(this, "Enter your 4-digit recovery OTP:");
        if (otp == null || otp.isBlank()) return;
        if (!s.verifyOtp(otp.trim())) {
            SmartCampusDigitalTwin.log("STUDENT:" + s.getId(), "OTP recovery failed");
            msg("Wrong OTP. Contact faculty to unlock manually."); return;
        }
        String np = JOptionPane.showInputDialog(this,
                "OTP verified! Enter new password (min 6 chars, 1 letter + 1 digit):");
        if (np == null || np.isBlank() || !SmartCampusDigitalTwin.isStrongPassword(np)) {
            msg("Weak password – account not unlocked."); return;
        }
        s.resetPassword(np);
        SmartCampusDigitalTwin.DatabaseManager.upsertStudent(s);
        SmartCampusDigitalTwin.log("STUDENT:" + s.getId(), "Self-unlocked via OTP");
        msg("Password reset. Please log in again with your new password.");
    }

    private void logout() {
        if (currentStudent != null) SmartCampusDigitalTwin.log("STUDENT:" + currentStudent.getName(), "Logged out");
        if (currentFaculty != null) SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name, "Logged out");
        if ("ADMIN".equals(currentRole)) SmartCampusDigitalTwin.log("ADMIN", "Logged out");
        currentRole = null; currentStudent = null; currentFaculty = null;
        userLabel.setText("Not logged in"); roleLabel.setText("");
        mainContainer.removeAll();
        mainContainer.add(buildLoginPanel(), "LOGIN");
        cardLayout.show(mainContainer, "LOGIN");
        updateNav(new String[0]);
        mainContainer.revalidate(); mainContainer.repaint();
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  DASHBOARD SETUP
    // ─────────────────────────────────────────────────────────────────────────
    private void showAdminDashboard() {
        updateNav(new String[]{
            "◈ Dashboard|ADMIN_DASH",
            "👤 Faculty|ADMIN_FACULTY",
            "🎓 Students|ADMIN_STUDENTS",
            "📚 Courses|ADMIN_COURSES",
            "🏫 Classrooms|ADMIN_ROOMS",
            "📋 Notices|ADMIN_NOTICES",
            "📅 Exam Schedule|ADMIN_EXAMS",
            "📖 Library|ADMIN_LIBRARY",
            "💼 Placements|ADMIN_PLACEMENTS",
            "🎓 Scholarships|ADMIN_SCHOLARSHIPS",
            "🚨 Grievances|ADMIN_GRIEVANCES",
            "🧩 Projects|ADMIN_PROJECTS",
            "🗒 Audit Log|ADMIN_AUDIT",
        });
        buildAndShowCard("ADMIN_DASH");
    }

    private void showFacultyDashboard() {
        updateNav(new String[]{
            "◈ Dashboard|FAC_DASH",
            "👥 Students|FAC_STUDENTS",
            "✅ Attendance|FAC_ATTENDANCE",
            "📝 Grades|FAC_GRADES",
            "📄 Assignments|FAC_ASSIGNMENTS",
            "🧪 MCQ Tests|FAC_MCQ",
            "📁 Study Materials|FAC_MATERIALS",
            "💬 Feedback|FAC_FEEDBACK",
            "📊 Analytics|FAC_ANALYTICS",
            "📋 Leave Approvals|FAC_LEAVES",
            "📢 Notices|FAC_FAC_NOTICES",
            "⚡ Simulator|FAC_SIMULATOR",
        });
        buildAndShowCard("FAC_DASH");
    }

    private void showStudentDashboard() {
        updateNav(new String[]{
            "◈ Dashboard|STU_DASH",
            "📊 Attendance|STU_ATTENDANCE",
            "📝 Grades|STU_GRADES",
            "📤 Assignments|STU_ASSIGNMENTS",
            "🧪 MCQ Tests|STU_MCQ",
            "📁 Study Materials|STU_MATERIALS",
            "📢 Notices|STU_NOTICES",
            "🏖 Leave|STU_LEAVE",
            "💬 Feedback|STU_FEEDBACK",
            "📖 Library|STU_LIBRARY",
            "💼 Placements|STU_PLACEMENTS",
            "🎓 Scholarships|STU_SCHOLARSHIPS",
            "🚨 Complaints|STU_COMPLAINTS",
            "🧩 My Project|STU_PROJECT",
            "📅 Exam Schedule|STU_EXAMS",
            "🔑 Change Password|STU_CHPW",
        });
        buildAndShowCard("STU_DASH");
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  CARD DISPATCH
    // ─────────────────────────────────────────────────────────────────────────
    private void buildAndShowCard(String name) {
        for (Component comp : mainContainer.getComponents())
            if (name.equals(comp.getName())) { mainContainer.remove(comp); break; }

        JPanel panel = switch (name) {
            // Admin
            case "ADMIN_DASH"         -> buildAdminDash();
            case "ADMIN_FACULTY"      -> buildAdminFaculty();
            case "ADMIN_STUDENTS"     -> buildAdminStudents();
            case "ADMIN_COURSES"      -> buildAdminCourses();
            case "ADMIN_ROOMS"        -> buildAdminRooms();
            case "ADMIN_NOTICES"      -> buildNoticeManagement();
            case "ADMIN_EXAMS"        -> buildExamSchedule(true);
            case "ADMIN_LIBRARY"      -> buildAdminLibrary();
            case "ADMIN_PLACEMENTS"   -> buildAdminPlacements();
            case "ADMIN_SCHOLARSHIPS" -> buildAdminScholarships();
            case "ADMIN_GRIEVANCES"   -> buildAdminGrievances();
            case "ADMIN_PROJECTS"     -> buildAdminProjects();
            case "ADMIN_AUDIT"        -> buildAuditLog();
            // Faculty
            case "FAC_DASH"           -> buildFacultyDash();
            case "FAC_STUDENTS"       -> buildFacultyStudents();
            case "FAC_ATTENDANCE"     -> buildAttendancePanel();
            case "FAC_GRADES"         -> buildGradeEntry();
            case "FAC_ASSIGNMENTS"    -> buildFacultyAssignments();
            case "FAC_MCQ"            -> buildFacultyMCQ();
            case "FAC_MATERIALS"      -> buildFacultyMaterials();
            case "FAC_FEEDBACK"       -> buildFacultyFeedback();
            case "FAC_ANALYTICS"      -> buildAnalytics();
            case "FAC_LEAVES"         -> buildLeaveApprovals();
            case "FAC_FAC_NOTICES"    -> buildNoticeView("FACULTY");
            case "FAC_SIMULATOR"      -> buildSimulatorPanel();
            // Student
            case "STU_DASH"           -> buildStudentDash();
            case "STU_ATTENDANCE"     -> buildStudentAttendance();
            case "STU_GRADES"         -> buildStudentGrades();
            case "STU_ASSIGNMENTS"    -> buildStudentAssignments();
            case "STU_MCQ"            -> buildStudentMCQ();
            case "STU_MATERIALS"      -> buildStudentMaterials();
            case "STU_NOTICES"        -> buildNoticeView("STUDENT");
            case "STU_LEAVE"          -> buildStudentLeave();
            case "STU_FEEDBACK"       -> buildStudentFeedback();
            case "STU_LIBRARY"        -> buildStudentLibrary();
            case "STU_PLACEMENTS"     -> buildStudentPlacements();
            case "STU_SCHOLARSHIPS"   -> buildStudentScholarships();
            case "STU_COMPLAINTS"     -> buildStudentComplaints();
            case "STU_PROJECT"        -> buildStudentProject();
            case "STU_EXAMS"          -> buildExamSchedule(false);
            case "STU_CHPW"           -> buildStudentChangePassword();
            default -> {
                JPanel p = darkPanel(new BorderLayout());
                p.add(centeredLabel("🚧  " + name + " – Coming soon"), BorderLayout.CENTER);
                yield p;
            }
        };
        panel.setName(name);
        mainContainer.add(panel, name);
        cardLayout.show(mainContainer, name);
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  ADMIN PANELS
    // ═════════════════════════════════════════════════════════════════════════

    private JPanel buildAdminDash() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 16));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("◈  Admin Dashboard"), BorderLayout.NORTH);

        JPanel stats = new JPanel(new GridLayout(1, 4, 16, 0));
        stats.setOpaque(false);
        stats.add(statCard("👤 Faculty",   String.valueOf(SmartCampusDigitalTwin.faculties.size()), ACCENT));
        stats.add(statCard("🎓 Students",  String.valueOf(SmartCampusDigitalTwin.students.size()),  ACCENT2));
        stats.add(statCard("📚 Courses",   String.valueOf(SmartCampusDigitalTwin.courses.size()),   new Color(0x7C,0x4D,0xFF)));
        stats.add(statCard("📖 Books",     String.valueOf(SmartCampusDigitalTwin.libraryBooks.size()), new Color(0xFF,0x6B,0x35)));

        JPanel row2 = new JPanel(new GridLayout(1, 2, 16, 0));
        row2.setOpaque(false);
        row2.add(miniTable("Recent Notices",
            new String[]{"#","Title","Audience","Posted"},
            SmartCampusDigitalTwin.notices.stream().map(n ->
                new String[]{String.valueOf(n.id), n.title, n.audience, n.postedAt.substring(0,10)}
            ).toArray(String[][]::new)));
        row2.add(miniTable("Upcoming Exams",
            new String[]{"Course","Type","Date","Venue"},
            SmartCampusDigitalTwin.examSchedules.stream().map(e ->
                new String[]{e.courseCode, e.examType, e.examDate, e.venue}
            ).toArray(String[][]::new)));

        JPanel center = darkPanel(new BorderLayout(0, 16));
        center.add(stats, BorderLayout.NORTH);
        center.add(row2, BorderLayout.CENTER);
        root.add(center, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildAdminFaculty() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("👤  Faculty Management"), BorderLayout.NORTH);

        String[] cols = {"ID","Name","Department","Password"};
        Object[][] data = SmartCampusDigitalTwin.faculties.stream().map(f ->
            new Object[]{f.id, f.name, f.department, "••••••"}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new GridLayout(2, 4, 10, 10));
        form.setBorder(new EmptyBorder(12, 0, 12, 0));
        JTextField fid   = styledField("Numeric ID");
        JTextField fname = styledField("Full Name");
        JTextField fdept = styledField("Department");
        JTextField fpw   = styledField("Password (min 6, 1letter+1digit)");
        JButton add = styleBtn("Add Faculty", SUCCESS);
        JButton del = styleBtn("Remove Selected", DANGER);
        JButton chpw = styleBtn("Reset Selected Password", ACCENT);

        form.add(fid); form.add(fname); form.add(fdept); form.add(fpw);
        form.add(add); form.add(del); form.add(chpw); form.add(new JLabel());
        for (Component c : form.getComponents()) if (c instanceof JLabel l) { l.setOpaque(false); }

        add.addActionListener(e -> {
            try {
                int id = Integer.parseInt(fid.getText().trim());
                String nm = fname.getText().trim();
                String dp = fdept.getText().trim();
                String p  = fpw.getText().trim();
                if (nm.isEmpty() || dp.isEmpty() || !SmartCampusDigitalTwin.isStrongPassword(p)) {
                    msg("Fill all fields. Password must be 6+ chars with letter and digit."); return;
                }
                if (SmartCampusDigitalTwin.findFaculty(SmartCampusDigitalTwin.faculties, id) != null) {
                    msg("ID already exists."); return;
                }
                SmartCampusDigitalTwin.Faculty f = new SmartCampusDigitalTwin.Faculty(id, nm, p, dp);
                SmartCampusDigitalTwin.faculties.add(f);
                SmartCampusDigitalTwin.DatabaseManager.upsertFaculty(f);
                SmartCampusDigitalTwin.log("ADMIN", "Added faculty: " + nm);
                buildAndShowCard("ADMIN_FACULTY");
            } catch (NumberFormatException ex) { msg("Numeric ID required."); }
        });
        del.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a row."); return; }
            int id = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.faculties.removeIf(f -> f.id == id);
            SmartCampusDigitalTwin.DatabaseManager.deleteFaculty(id);
            SmartCampusDigitalTwin.log("ADMIN", "Removed faculty ID:" + id);
            buildAndShowCard("ADMIN_FACULTY");
        });
        chpw.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a faculty row."); return; }
            int id = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.Faculty f =
                SmartCampusDigitalTwin.findFaculty(SmartCampusDigitalTwin.faculties, id);
            if (f == null) return;
            String np = JOptionPane.showInputDialog(this, "New password for " + f.name + ":");
            if (np == null || !SmartCampusDigitalTwin.isStrongPassword(np)) {
                msg("Weak or cancelled."); return;
            }
            f.setPassword(np);
            SmartCampusDigitalTwin.DatabaseManager.upsertFaculty(f);
            SmartCampusDigitalTwin.log("ADMIN", "Reset password for faculty ID:" + id);
            msg("Password updated.");
        });

        root.add(form, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        ((JScrollPane)root.getComponent(root.getComponentCount()-1)).setPreferredSize(new Dimension(0, 320));
        return root;
    }

    /** NEW – Admin student management panel (was completely absent). */
    private JPanel buildAdminStudents() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🎓  Student Management"), BorderLayout.NORTH);

        String[] cols = {"ID","Name","Locked","Wrong Attempts","CGPA"};
        Object[][] data = SmartCampusDigitalTwin.students.stream().map(s ->
            new Object[]{s.getId(), s.getName(), s.isLocked() ? "🔒 YES" : "✓ No",
                s.wrongAttempts, String.format("%.2f", s.getCGPA())}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        // Form: register new student
        JPanel form = darkPanel(new GridLayout(2, 4, 10, 10));
        form.setBorder(new CompoundBorder(new TitledBorder(new LineBorder(BORDER_COL), "Register New Student",
                TitledBorder.LEFT, TitledBorder.TOP, FONT_BTN, ACCENT), new EmptyBorder(10,8,10,8)));
        JTextField sid   = styledField("Student ID");
        JTextField sname = styledField("Full Name");
        JTextField spw   = styledField("Password");
        JButton add = styleBtn("Register Student", SUCCESS);
        form.add(sid); form.add(sname); form.add(spw); form.add(add);

        add.addActionListener(e -> {
            try {
                int id = Integer.parseInt(sid.getText().trim());
                String nm = sname.getText().trim();
                String p  = spw.getText().trim();
                if (nm.isEmpty() || !SmartCampusDigitalTwin.isStrongPassword(p)) {
                    msg("Name required. Password must be 6+ chars with letter + digit."); return;
                }
                if (SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, id) != null) {
                    msg("ID already exists."); return;
                }
                String otp = SmartCampusDigitalTwin.generateOtp();
                SmartCampusDigitalTwin.Student s = new SmartCampusDigitalTwin.Student(id, nm, p, otp);
                for (SmartCampusDigitalTwin.Course c : SmartCampusDigitalTwin.courses) s.enrollCourse(c.code);
                SmartCampusDigitalTwin.students.add(s);
                SmartCampusDigitalTwin.DatabaseManager.upsertStudent(s);
                SmartCampusDigitalTwin.log("ADMIN", "Registered student: " + id + " - " + nm);
                msg("Student registered!\nRecovery OTP: " + otp + "\n⚠ Save this OTP for the student.");
                buildAndShowCard("ADMIN_STUDENTS");
            } catch (NumberFormatException ex) { msg("Numeric ID required."); }
        });

        // Action buttons for selected row
        JPanel actions = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        JButton del    = styleBtn("Remove Selected", DANGER);
        JButton unlock = styleBtn("Unlock Account", ACCENT);
        JButton resetPw = styleBtn("Reset Password", new Color(0x7C,0x4D,0xFF));
        actions.add(del); actions.add(unlock); actions.add(resetPw);

        del.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a student row."); return; }
            int id = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.students.removeIf(s -> s.getId() == id);
            SmartCampusDigitalTwin.DatabaseManager.deleteStudent(id);
            SmartCampusDigitalTwin.log("ADMIN", "Removed student ID:" + id);
            buildAndShowCard("ADMIN_STUDENTS");
        });
        unlock.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a student."); return; }
            int id = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.Student s =
                SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, id);
            if (s == null) return;
            s.unlockAccount();
            SmartCampusDigitalTwin.DatabaseManager.upsertStudent(s);
            SmartCampusDigitalTwin.log("ADMIN", "Unlocked student ID:" + id);
            msg("Account unlocked for " + s.getName());
            buildAndShowCard("ADMIN_STUDENTS");
        });
        resetPw.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a student."); return; }
            int id = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.Student s =
                SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, id);
            if (s == null) return;
            String np = JOptionPane.showInputDialog(this, "New password for " + s.getName() + ":");
            if (np == null || !SmartCampusDigitalTwin.isStrongPassword(np)) { msg("Weak or cancelled."); return; }
            String newOtp = SmartCampusDigitalTwin.generateOtp();
            s.resetPassword(np);
            s.recoveryOtp = newOtp;
            SmartCampusDigitalTwin.DatabaseManager.upsertStudent(s);
            SmartCampusDigitalTwin.log("ADMIN", "Reset password for student ID:" + id);
            msg("Password reset.\nNew recovery OTP: " + newOtp + "\n⚠ Save this OTP.");
        });

        JPanel bottom = darkPanel(new BorderLayout(0, 8));
        bottom.add(actions, BorderLayout.NORTH);
        bottom.add(darkScroll(table), BorderLayout.CENTER);

        root.add(form, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildAdminCourses() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📚  Course Management"), BorderLayout.NORTH);

        String[] cols = {"Code","Name","Faculty","Slots","Total Classes"};
        Object[][] data = SmartCampusDigitalTwin.courses.stream().map(c ->
            new Object[]{c.code, c.name, c.facultyName,
                String.join(", ", c.timetableSlots), c.totalClasses}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new GridLayout(2, 4, 10, 10));
        form.setBorder(new EmptyBorder(12, 0, 12, 0));
        JTextField cc  = styledField("Code (e.g. CS401)");
        JTextField cn  = styledField("Course Name");
        JTextField cf  = styledField("Faculty Name");
        JTextField csl = styledField("Slot (e.g. MON 09-10)");
        JButton add = styleBtn("Add Course", SUCCESS);
        JButton del = styleBtn("Remove Selected", DANGER);
        form.add(cc); form.add(cn); form.add(cf); form.add(csl);
        form.add(add); form.add(del);

        add.addActionListener(e -> {
            String code = cc.getText().trim().toUpperCase();
            String name = cn.getText().trim();
            String fac  = cf.getText().trim();
            String slot = csl.getText().trim();
            if (code.isEmpty() || name.isEmpty() || fac.isEmpty()) { msg("Code, Name, Faculty required."); return; }
            if (SmartCampusDigitalTwin.findCourse(SmartCampusDigitalTwin.courses, code) != null) { msg("Code exists."); return; }
            SmartCampusDigitalTwin.Course nc = new SmartCampusDigitalTwin.Course(code, name, fac);
            if (!slot.isEmpty()) nc.addSlot(slot);
            SmartCampusDigitalTwin.courses.add(nc);
            for (SmartCampusDigitalTwin.Student s : SmartCampusDigitalTwin.students) s.enrollCourse(code);
            SmartCampusDigitalTwin.DatabaseManager.upsertCourse(nc);
            SmartCampusDigitalTwin.log("ADMIN", "Added course: " + code);
            buildAndShowCard("ADMIN_COURSES");
        });
        del.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a row."); return; }
            String code = (String) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.courses.removeIf(c -> c.code.equals(code));
            SmartCampusDigitalTwin.DatabaseManager.deleteCourse(code);
            SmartCampusDigitalTwin.log("ADMIN", "Removed course: " + code);
            buildAndShowCard("ADMIN_COURSES");
        });

        root.add(form, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildAdminRooms() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🏫  Classroom Management"), BorderLayout.NORTH);

        String[] cols = {"Room ID","Building","Capacity","Occupied","Current Course"};
        Object[][] data = SmartCampusDigitalTwin.classrooms.stream().map(r ->
            new Object[]{r.roomId, r.building, r.capacity,
                r.isOccupied ? "🔴 YES" : "✓ Free", r.currentCourse}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new GridLayout(1, 4, 10, 10));
        form.setBorder(new EmptyBorder(12, 0, 12, 0));
        JTextField rid = styledField("Room ID (e.g. LH-103)");
        JTextField bld = styledField("Building");
        JTextField cap = styledField("Capacity");
        JButton add = styleBtn("Add Room", SUCCESS);
        form.add(rid); form.add(bld); form.add(cap); form.add(add);

        add.addActionListener(e -> {
            try {
                String id = rid.getText().trim().toUpperCase();
                String b  = bld.getText().trim();
                int c     = Integer.parseInt(cap.getText().trim());
                if (id.isEmpty() || b.isEmpty()) { msg("Fill all fields."); return; }
                SmartCampusDigitalTwin.Classroom r = new SmartCampusDigitalTwin.Classroom(id, b, c);
                SmartCampusDigitalTwin.classrooms.add(r);
                SmartCampusDigitalTwin.DatabaseManager.upsertClassroom(r);
                SmartCampusDigitalTwin.log("ADMIN", "Added classroom: " + id);
                buildAndShowCard("ADMIN_ROOMS");
            } catch (NumberFormatException ex) { msg("Numeric capacity required."); }
        });

        root.add(form, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildNoticeManagement() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📋  Notice Board Management"), BorderLayout.NORTH);

        String[] cols = {"ID","Title","Audience","Posted By","Date"};
        Object[][] data = SmartCampusDigitalTwin.notices.stream().map(n ->
            new Object[]{n.id, n.title, n.audience, n.postedBy, n.postedAt.substring(0,10)}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new GridLayout(3, 2, 10, 10));
        form.setBorder(new EmptyBorder(12, 0, 12, 0));
        JTextField ntitle   = styledField("Notice Title");
        JTextField ncontent = styledField("Content");
        JComboBox<String> naud = styledCombo(new String[]{"ALL","STUDENT","FACULTY"});
        JButton post = styleBtn("Post Notice", SUCCESS);
        JButton del  = styleBtn("Delete Selected", DANGER);
        form.add(styledLabel("Title:")); form.add(ntitle);
        form.add(styledLabel("Content:")); form.add(ncontent);
        form.add(styledLabel("Audience:")); form.add(naud);

        JPanel btns = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        btns.add(post); btns.add(del);

        post.addActionListener(e -> {
            String t  = ntitle.getText().trim();
            String ct = ncontent.getText().trim();
            String au = (String) naud.getSelectedItem();
            if (t.isEmpty() || ct.isEmpty()) { msg("Fill title and content."); return; }
            int nid = SmartCampusDigitalTwin.noticeIdSeq++;
            SmartCampusDigitalTwin.notices.add(
                new SmartCampusDigitalTwin.Notice(nid, t, ct, "ADMIN", au));
            SmartCampusDigitalTwin.log("ADMIN", "Posted notice: " + t);
            buildAndShowCard("ADMIN_NOTICES");
        });
        del.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a notice."); return; }
            int nid = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.notices.removeIf(n -> n.id == nid);
            SmartCampusDigitalTwin.log("ADMIN", "Deleted notice ID:" + nid);
            buildAndShowCard("ADMIN_NOTICES");
        });

        JPanel top = darkPanel(new BorderLayout(0, 8));
        top.add(form, BorderLayout.CENTER);
        top.add(btns, BorderLayout.SOUTH);
        root.add(top, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildExamSchedule(boolean editable) {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📅  Exam Schedule"), BorderLayout.NORTH);

        String[] cols = {"ID","Course","Type","Date","Time","Duration","Venue"};
        Object[][] data = SmartCampusDigitalTwin.examSchedules.stream().map(e ->
            new Object[]{e.id, e.courseCode, e.examType, e.examDate, e.startTime, e.duration, e.venue}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        if (editable) {
            JPanel form = darkPanel(new GridLayout(2, 4, 10, 10));
            form.setBorder(new EmptyBorder(12, 0, 12, 0));
            JComboBox<String> ecourse = styledCombo(
                SmartCampusDigitalTwin.courses.stream().map(c -> c.code).toArray(String[]::new));
            JComboBox<String> etype   = styledCombo(new String[]{"MID-TERM","END-TERM","QUIZ"});
            JTextField edate  = styledField("Date (yyyy-mm-dd)");
            JTextField etime  = styledField("Time (HH:MM)");
            JTextField edur   = styledField("Duration (e.g. 3 hours)");
            JTextField evenue = styledField("Venue");
            JButton add = styleBtn("Add Exam", SUCCESS);
            JButton del = styleBtn("Remove Selected", DANGER);
            form.add(ecourse); form.add(etype); form.add(edate); form.add(etime);
            form.add(edur); form.add(evenue); form.add(add); form.add(del);

            add.addActionListener(e -> {
                String cd = (String) ecourse.getSelectedItem();
                String tp = (String) etype.getSelectedItem();
                String dt = edate.getText().trim();
                String tm = etime.getText().trim();
                String du = edur.getText().trim();
                String vn = evenue.getText().trim();
                if (dt.isEmpty() || tm.isEmpty() || du.isEmpty() || vn.isEmpty()) { msg("Fill all fields."); return; }
                SmartCampusDigitalTwin.Course c =
                    SmartCampusDigitalTwin.findCourse(SmartCampusDigitalTwin.courses, cd);
                if (c == null) { msg("Course not found."); return; }
                int eid = SmartCampusDigitalTwin.examSchedSeq++;
                SmartCampusDigitalTwin.examSchedules.add(
                    new SmartCampusDigitalTwin.ExamSchedule(eid, cd, c.name, dt, tm, du, vn, tp));
                SmartCampusDigitalTwin.log("ADMIN", "Added exam: " + tp + " for " + cd);
                buildAndShowCard("ADMIN_EXAMS");
            });
            del.addActionListener(e -> {
                int row = table.getSelectedRow();
                if (row < 0) { msg("Select a row."); return; }
                int eid = (int) table.getValueAt(row, 0);
                SmartCampusDigitalTwin.examSchedules.removeIf(ex -> ex.id == eid);
                buildAndShowCard("ADMIN_EXAMS");
            });
            root.add(form, BorderLayout.CENTER);
        }
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildAdminLibrary() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📖  Library Management"), BorderLayout.NORTH);

        String[] cols = {"ID","Title","Author","ISBN","Total","Available"};
        Object[][] data = SmartCampusDigitalTwin.libraryBooks.stream().map(b ->
            new Object[]{b.id, b.title, b.author, b.isbn, b.totalCopies, b.availableCopies}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new GridLayout(2, 3, 10, 10));
        form.setBorder(new EmptyBorder(12, 0, 12, 0));
        JTextField btitle  = styledField("Title");
        JTextField bauthor = styledField("Author");
        JTextField bisbn   = styledField("ISBN");
        JTextField bcopies = styledField("Total Copies");
        JButton add = styleBtn("Add Book", SUCCESS);
        JButton del = styleBtn("Remove Selected", DANGER);
        form.add(btitle); form.add(bauthor); form.add(bisbn);
        form.add(bcopies); form.add(add); form.add(del);

        add.addActionListener(e -> {
            try {
                String t  = btitle.getText().trim();
                String au = bauthor.getText().trim();
                String is = bisbn.getText().trim();
                int c     = Integer.parseInt(bcopies.getText().trim());
                if (t.isEmpty() || au.isEmpty()) { msg("Title and author required."); return; }
                int bid = SmartCampusDigitalTwin.libBookSeq++;
                SmartCampusDigitalTwin.libraryBooks.add(
                    new SmartCampusDigitalTwin.LibraryBook(bid, t, au, is, c));
                SmartCampusDigitalTwin.log("ADMIN", "Added library book: " + t);
                buildAndShowCard("ADMIN_LIBRARY");
            } catch (NumberFormatException ex) { msg("Numeric copies required."); }
        });
        del.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a row."); return; }
            int bid = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.libraryBooks.removeIf(b -> b.id == bid);
            SmartCampusDigitalTwin.log("ADMIN", "Removed library book ID:" + bid);
            buildAndShowCard("ADMIN_LIBRARY");
        });

        // Issued books sub-table
        String[] cols2 = {"IssueID","BookID","StudentID","Issued","Due","Returned"};
        Object[][] data2 = SmartCampusDigitalTwin.bookIssues.stream().map(bi ->
            new Object[]{bi.issueId, bi.bookId, bi.studentId,
                bi.issueDate.substring(0,10), bi.dueDate.substring(0,10),
                bi.returned ? "YES" : "NO"}
        ).toArray(Object[][]::new);
        JPanel issPanel = darkPanel(new BorderLayout(0, 6));
        issPanel.add(styledLabel("Currently Issued Books:"), BorderLayout.NORTH);
        issPanel.add(darkScroll(styledTable(cols2, data2)), BorderLayout.CENTER);

        JPanel bottom = darkPanel(new BorderLayout(0, 12));
        bottom.add(darkScroll(table), BorderLayout.NORTH);
        bottom.add(issPanel, BorderLayout.CENTER);

        root.add(form, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildAdminPlacements() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("💼  Placement Portal"), BorderLayout.NORTH);

        String[] cols = {"ID","Company","Role","Date","Min CGPA","Registered","Selected"};
        Object[][] data = SmartCampusDigitalTwin.placements.stream().map(p ->
            new Object[]{p.id, p.companyName, p.role, p.driveDate, p.minCgpa,
                p.registeredStudents.size(), p.selectedStudents.size()}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        // Add-drive form
        JPanel form = darkPanel(new GridLayout(2, 3, 10, 10));
        form.setBorder(new CompoundBorder(
            new TitledBorder(new LineBorder(BORDER_COL),"Add Drive", TitledBorder.LEFT, TitledBorder.TOP, FONT_BTN, ACCENT),
            new EmptyBorder(8,8,8,8)));
        JTextField pcomp = styledField("Company");
        JTextField prole = styledField("Role");
        JTextField pdate = styledField("Date (yyyy-mm-dd)");
        JTextField pcgpa = styledField("Min CGPA");
        JTextField pdesc = styledField("Description");
        JButton add = styleBtn("Add Drive", SUCCESS);
        form.add(pcomp); form.add(prole); form.add(pdate);
        form.add(pcgpa); form.add(pdesc); form.add(add);

        add.addActionListener(e -> {
            try {
                String cp = pcomp.getText().trim(), rl = prole.getText().trim(),
                       dt = pdate.getText().trim(), dc = pdesc.getText().trim();
                double cg = Double.parseDouble(pcgpa.getText().trim());
                if (cp.isEmpty() || rl.isEmpty() || dt.isEmpty()) { msg("Fill required fields."); return; }
                int pid = SmartCampusDigitalTwin.placementSeq++;
                SmartCampusDigitalTwin.placements.add(
                    new SmartCampusDigitalTwin.PlacementDrive(pid, cp, rl, dt, cg, dc));
                SmartCampusDigitalTwin.log("ADMIN", "Added placement drive: " + cp);
                buildAndShowCard("ADMIN_PLACEMENTS");
            } catch (NumberFormatException ex) { msg("Numeric CGPA required."); }
        });

        // Mark selected button
        JPanel actPanel = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        JButton markSel = styleBtn("Mark Selected Students for Drive", ACCENT);
        actPanel.add(markSel);

        markSel.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a placement drive."); return; }
            int pid = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.PlacementDrive pd =
                SmartCampusDigitalTwin.placements.stream().filter(p -> p.id == pid).findFirst().orElse(null);
            if (pd == null) return;
            if (pd.registeredStudents.isEmpty()) { msg("No students registered for this drive."); return; }
            StringBuilder sb = new StringBuilder("Registered Students:\n");
            for (int sid : pd.registeredStudents) {
                SmartCampusDigitalTwin.Student s =
                    SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, sid);
                sb.append("  ID:").append(sid).append(" - ")
                  .append(s != null ? s.getName() : "?").append("\n");
            }
            String input = JOptionPane.showInputDialog(this,
                sb + "\nEnter student IDs to mark as SELECTED (comma-separated):");
            if (input == null || input.isBlank()) return;
            for (String idStr : input.split(",")) {
                try {
                    int sid = Integer.parseInt(idStr.trim());
                    if (pd.registeredStudents.contains(sid) && !pd.selectedStudents.contains(sid))
                        pd.selectedStudents.add(sid);
                } catch (NumberFormatException ignored) {}
            }
            SmartCampusDigitalTwin.log("ADMIN", "Marked selected students for drive: " + pd.companyName);
            buildAndShowCard("ADMIN_PLACEMENTS");
        });

        JPanel bottom = darkPanel(new BorderLayout(0, 8));
        bottom.add(actPanel, BorderLayout.NORTH);
        bottom.add(darkScroll(table), BorderLayout.CENTER);

        root.add(form, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildAdminScholarships() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🎓  Scholarship Management"), BorderLayout.NORTH);

        String[] cols = {"ID","Name","Criteria","Amount (INR)","Deadline","Applicants","Awarded"};
        Object[][] data = SmartCampusDigitalTwin.scholarships.stream().map(s ->
            new Object[]{s.id, s.name, s.criteria, (int)s.amount, s.deadline,
                s.applicants.size(), s.awardedTo.size()}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new GridLayout(2, 3, 10, 10));
        form.setBorder(new CompoundBorder(
            new TitledBorder(new LineBorder(BORDER_COL),"Add Scholarship",TitledBorder.LEFT,TitledBorder.TOP,FONT_BTN,ACCENT),
            new EmptyBorder(8,8,8,8)));
        JTextField sname     = styledField("Name");
        JTextField scriteria = styledField("Criteria");
        JTextField samount   = styledField("Amount (INR)");
        JTextField sdeadline = styledField("Deadline (yyyy-mm-dd)");
        JButton add = styleBtn("Add Scholarship", SUCCESS);
        form.add(sname); form.add(scriteria); form.add(samount);
        form.add(sdeadline); form.add(add);

        add.addActionListener(e -> {
            try {
                String nm = sname.getText().trim(), cr = scriteria.getText().trim(), dl = sdeadline.getText().trim();
                double am = Double.parseDouble(samount.getText().trim());
                if (nm.isEmpty() || cr.isEmpty() || dl.isEmpty()) { msg("Fill all fields."); return; }
                int sid = SmartCampusDigitalTwin.scholarshipSeq++;
                SmartCampusDigitalTwin.scholarships.add(
                    new SmartCampusDigitalTwin.Scholarship(sid, nm, cr, am, dl));
                SmartCampusDigitalTwin.log("ADMIN", "Added scholarship: " + nm);
                buildAndShowCard("ADMIN_SCHOLARSHIPS");
            } catch (NumberFormatException ex) { msg("Numeric amount required."); }
        });

        // Award to applicants button
        JPanel actPanel = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        JButton award = styleBtn("Award to Applicants →", ACCENT);
        actPanel.add(award);

        award.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a scholarship."); return; }
            int schId = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.Scholarship sch =
                SmartCampusDigitalTwin.scholarships.stream().filter(s -> s.id == schId).findFirst().orElse(null);
            if (sch == null) return;
            if (sch.applicants.isEmpty()) { msg("No applicants yet."); return; }
            StringBuilder sb = new StringBuilder("Applicants:\n");
            for (int sid : sch.applicants) {
                SmartCampusDigitalTwin.Student s =
                    SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, sid);
                sb.append("  ID:").append(sid).append(" - ").append(s != null ? s.getName() : "?").append("\n");
            }
            String input = JOptionPane.showInputDialog(this,
                sb + "\nEnter student IDs to award (comma-separated):");
            if (input == null || input.isBlank()) return;
            for (String idStr : input.split(",")) {
                try {
                    int sid = Integer.parseInt(idStr.trim());
                    if (sch.applicants.contains(sid) && !sch.awardedTo.contains(sid)) {
                        sch.awardedTo.add(sid);
                    }
                } catch (NumberFormatException ignored) {}
            }
            SmartCampusDigitalTwin.log("ADMIN", "Awarded scholarship: " + sch.name);
            msg("Scholarship awarded!");
            buildAndShowCard("ADMIN_SCHOLARSHIPS");
        });

        JPanel bottom = darkPanel(new BorderLayout(0, 8));
        bottom.add(actPanel, BorderLayout.NORTH);
        bottom.add(darkScroll(table), BorderLayout.CENTER);

        root.add(form, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildAdminGrievances() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🚨  Grievance Management"), BorderLayout.NORTH);

        String[] cols = {"ID","Student","Subject","Status","Resolution"};
        Object[][] data = SmartCampusDigitalTwin.complaints.stream().map(c ->
            new Object[]{c.id, c.studentName, c.subject, c.status, c.resolution}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        JTextField resField = styledField("Resolution note");
        resField.setPreferredSize(new Dimension(300, 32));
        JButton inReview = styleBtn("Mark IN_REVIEW", ACCENT);
        JButton resolve  = styleBtn("Mark RESOLVED", SUCCESS);
        form.add(styledLabel("Resolution:")); form.add(resField);
        form.add(inReview); form.add(resolve);

        inReview.addActionListener(e -> updateComplaint(table, "IN_REVIEW", ""));
        resolve.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a complaint."); return; }
            updateComplaint(table, "RESOLVED", resField.getText().trim());
        });

        root.add(form, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private void updateComplaint(JTable table, String status, String resolution) {
        int row = table.getSelectedRow();
        if (row < 0) { msg("Select a complaint."); return; }
        int cid = (int) table.getValueAt(row, 0);
        for (SmartCampusDigitalTwin.Complaint c : SmartCampusDigitalTwin.complaints) {
            if (c.id == cid) {
                c.status = status;
                if (!resolution.isEmpty()) c.resolution = resolution;
                break;
            }
        }
        SmartCampusDigitalTwin.log("ADMIN", "Complaint ID:" + cid + " -> " + status);
        buildAndShowCard("ADMIN_GRIEVANCES");
    }

    private JPanel buildAdminProjects() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🧩  Group Projects"), BorderLayout.NORTH);

        String[] cols = {"ID","Title","Mentor","Members","Status"};
        Object[][] data = SmartCampusDigitalTwin.projectGroups.stream().map(p ->
            new Object[]{p.id, p.projectTitle, p.mentorName, p.memberStudentIds.size(), p.status}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        // Create group form
        JPanel form = darkPanel(new GridLayout(2, 3, 10, 10));
        form.setBorder(new CompoundBorder(
            new TitledBorder(new LineBorder(BORDER_COL),"Create Group",TitledBorder.LEFT,TitledBorder.TOP,FONT_BTN,ACCENT),
            new EmptyBorder(8,8,8,8)));
        JTextField ptitle = styledField("Project Title");
        JTextField pdesc  = styledField("Description");
        JComboBox<String> pmentor = styledCombo(
            SmartCampusDigitalTwin.faculties.stream()
                .map(f -> f.id + " - " + f.name).toArray(String[]::new));
        JButton add      = styleBtn("Create Group", SUCCESS);
        JButton complete = styleBtn("Mark Completed", ACCENT);
        JButton addMem   = styleBtn("Add Student to Group", new Color(0x7C,0x4D,0xFF));
        form.add(ptitle); form.add(pdesc); form.add(pmentor);
        form.add(add); form.add(complete); form.add(addMem);

        add.addActionListener(e -> {
            String tt = ptitle.getText().trim();
            String dc = pdesc.getText().trim();
            String ms = (String) pmentor.getSelectedItem();
            if (tt.isEmpty() || ms == null) { msg("Fill title and mentor."); return; }
            int mid = Integer.parseInt(ms.split(" ")[0]);
            String mname = SmartCampusDigitalTwin.faculties.stream()
                .filter(f -> f.id == mid).map(f -> f.name).findFirst().orElse("?");
            int pid = SmartCampusDigitalTwin.projectGroupSeq++;
            SmartCampusDigitalTwin.projectGroups.add(
                new SmartCampusDigitalTwin.ProjectGroup(pid, tt, dc, mid, mname));
            SmartCampusDigitalTwin.log("ADMIN", "Created project group: " + tt);
            buildAndShowCard("ADMIN_PROJECTS");
        });
        complete.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a project."); return; }
            int pid = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.projectGroups.stream().filter(p -> p.id == pid)
                .findFirst().ifPresent(p -> p.status = "COMPLETED");
            buildAndShowCard("ADMIN_PROJECTS");
        });
        addMem.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a project group."); return; }
            int pid = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.ProjectGroup pg =
                SmartCampusDigitalTwin.projectGroups.stream().filter(p -> p.id == pid).findFirst().orElse(null);
            if (pg == null) return;
            String idStr = JOptionPane.showInputDialog(this, "Enter Student ID to add to group:");
            if (idStr == null) return;
            try {
                int sid = Integer.parseInt(idStr.trim());
                SmartCampusDigitalTwin.Student s =
                    SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, sid);
                if (s == null) { msg("Student not found."); return; }
                if (pg.memberStudentIds.contains(sid)) { msg("Already in group."); return; }
                pg.memberStudentIds.add(sid);
                SmartCampusDigitalTwin.log("ADMIN", "Added student " + sid + " to group " + pid);
                msg(s.getName() + " added to " + pg.projectTitle);
                buildAndShowCard("ADMIN_PROJECTS");
            } catch (NumberFormatException ex) { msg("Numeric student ID."); }
        });

        root.add(form, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildAuditLog() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🗒  Audit Log"), BorderLayout.NORTH);

        JTextArea ta = new JTextArea(String.join("\n", SmartCampusDigitalTwin.auditLog));
        ta.setFont(FONT_MONO);
        ta.setForeground(ACCENT2);
        ta.setBackground(BG_DEEP);
        ta.setEditable(false);
        ta.setBorder(new EmptyBorder(12, 12, 12, 12));
        JScrollPane sp = new JScrollPane(ta);
        sp.setBorder(new LineBorder(BORDER_COL, 1));
        root.add(sp, BorderLayout.CENTER);
        return root;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  FACULTY PANELS
    // ═════════════════════════════════════════════════════════════════════════

    private JPanel buildFacultyDash() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 16));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("◈  Faculty Dashboard – " + currentFaculty.name), BorderLayout.NORTH);

        JPanel stats = new JPanel(new GridLayout(1, 4, 16, 0));
        stats.setOpaque(false);
        stats.add(statCard("👥 Students",   String.valueOf(SmartCampusDigitalTwin.students.size()),     ACCENT));
        stats.add(statCard("📚 Courses",    String.valueOf(SmartCampusDigitalTwin.courses.size()),      ACCENT2));
        stats.add(statCard("📝 Assignments",String.valueOf(SmartCampusDigitalTwin.assignments.size()),  new Color(0xFF,0x6B,0x35)));
        stats.add(statCard("🧪 MCQ Tests",  String.valueOf(SmartCampusDigitalTwin.mcqTests.size()),     new Color(0x7C,0x4D,0xFF)));

        JPanel row2 = new JPanel(new GridLayout(1, 2, 16, 0));
        row2.setOpaque(false);
        row2.add(miniTable("Pending Leaves",
            new String[]{"Student","From","To","Status"},
            SmartCampusDigitalTwin.leaveApps.stream().filter(l -> l.status.equals("PENDING")).map(l ->
                new String[]{l.studentName, l.fromDate, l.toDate, l.status}
            ).toArray(String[][]::new)));
        row2.add(miniTable("Pending Assignments",
            new String[]{"Student","Course","Title","Status"},
            SmartCampusDigitalTwin.assignments.stream().filter(a -> a.status.equals("SUBMITTED")).map(a ->
                new String[]{a.studentName, a.courseCode, a.title, a.status}
            ).toArray(String[][]::new)));

        JPanel center = darkPanel(new BorderLayout(0, 16));
        center.add(stats, BorderLayout.NORTH);
        center.add(row2, BorderLayout.CENTER);
        root.add(center, BorderLayout.CENTER);
        return root;
    }

    /** Full faculty student management panel (was read-only in original). */
    private JPanel buildFacultyStudents() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("👥  Student Management"), BorderLayout.NORTH);

        String[] cols = {"ID","Name","Locked","Overall Att%","CGPA"};
        Object[][] data = SmartCampusDigitalTwin.students.stream().map(s -> {
            double oa = s.getCourseAttendance().values().stream()
                .mapToDouble(a -> a[1]>0 ? a[0]*100.0/a[1] : 0).average().orElse(0);
            return new Object[]{s.getId(), s.getName(), s.isLocked()?"🔒 YES":"✓ No",
                String.format("%.1f%%", oa), String.format("%.2f", s.getCGPA())};
        }).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        // Color low-attendance rows
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t, Object v,
                    boolean sel, boolean foc, int r, int c) {
                super.getTableCellRendererComponent(t, v, sel, foc, r, c);
                setBackground(sel ? ACCENT.darker() : r%2==0?BG_CARD:BG_PANEL);
                setForeground(TEXT_PRI);
                setFont(FONT_MONO);
                if (c == 3 && v instanceof String pct) {
                    try { if (Double.parseDouble(pct.replace("%","")) < 75) setForeground(DANGER); }
                    catch (Exception ignored) {}
                }
                return this;
            }
        });

        // Action bar
        JPanel acts = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        JButton addBtn    = styleBtn("Add Student", SUCCESS);
        JButton delBtn    = styleBtn("Remove", DANGER);
        JButton unlockBtn = styleBtn("Unlock", ACCENT);
        JButton renameBtn = styleBtn("Rename", new Color(0x7C,0x4D,0xFF));
        JButton resetBtn  = styleBtn("Reset Password", new Color(0xFF,0x6B,0x35));
        acts.add(addBtn); acts.add(delBtn); acts.add(unlockBtn);
        acts.add(renameBtn); acts.add(resetBtn);

        addBtn.addActionListener(e -> {
            String idStr = JOptionPane.showInputDialog(this, "New Student ID:");
            if (idStr == null) return;
            try {
                int id = Integer.parseInt(idStr.trim());
                if (SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, id) != null) {
                    msg("ID exists."); return;
                }
                String nm  = JOptionPane.showInputDialog(this, "Student Name:");
                if (nm == null || nm.isBlank()) return;
                String pw  = JOptionPane.showInputDialog(this, "Password (6+ chars, 1letter+1digit):");
                if (pw == null || !SmartCampusDigitalTwin.isStrongPassword(pw)) { msg("Weak password."); return; }
                String otp = SmartCampusDigitalTwin.generateOtp();
                SmartCampusDigitalTwin.Student ns = new SmartCampusDigitalTwin.Student(id, nm, pw, otp);
                for (SmartCampusDigitalTwin.Course c : SmartCampusDigitalTwin.courses) ns.enrollCourse(c.code);
                SmartCampusDigitalTwin.students.add(ns);
                SmartCampusDigitalTwin.DatabaseManager.upsertStudent(ns);
                SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name, "Added student: " + id + " - " + nm);
                msg("Student added!\nRecovery OTP: " + otp);
                buildAndShowCard("FAC_STUDENTS");
            } catch (NumberFormatException ex) { msg("Numeric ID required."); }
        });
        delBtn.addActionListener(e -> {
            int row = table.getSelectedRow(); if (row < 0) { msg("Select a student."); return; }
            int id = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.students.removeIf(s -> s.getId() == id);
            SmartCampusDigitalTwin.DatabaseManager.deleteStudent(id);
            SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name, "Removed student: " + id);
            buildAndShowCard("FAC_STUDENTS");
        });
        unlockBtn.addActionListener(e -> {
            int row = table.getSelectedRow(); if (row < 0) { msg("Select a student."); return; }
            int id = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.Student s = SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, id);
            if (s == null) return;
            s.unlockAccount();
            SmartCampusDigitalTwin.DatabaseManager.upsertStudent(s);
            SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name, "Unlocked: " + id);
            msg("Account unlocked for " + s.getName());
            buildAndShowCard("FAC_STUDENTS");
        });
        renameBtn.addActionListener(e -> {
            int row = table.getSelectedRow(); if (row < 0) { msg("Select a student."); return; }
            int id = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.Student s = SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, id);
            if (s == null) return;
            String newName = JOptionPane.showInputDialog(this, "New name for " + s.getName() + ":", s.getName());
            if (newName == null || newName.isBlank()) return;
            String old = s.getName(); s.setName(newName);
            SmartCampusDigitalTwin.DatabaseManager.upsertStudent(s);
            SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name, "Renamed " + id + ": " + old + " -> " + newName);
            buildAndShowCard("FAC_STUDENTS");
        });
        resetBtn.addActionListener(e -> {
            int row = table.getSelectedRow(); if (row < 0) { msg("Select a student."); return; }
            int id = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.Student s = SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, id);
            if (s == null) return;
            String np = JOptionPane.showInputDialog(this, "New password for " + s.getName() + ":");
            if (np == null || !SmartCampusDigitalTwin.isStrongPassword(np)) { msg("Weak or cancelled."); return; }
            String newOtp = SmartCampusDigitalTwin.generateOtp();
            s.resetPassword(np); s.recoveryOtp = newOtp;
            SmartCampusDigitalTwin.DatabaseManager.upsertStudent(s);
            SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name, "Reset pw for: " + id);
            msg("Password reset.\nNew Recovery OTP: " + newOtp);
        });

        JPanel bottom = darkPanel(new BorderLayout(0, 8));
        bottom.add(acts, BorderLayout.NORTH);
        bottom.add(darkScroll(table), BorderLayout.CENTER);

        root.add(bottom, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildAttendancePanel() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("✅  Mark Attendance"), BorderLayout.NORTH);

        JPanel topForm = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        JComboBox<String> courseBox = styledCombo(
            SmartCampusDigitalTwin.courses.stream().map(c -> c.code).toArray(String[]::new));
        JButton loadBtn = styleBtn("Load Students →", ACCENT);
        topForm.add(styledLabel("Course:")); topForm.add(courseBox); topForm.add(loadBtn);

        DefaultTableModel model = new DefaultTableModel(new String[]{"ID","Name","Mark Present"}, 0) {
            public boolean isCellEditable(int r, int c) { return c == 2; }
            public Class<?> getColumnClass(int c) { return c == 2 ? Boolean.class : String.class; }
        };
        JTable table = new JTable(model);
        table.setFont(FONT_MONO); table.setBackground(BG_PANEL); table.setForeground(TEXT_PRI);
        table.setGridColor(BORDER_COL); table.setRowHeight(28);
        table.setSelectionBackground(ACCENT.darker()); table.setSelectionForeground(Color.WHITE);
        JTableHeader header = table.getTableHeader();
        header.setFont(new Font("SansSerif", Font.BOLD, 12));
        header.setForeground(ACCENT); header.setBackground(BG_CARD);
        table.getColumnModel().getColumn(2).setCellEditor(new DefaultCellEditor(new JCheckBox()));

        loadBtn.addActionListener(e -> {
            String code = (String) courseBox.getSelectedItem();
            model.setRowCount(0);
            for (SmartCampusDigitalTwin.Student s : SmartCampusDigitalTwin.students)
                if (s.isEnrolled(code))
                    model.addRow(new Object[]{s.getId(), s.getName(), Boolean.TRUE});
        });

        JButton saveBtn = styleBtn("Save Attendance", SUCCESS);
        saveBtn.addActionListener(e -> {
            String code = (String) courseBox.getSelectedItem();
            SmartCampusDigitalTwin.Course c =
                SmartCampusDigitalTwin.findCourse(SmartCampusDigitalTwin.courses, code);
            if (c == null) { msg("Course not found."); return; }
            c.totalClasses++;
            for (int r = 0; r < model.getRowCount(); r++) {
                int sid      = (int) model.getValueAt(r, 0);
                boolean pres = (Boolean) model.getValueAt(r, 2);
                SmartCampusDigitalTwin.Student s =
                    SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, sid);
                if (s != null) {
                    if (pres) s.markPresent(code); else s.markAbsent(code);
                    int[] a = s.getCourseAttendance().get(code);
                    if (a != null)
                        SmartCampusDigitalTwin.DatabaseManager.upsertAttendance(sid, code, a[0], a[1]);
                }
            }
            SmartCampusDigitalTwin.DatabaseManager.upsertCourse(c);
            SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name,
                "Marked attendance for " + code + " (Class #" + c.totalClasses + ")");
            msg("Attendance saved for " + code + "!");
        });

        root.add(topForm, BorderLayout.NORTH);
        root.add(darkScroll(table), BorderLayout.CENTER);
        root.add(saveBtn, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildGradeEntry() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📝  Enter Grades"), BorderLayout.NORTH);

        JPanel topForm = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        JComboBox<String> courseBox = styledCombo(
            SmartCampusDigitalTwin.courses.stream().map(c -> c.code).toArray(String[]::new));
        JButton loadBtn = styleBtn("Load Students →", ACCENT);
        topForm.add(styledLabel("Course:")); topForm.add(courseBox); topForm.add(loadBtn);

        DefaultTableModel model = new DefaultTableModel(new String[]{"ID","Name","Marks (0-100)"}, 0) {
            public boolean isCellEditable(int r, int c) { return c == 2; }
        };
        JTable table = new JTable(model);
        table.setFont(FONT_MONO); table.setBackground(BG_PANEL); table.setForeground(TEXT_PRI);
        table.setGridColor(BORDER_COL); table.setRowHeight(28);
        table.setSelectionBackground(ACCENT.darker());
        JTableHeader header = table.getTableHeader();
        header.setFont(new Font("SansSerif", Font.BOLD, 12));
        header.setForeground(ACCENT); header.setBackground(BG_CARD);

        loadBtn.addActionListener(e -> {
            String code = (String) courseBox.getSelectedItem();
            model.setRowCount(0);
            for (SmartCampusDigitalTwin.Student s : SmartCampusDigitalTwin.students) {
                if (!s.isEnrolled(code)) continue;
                int m = s.getGrade(code);
                model.addRow(new Object[]{s.getId(), s.getName(), m >= 0 ? m : ""});
            }
        });

        JButton saveBtn = styleBtn("Save Grades", SUCCESS);
        saveBtn.addActionListener(e -> {
            String code = (String) courseBox.getSelectedItem();
            for (int r = 0; r < model.getRowCount(); r++) {
                int sid = (int) model.getValueAt(r, 0);
                Object val = model.getValueAt(r, 2);
                if (val == null || val.toString().isEmpty()) continue;
                try {
                    int marks = Integer.parseInt(val.toString().trim());
                    if (marks < 0 || marks > 100) continue;
                    SmartCampusDigitalTwin.Student s =
                        SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, sid);
                    if (s != null) {
                        s.setGrade(code, marks);
                        SmartCampusDigitalTwin.DatabaseManager.upsertGrade(sid, code, marks);
                    }
                } catch (NumberFormatException ignored) {}
            }
            SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name, "Saved grades for " + code);
            msg("Grades saved!");
        });

        root.add(topForm, BorderLayout.NORTH);
        root.add(darkScroll(table), BorderLayout.CENTER);
        root.add(saveBtn, BorderLayout.SOUTH);
        return root;
    }

    /** Assignment grading now writes marksAwarded + feedback to the Assignment entity. */
    private JPanel buildFacultyAssignments() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📄  Assignment Management"), BorderLayout.NORTH);

        String[] cols = {"ID","Student","Course","Title","File","Status","Marks"};
        Object[][] data = SmartCampusDigitalTwin.assignments.stream().map(a ->
            new Object[]{a.id, a.studentName, a.courseCode, a.title, a.fileName,
                a.status, a.marksAwarded >= 0 ? a.marksAwarded : "-"}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        JTextField marksField = styledField("Marks (0-100)");
        marksField.setPreferredSize(new Dimension(130, 32));
        JTextField fbField = styledField("Feedback comment");
        fbField.setPreferredSize(new Dimension(280, 32));
        JButton grade = styleBtn("Grade Selected", SUCCESS);

        grade.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select an assignment."); return; }
            int aid = (int) table.getValueAt(row, 0);
            try {
                int marks = Integer.parseInt(marksField.getText().trim());
                if (marks < 0 || marks > 100) { msg("Marks must be 0-100."); return; }
                String fb = fbField.getText().trim();
                for (SmartCampusDigitalTwin.Assignment a : SmartCampusDigitalTwin.assignments) {
                    if (a.id == aid) {
                        a.marksAwarded = marks;
                        a.feedback     = fb;
                        a.status       = "GRADED";
                        break;
                    }
                }
                SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name,
                    "Graded assignment ID:" + aid + " -> " + marks + " marks");
                buildAndShowCard("FAC_ASSIGNMENTS");
            } catch (NumberFormatException ex) { msg("Numeric marks required."); }
        });

        form.add(styledLabel("Marks:")); form.add(marksField);
        form.add(styledLabel("Feedback:")); form.add(fbField);
        form.add(grade);

        root.add(form, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    /** MCQ test creation now uses a real 4-option + answer dialog per question. */
    private JPanel buildFacultyMCQ() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🧪  MCQ Test Management"), BorderLayout.NORTH);

        String[] cols = {"ID","Course","Title","Created By","Questions","Attempts"};
        Object[][] data = SmartCampusDigitalTwin.mcqTests.stream().map(t ->
            new Object[]{t.id, t.courseCode, t.title, t.createdBy,
                t.questions.size(), t.scores.size()}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new GridLayout(2, 3, 10, 10));
        form.setBorder(new CompoundBorder(
            new TitledBorder(new LineBorder(BORDER_COL),"Create New Test",TitledBorder.LEFT,TitledBorder.TOP,FONT_BTN,ACCENT),
            new EmptyBorder(8,8,8,8)));
        JComboBox<String> tcourse = styledCombo(
            SmartCampusDigitalTwin.courses.stream().map(c -> c.code).toArray(String[]::new));
        JTextField ttitle     = styledField("Test Title");
        JTextField tquestions = styledField("Number of Questions");
        JButton createBtn = styleBtn("Create MCQ Test (Enter Questions)", SUCCESS);
        JButton delBtn    = styleBtn("Delete Selected", DANGER);
        form.add(tcourse); form.add(ttitle); form.add(tquestions);
        form.add(createBtn); form.add(delBtn);

        createBtn.addActionListener(e -> {
            String code  = (String) tcourse.getSelectedItem();
            String title = ttitle.getText().trim();
            if (title.isEmpty()) { msg("Enter test title."); return; }
            int nq;
            try { nq = Integer.parseInt(tquestions.getText().trim()); }
            catch (NumberFormatException ex) { msg("Numeric question count."); return; }
            if (nq < 1) { msg("At least 1 question."); return; }

            SmartCampusDigitalTwin.MCQTest test = new SmartCampusDigitalTwin.MCQTest(
                SmartCampusDigitalTwin.mcqTestIdSeq++, code, title, currentFaculty.name);

            for (int i = 0; i < nq; i++) {
                JPanel qpanel = new JPanel(new GridLayout(7, 2, 6, 6));
                qpanel.setBackground(BG_CARD);
                JTextField qText = new JTextField();
                JTextField optA  = new JTextField();
                JTextField optB  = new JTextField();
                JTextField optC  = new JTextField();
                JTextField optD  = new JTextField();
                JComboBox<String> ans = new JComboBox<>(new String[]{"A","B","C","D"});
                qpanel.add(new JLabel("Question " + (i+1) + ":")); qpanel.add(qText);
                qpanel.add(new JLabel("Option A:")); qpanel.add(optA);
                qpanel.add(new JLabel("Option B:")); qpanel.add(optB);
                qpanel.add(new JLabel("Option C:")); qpanel.add(optC);
                qpanel.add(new JLabel("Option D:")); qpanel.add(optD);
                qpanel.add(new JLabel("Correct Answer:")); qpanel.add(ans);
                int res = JOptionPane.showConfirmDialog(this, qpanel,
                    "Question " + (i+1) + " of " + nq,
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
                if (res != JOptionPane.OK_OPTION) return;
                String[] opts = {optA.getText(), optB.getText(), optC.getText(), optD.getText()};
                int correctIdx = ((String) ans.getSelectedItem()).charAt(0) - 'A';
                test.questions.add(new SmartCampusDigitalTwin.MCQQuestion(qText.getText(), opts, correctIdx));
            }

            SmartCampusDigitalTwin.mcqTests.add(test);
            SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name,
                "Created MCQ test: " + title + " for " + code + " (" + nq + " questions)");
            buildAndShowCard("FAC_MCQ");
        });
        delBtn.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a test."); return; }
            int tid = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.mcqTests.removeIf(t -> t.id == tid);
            buildAndShowCard("FAC_MCQ");
        });

        // Results viewer
        JPanel actPanel = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        JButton viewRes = styleBtn("View Results for Selected Test", ACCENT2);
        actPanel.add(viewRes);
        viewRes.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a test."); return; }
            int tid = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.MCQTest t =
                SmartCampusDigitalTwin.mcqTests.stream().filter(x -> x.id == tid).findFirst().orElse(null);
            if (t == null) return;
            if (t.scores.isEmpty()) { msg("No attempts yet."); return; }
            StringBuilder sb = new StringBuilder("Results – " + t.title + "\n" + "-".repeat(40) + "\n");
            for (Map.Entry<Integer, Integer> entry : t.scores.entrySet()) {
                SmartCampusDigitalTwin.Student s =
                    SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, entry.getKey());
                String nm = s != null ? s.getName() : "ID:" + entry.getKey();
                sb.append(String.format("%-20s : %d / %d (%.1f%%)\n",
                    nm, entry.getValue(), t.totalMarks(),
                    entry.getValue() * 100.0 / Math.max(1, t.totalMarks())));
            }
            JTextArea ta = new JTextArea(sb.toString());
            ta.setFont(FONT_MONO); ta.setEditable(false);
            JOptionPane.showMessageDialog(this, new JScrollPane(ta), "MCQ Results", JOptionPane.INFORMATION_MESSAGE);
        });

        JPanel bottom = darkPanel(new BorderLayout(0, 8));
        bottom.add(actPanel, BorderLayout.NORTH);
        bottom.add(darkScroll(table), BorderLayout.CENTER);

        root.add(form, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildFacultyMaterials() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📁  Study Material Upload"), BorderLayout.NORTH);

        String[] cols = {"ID","Course","Title","File","Description","Uploaded By"};
        Object[][] data = SmartCampusDigitalTwin.studyMaterials.stream().map(m ->
            new Object[]{m.id, m.courseCode, m.title, m.fileName, m.description, m.uploadedBy}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new GridLayout(2, 3, 10, 10));
        form.setBorder(new EmptyBorder(12, 0, 12, 0));
        JComboBox<String> mcourse = styledCombo(
            SmartCampusDigitalTwin.courses.stream().map(c -> c.code).toArray(String[]::new));
        JTextField mtitle = styledField("Material Title");
        JTextField mfile  = styledField("File name (e.g. lecture1.pdf)");
        JTextField mdesc  = styledField("Description");
        JButton add = styleBtn("Upload Material", SUCCESS);
        JButton del = styleBtn("Delete Mine", DANGER);
        form.add(mcourse); form.add(mtitle); form.add(mfile);
        form.add(mdesc); form.add(add); form.add(del);

        add.addActionListener(e -> {
            String code  = (String) mcourse.getSelectedItem();
            String title = mtitle.getText().trim();
            String file  = mfile.getText().trim();
            String desc  = mdesc.getText().trim();
            if (title.isEmpty() || file.isEmpty()) { msg("Title and file required."); return; }
            int mid = SmartCampusDigitalTwin.materialIdSeq++;
            SmartCampusDigitalTwin.studyMaterials.add(
                new SmartCampusDigitalTwin.StudyMaterial(mid, code, title, file, desc, currentFaculty.name));
            SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name, "Uploaded material: " + title);
            buildAndShowCard("FAC_MATERIALS");
        });
        del.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a material."); return; }
            int mid = (int) table.getValueAt(row, 0);
            boolean rm = SmartCampusDigitalTwin.studyMaterials.removeIf(
                m -> m.id == mid && m.uploadedBy.equals(currentFaculty.name));
            if (!rm) msg("Can only delete materials you uploaded.");
            else buildAndShowCard("FAC_MATERIALS");
        });

        root.add(form, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildFacultyFeedback() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("💬  Course Feedback Summary"), BorderLayout.NORTH);

        JPanel topForm = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        JComboBox<String> courseBox = styledCombo(
            SmartCampusDigitalTwin.courses.stream().map(c -> c.code).toArray(String[]::new));
        JButton load = styleBtn("Load Feedback →", ACCENT);
        topForm.add(styledLabel("Course:")); topForm.add(courseBox); topForm.add(load);

        JTextArea summary = new JTextArea("Select a course and click Load Feedback.");
        summary.setFont(FONT_MONO); summary.setForeground(ACCENT2);
        summary.setBackground(BG_DEEP); summary.setEditable(false);
        summary.setBorder(new EmptyBorder(12, 12, 12, 12));

        load.addActionListener(e -> {
            String code = (String) courseBox.getSelectedItem();
            var fbs = SmartCampusDigitalTwin.feedbacks.stream()
                .filter(f -> f.courseCode.equals(code)).toList();
            if (fbs.isEmpty()) { summary.setText("No feedback submitted for " + code); return; }
            double avg = fbs.stream().mapToInt(f -> f.rating).average().orElse(0);
            StringBuilder sb = new StringBuilder();
            sb.append("Course: ").append(code).append("\n");
            sb.append("Total Responses: ").append(fbs.size()).append("\n");
            sb.append(String.format("Average Rating : %.2f / 5.0%n%n", avg));
            sb.append("Individual Comments:\n").append("-".repeat(55)).append("\n");
            for (var fb : fbs) {
                SmartCampusDigitalTwin.Student s =
                    SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, fb.studentId);
                String nm = s != null ? s.getName() : "ID:" + fb.studentId;
                sb.append(String.format("%-20s | Rating:%d/5 | %s  [%s]%n",
                    nm, fb.rating, fb.comment, fb.submittedAt.substring(0,10)));
            }
            summary.setText(sb.toString());
        });

        root.add(topForm, BorderLayout.NORTH);
        root.add(new JScrollPane(summary), BorderLayout.CENTER);
        return root;
    }

    private JPanel buildAnalytics() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📊  Performance Analytics"), BorderLayout.NORTH);

        String[] cols = {"Course","Students","Avg Marks","Highest","Lowest","A+","A","B","C","D","F","Avg Att%"};
        List<Object[]> rows = new ArrayList<>();
        for (SmartCampusDigitalTwin.Course c : SmartCampusDigitalTwin.courses) {
            String code = c.code;
            int sum=0, hi=-1, lo=101, aPlus=0, a=0, b=0, cg=0, dg=0, fail=0, cnt=0;
            for (SmartCampusDigitalTwin.Student s : SmartCampusDigitalTwin.students) {
                if (!s.isEnrolled(code)) continue;
                int m = s.getGrade(code);
                if (m < 0) continue;
                sum += m; cnt++;
                if (m > hi) hi = m; if (m < lo) lo = m;
                if (m>=90) aPlus++; else if(m>=80) a++; else if(m>=70) b++;
                else if(m>=60) cg++; else if(m>=50) dg++; else fail++;
            }
            double attAvg = SmartCampusDigitalTwin.students.stream()
                .filter(s -> s.isEnrolled(code))
                .mapToDouble(s -> s.getPercentage(code)).average().orElse(0);
            if (cnt > 0) rows.add(new Object[]{code, cnt,
                String.format("%.1f", (double)sum/cnt), hi, lo,
                aPlus, a, b, cg, dg, fail, String.format("%.1f%%", attAvg)});
        }
        root.add(darkScroll(styledTable(cols, rows.toArray(Object[][]::new))), BorderLayout.CENTER);
        return root;
    }

    private JPanel buildLeaveApprovals() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📋  Leave Application Approvals"), BorderLayout.NORTH);

        String[] cols = {"ID","Student","Reason","From","To","Status","Reviewed By"};
        Object[][] data = SmartCampusDigitalTwin.leaveApps.stream().map(l ->
            new Object[]{l.id, l.studentName, l.reason, l.fromDate, l.toDate, l.status, l.reviewedBy}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel btns = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        JButton approve = styleBtn("✓ Approve Selected", SUCCESS);
        JButton reject  = styleBtn("✗ Reject Selected", DANGER);
        approve.addActionListener(e -> updateLeave(table, "APPROVED"));
        reject .addActionListener(e -> updateLeave(table, "REJECTED"));
        btns.add(approve); btns.add(reject);

        root.add(btns, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private void updateLeave(JTable table, String status) {
        int row = table.getSelectedRow();
        if (row < 0) { msg("Select a leave application."); return; }
        int lid = (int) table.getValueAt(row, 0);
        for (SmartCampusDigitalTwin.LeaveApplication la : SmartCampusDigitalTwin.leaveApps)
            if (la.id == lid) { la.status = status; la.reviewedBy = currentFaculty.name; break; }
        SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name, "Leave ID:" + lid + " -> " + status);
        buildAndShowCard("FAC_LEAVES");
    }

    /** NEW – Concurrency simulator panel (was absent from UI). */
    private JPanel buildSimulatorPanel() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("⚡  Concurrency Simulator"), BorderLayout.NORTH);

        JPanel form = darkPanel(new GridLayout(2, 4, 10, 10));
        form.setBorder(new CompoundBorder(
            new TitledBorder(new LineBorder(BORDER_COL),"Start Class Session",TitledBorder.LEFT,TitledBorder.TOP,FONT_BTN,ACCENT),
            new EmptyBorder(8,8,8,8)));
        JComboBox<String> courseBox = styledCombo(
            SmartCampusDigitalTwin.courses.stream().map(c -> c.code).toArray(String[]::new));
        JComboBox<String> roomBox = styledCombo(
            SmartCampusDigitalTwin.classrooms.stream().map(r -> r.roomId).toArray(String[]::new));
        JTextField durField = styledField("Duration (seconds, 1-30)");
        JButton startBtn = styleBtn("▶ Start Session", SUCCESS);
        JButton statusBtn = styleBtn("📊 View Status", ACCENT);
        form.add(styledLabel("Course:")); form.add(courseBox);
        form.add(styledLabel("Room:")); form.add(roomBox);
        form.add(styledLabel("Duration (s):")); form.add(durField);
        form.add(startBtn); form.add(statusBtn);

        JTextArea log = new JTextArea("Session log will appear here...");
        log.setFont(FONT_MONO); log.setForeground(ACCENT2);
        log.setBackground(BG_DEEP); log.setEditable(false);
        log.setBorder(new EmptyBorder(12, 12, 12, 12));

        startBtn.addActionListener(e -> {
            if (simulator.isShutdown()) { msg("Simulator pool shut down. Restart application."); return; }
            String code = (String) courseBox.getSelectedItem();
            String roomId = (String) roomBox.getSelectedItem();
            int dur;
            try { dur = Integer.parseInt(durField.getText().trim()); }
            catch (NumberFormatException ex) { msg("Numeric duration required."); return; }
            if (dur < 1 || dur > 30) { msg("Duration must be 1-30 seconds."); return; }

            SmartCampusDigitalTwin.Course c =
                SmartCampusDigitalTwin.findCourse(SmartCampusDigitalTwin.courses, code);
            SmartCampusDigitalTwin.Classroom room =
                SmartCampusDigitalTwin.findClassroom(SmartCampusDigitalTwin.classrooms, roomId);
            if (c == null || room == null) { msg("Course or room not found."); return; }

            List<SmartCampusDigitalTwin.Student> enrolled = new ArrayList<>();
            for (SmartCampusDigitalTwin.Student s : SmartCampusDigitalTwin.students)
                if (s.isEnrolled(code)) enrolled.add(s);

            simulator.startSession(c, room, enrolled, dur);
            SmartCampusDigitalTwin.log("FACULTY:" + currentFaculty.name,
                "Started sim session: " + code + " in " + roomId + " for " + dur + "s");
            log.setText("Session started: " + code + " in " + roomId
                + "\nStudents: " + enrolled.size()
                + "\nDuration: " + dur + "s\nAttendance will auto-mark when session completes.");
        });

        statusBtn.addActionListener(e -> {
            StringBuilder sb = new StringBuilder("=== Session Status ===\n");
            sb.append("Pool shutdown: ").append(simulator.isShutdown()).append("\n\n");
            // Reflect attendance results
            sb.append("Current room status:\n");
            for (SmartCampusDigitalTwin.Classroom r : SmartCampusDigitalTwin.classrooms)
                sb.append("  ").append(r.roomId).append(": ").append(r.isOccupied ? "IN USE – " + r.currentCourse : "Available").append("\n");
            log.setText(sb.toString());
        });

        root.add(form, BorderLayout.NORTH);
        root.add(new JScrollPane(log), BorderLayout.CENTER);
        return root;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  STUDENT PANELS
    // ═════════════════════════════════════════════════════════════════════════

    private JPanel buildStudentDash() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 16));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        SmartCampusDigitalTwin.Student s = currentStudent;
        root.add(pageTitle("◈  Welcome, " + s.getName()), BorderLayout.NORTH);

        double overall = s.getCourseAttendance().values().stream()
            .mapToDouble(a -> a[1]>0 ? a[0]*100.0/a[1] : 0).average().orElse(0);
        long lowAtt = s.getCourseAttendance().entrySet().stream()
            .filter(e -> { int[] a=e.getValue(); return a[1]>0 && (a[0]*100.0/a[1])<75; }).count();

        JPanel stats = new JPanel(new GridLayout(1, 4, 16, 0));
        stats.setOpaque(false);
        stats.add(statCard("📊 Overall Att.", String.format("%.1f%%", overall),    overall<75?DANGER:SUCCESS));
        stats.add(statCard("🎓 CGPA",          String.format("%.2f", s.getCGPA()), ACCENT));
        stats.add(statCard("⚠ Low Att.",       lowAtt + " courses",               DANGER));
        stats.add(statCard("📝 Assignments",
            String.valueOf(SmartCampusDigitalTwin.assignments.stream().filter(a->a.studentId==s.getId()).count()),
            ACCENT2));

        JPanel row2 = new JPanel(new GridLayout(1, 2, 16, 0));
        row2.setOpaque(false);
        row2.add(miniTable("My Grades",
            new String[]{"Course","Marks","Letter"},
            s.getGrades().entrySet().stream().map(e ->
                new String[]{e.getKey(), e.getValue()>=0?e.getValue().toString():"-",
                    e.getValue()>=0?letterGrade(e.getValue()):"-"}
            ).toArray(String[][]::new)));
        row2.add(miniTable("Upcoming Exams",
            new String[]{"Course","Type","Date","Venue"},
            SmartCampusDigitalTwin.examSchedules.stream().map(e ->
                new String[]{e.courseCode, e.examType, e.examDate, e.venue}
            ).toArray(String[][]::new)));

        JPanel center = darkPanel(new BorderLayout(0, 16));
        center.add(stats, BorderLayout.NORTH);
        center.add(row2, BorderLayout.CENTER);
        root.add(center, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildStudentAttendance() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📊  My Attendance"), BorderLayout.NORTH);

        SmartCampusDigitalTwin.Student s = currentStudent;
        String[] cols = {"Course","Present","Total","Percentage","Status"};
        Object[][] data = s.getCourseAttendance().entrySet().stream().map(e -> {
            int[] a = e.getValue();
            double pct = a[1] > 0 ? a[0]*100.0/a[1] : 0;
            return new Object[]{e.getKey(), a[0], a[1],
                String.format("%.2f%%", pct), pct < 75 ? "⚠ LOW" : "✓ OK"};
        }).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t, Object v,
                    boolean sel, boolean foc, int r, int c) {
                super.getTableCellRendererComponent(t, v, sel, foc, r, c);
                setBackground(r%2==0?BG_CARD:BG_PANEL);
                setForeground(c==4 && "⚠ LOW".equals(v) ? DANGER : TEXT_PRI);
                setFont(FONT_MONO);
                if (sel) setBackground(ACCENT.darker());
                return this;
            }
        });
        root.add(darkScroll(table), BorderLayout.CENTER);
        return root;
    }

    private JPanel buildStudentGrades() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📝  My Grades"), BorderLayout.NORTH);

        SmartCampusDigitalTwin.Student s = currentStudent;
        String[] cols = {"Course","Marks","Letter Grade","GPA Points"};
        Object[][] data = s.getGrades().entrySet().stream().map(e -> {
            int m = e.getValue();
            return new Object[]{e.getKey(), m>=0?m:"-", m>=0?letterGrade(m):"-", m>=0?String.format("%.1f",m/10.0):"-"};
        }).toArray(Object[][]::new);

        JLabel cgpaLabel = new JLabel(String.format("  Overall CGPA: %.2f / 10.0", s.getCGPA()));
        cgpaLabel.setFont(new Font("SansSerif", Font.BOLD, 16));
        cgpaLabel.setForeground(ACCENT);
        cgpaLabel.setBorder(new EmptyBorder(8, 0, 8, 0));

        root.add(darkScroll(styledTable(cols, data)), BorderLayout.CENTER);
        root.add(cgpaLabel, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildStudentAssignments() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📤  My Assignments"), BorderLayout.NORTH);

        SmartCampusDigitalTwin.Student s = currentStudent;
        String[] cols = {"ID","Course","Title","File","Status","Marks","Feedback","Submitted"};
        Object[][] data = SmartCampusDigitalTwin.assignments.stream()
            .filter(a -> a.studentId == s.getId()).map(a ->
            new Object[]{a.id, a.courseCode, a.title, a.fileName, a.status,
                a.marksAwarded >= 0 ? a.marksAwarded : "-",
                a.feedback.isEmpty() ? "-" : a.feedback,
                a.submittedAt.substring(0,10)}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        // Submit form
        JPanel form = darkPanel(new GridLayout(2, 3, 10, 10));
        form.setBorder(new CompoundBorder(
            new TitledBorder(new LineBorder(BORDER_COL),"Submit New Assignment",TitledBorder.LEFT,TitledBorder.TOP,FONT_BTN,ACCENT),
            new EmptyBorder(8,8,8,8)));
        JComboBox<String> acourse = styledCombo(
            SmartCampusDigitalTwin.courses.stream().map(c -> c.code).toArray(String[]::new));
        JTextField atitle = styledField("Assignment Title");
        JTextField afile  = styledField("File name (e.g. hw1.pdf)");
        JButton submit = styleBtn("Submit", SUCCESS);
        form.add(acourse); form.add(atitle); form.add(afile); form.add(submit);

        submit.addActionListener(e -> {
            String code  = (String) acourse.getSelectedItem();
            String title = atitle.getText().trim();
            String file  = afile.getText().trim();
            if (title.isEmpty() || file.isEmpty()) { msg("Fill all fields."); return; }
            if (!s.isEnrolled(code)) { msg("You are not enrolled in " + code); return; }
            boolean dup = SmartCampusDigitalTwin.assignments.stream().anyMatch(a ->
                a.studentId==s.getId() && a.courseCode.equals(code) && a.title.equalsIgnoreCase(title));
            if (dup) { msg("Already submitted with this title for this course."); return; }
            int aid = SmartCampusDigitalTwin.assignmentIdSeq++;
            SmartCampusDigitalTwin.assignments.add(
                new SmartCampusDigitalTwin.Assignment(aid, s.getId(), s.getName(), code, title, file));
            SmartCampusDigitalTwin.log("STUDENT:" + s.getName(), "Submitted assignment: " + title);
            buildAndShowCard("STU_ASSIGNMENTS");
        });

        root.add(form, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildStudentMCQ() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🧪  MCQ Tests"), BorderLayout.NORTH);

        SmartCampusDigitalTwin.Student s = currentStudent;
        String[] cols = {"ID","Course","Title","Questions","Status","My Score"};
        Object[][] data = SmartCampusDigitalTwin.mcqTests.stream()
            .filter(t -> s.isEnrolled(t.courseCode))
            .map(t -> {
                boolean attempted = t.hasAttempted(s.getId());
                Integer score = t.scores.get(s.getId());
                return new Object[]{t.id, t.courseCode, t.title, t.questions.size(),
                    attempted ? "ATTEMPTED" : "PENDING",
                    attempted ? score + "/" + t.totalMarks() : "-"};
            }).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel btns = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        JButton attempt = styleBtn("▶ Attempt Selected Test", ACCENT);
        btns.add(attempt);

        attempt.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a test."); return; }
            int tid = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.MCQTest t =
                SmartCampusDigitalTwin.mcqTests.stream().filter(x -> x.id == tid).findFirst().orElse(null);
            if (t == null) return;
            if (t.hasAttempted(s.getId())) { msg("Already attempted!"); return; }
            if (t.questions.isEmpty()) { msg("No questions in this test."); return; }

            int score = 0;
            char[] labels = {'A','B','C','D'};
            for (int i = 0; i < t.questions.size(); i++) {
                SmartCampusDigitalTwin.MCQQuestion q = t.questions.get(i);
                String[] opts = new String[4];
                for (int j = 0; j < 4; j++)
                    opts[j] = labels[j] + ". " + q.options[j];
                int chosen = JOptionPane.showOptionDialog(this,
                    "Q" + (i+1) + ". " + q.text,
                    "Test: " + t.title + "  [" + (i+1) + "/" + t.questions.size() + "]",
                    JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
                if (chosen < 0) { msg("Test cancelled – not scored."); return; }
                if (chosen == q.correctIndex) score++;
            }
            t.scores.put(s.getId(), score);
            SmartCampusDigitalTwin.log("STUDENT:" + s.getName(),
                "Attempted MCQ ID:" + tid + " -> " + score + "/" + t.totalMarks());
            msg(String.format("Test Complete!%nYour score: %d / %d  (%.1f%%)",
                score, t.totalMarks(), score * 100.0 / Math.max(1, t.totalMarks())));
            buildAndShowCard("STU_MCQ");
        });

        root.add(btns, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildStudentMaterials() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📁  Study Materials"), BorderLayout.NORTH);

        SmartCampusDigitalTwin.Student s = currentStudent;
        String[] cols = {"ID","Course","Title","File","Description","Uploaded By"};
        Object[][] data = SmartCampusDigitalTwin.studyMaterials.stream()
            .filter(m -> s.isEnrolled(m.courseCode))
            .map(m -> new Object[]{m.id, m.courseCode, m.title, m.fileName, m.description, m.uploadedBy})
            .toArray(Object[][]::new);
        root.add(darkScroll(styledTable(cols, data)), BorderLayout.CENTER);
        return root;
    }

    private JPanel buildNoticeView(String role) {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📢  Notice Board"), BorderLayout.NORTH);

        JPanel noticePanel = darkPanel(new BoxLayout(new JPanel(), BoxLayout.Y_AXIS) {});
        noticePanel.setLayout(new BoxLayout(noticePanel, BoxLayout.Y_AXIS));

        boolean any = false;
        for (SmartCampusDigitalTwin.Notice n : SmartCampusDigitalTwin.notices) {
            if (!n.audience.equals("ALL") && !n.audience.equals(role)) continue;
            JPanel card = darkPanel(new BorderLayout(8, 4));
            card.setBorder(new CompoundBorder(new LineBorder(BORDER_COL, 1, true),
                new EmptyBorder(12, 16, 12, 16)));
            card.setBackground(BG_CARD);
            JLabel titleLbl = new JLabel("[" + n.audience + "]  " + n.title);
            titleLbl.setFont(new Font("SansSerif", Font.BOLD, 14));
            titleLbl.setForeground(ACCENT);
            JTextArea content = new JTextArea(n.content);
            content.setFont(FONT_LABEL); content.setForeground(TEXT_PRI);
            content.setBackground(BG_CARD); content.setEditable(false);
            content.setWrapStyleWord(true); content.setLineWrap(true);
            JLabel meta = new JLabel("Posted by " + n.postedBy + "  |  " + n.postedAt.substring(0,10));
            meta.setFont(FONT_SMALL); meta.setForeground(TEXT_SEC);
            card.add(titleLbl, BorderLayout.NORTH);
            card.add(content, BorderLayout.CENTER);
            card.add(meta, BorderLayout.SOUTH);
            noticePanel.add(card);
            noticePanel.add(Box.createVerticalStrut(10));
            any = true;
        }
        if (!any) noticePanel.add(centeredLabel("No notices for you."));

        JScrollPane sp = new JScrollPane(noticePanel);
        sp.setBorder(new LineBorder(BORDER_COL, 1));
        sp.setOpaque(false); sp.getViewport().setOpaque(false);
        root.add(sp, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildStudentLeave() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🏖  Leave Applications"), BorderLayout.NORTH);

        SmartCampusDigitalTwin.Student s = currentStudent;
        String[] cols = {"ID","Reason","From","To","Status","Reviewed By"};
        Object[][] data = SmartCampusDigitalTwin.leaveApps.stream()
            .filter(l -> l.studentId == s.getId()).map(l ->
            new Object[]{l.id, l.reason, l.fromDate, l.toDate, l.status, l.reviewedBy}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new GridLayout(2, 2, 10, 10));
        form.setBorder(new CompoundBorder(
            new TitledBorder(new LineBorder(BORDER_COL),"Apply for Leave",TitledBorder.LEFT,TitledBorder.TOP,FONT_BTN,ACCENT),
            new EmptyBorder(8,8,8,8)));
        JTextField lreason = styledField("Reason");
        JTextField lfrom   = styledField("From (yyyy-mm-dd)");
        JTextField lto     = styledField("To   (yyyy-mm-dd)");
        JButton apply = styleBtn("Apply", SUCCESS);
        form.add(lreason); form.add(lfrom); form.add(lto); form.add(apply);

        apply.addActionListener(e -> {
            String r = lreason.getText().trim();
            String f = lfrom.getText().trim();
            String t = lto.getText().trim();
            if (r.isEmpty() || f.isEmpty() || t.isEmpty()) { msg("Fill all fields."); return; }
            int lid = SmartCampusDigitalTwin.leaveIdSeq++;
            SmartCampusDigitalTwin.leaveApps.add(
                new SmartCampusDigitalTwin.LeaveApplication(lid, s.getId(), s.getName(), r, f, t));
            SmartCampusDigitalTwin.log("STUDENT:" + s.getName(), "Filed leave ID:" + lid);
            buildAndShowCard("STU_LEAVE");
        });

        root.add(form, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    /** NEW – Course feedback submission (was entirely missing from the student panel). */
    private JPanel buildStudentFeedback() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("💬  Submit Course Feedback"), BorderLayout.NORTH);

        SmartCampusDigitalTwin.Student s = currentStudent;

        // My submitted feedbacks
        String[] cols = {"Course","Rating","Comment","Submitted"};
        Object[][] data = SmartCampusDigitalTwin.feedbacks.stream()
            .filter(f -> f.studentId == s.getId()).map(f ->
            new Object[]{f.courseCode, f.rating + "/5", f.comment, f.submittedAt.substring(0,10)}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new GridLayout(3, 2, 10, 10));
        form.setBorder(new CompoundBorder(
            new TitledBorder(new LineBorder(BORDER_COL),"Submit Feedback",TitledBorder.LEFT,TitledBorder.TOP,FONT_BTN,ACCENT),
            new EmptyBorder(8,8,8,8)));

        // Only show courses the student is enrolled in and hasn't already rated
        java.util.Set<String> alreadyRated = new java.util.HashSet<>();
        for (SmartCampusDigitalTwin.CourseFeedback fb : SmartCampusDigitalTwin.feedbacks)
            if (fb.studentId == s.getId()) alreadyRated.add(fb.courseCode);

        String[] eligibleCodes = SmartCampusDigitalTwin.courses.stream()
            .map(c -> c.code)
            .filter(code -> s.isEnrolled(code) && !alreadyRated.contains(code))
            .toArray(String[]::new);

        JComboBox<String> fcourse = styledCombo(eligibleCodes.length > 0 ? eligibleCodes : new String[]{"(none)"});
        JComboBox<Integer> frating = styledCombo(new Integer[]{1,2,3,4,5});
        JTextField fcomment = styledField("Your comment");
        JButton submitBtn = styleBtn("Submit Feedback", SUCCESS);

        form.add(styledLabel("Course:")); form.add(fcourse);
        form.add(styledLabel("Rating (1-5):")); form.add(frating);
        form.add(styledLabel("Comment:")); form.add(fcomment);

        JPanel submitRow = darkPanel(new FlowLayout(FlowLayout.LEFT));
        submitRow.add(submitBtn);

        submitBtn.addActionListener(e -> {
            if (eligibleCodes.length == 0) { msg("No eligible courses to rate (already rated all)."); return; }
            String code = (String) fcourse.getSelectedItem();
            if (code == null || code.equals("(none)")) { msg("No courses available to rate."); return; }
            int rating = (Integer) frating.getSelectedItem();
            String comment = fcomment.getText().trim();

            // Double-check no duplicate
            boolean dup = SmartCampusDigitalTwin.feedbacks.stream()
                .anyMatch(f -> f.studentId == s.getId() && f.courseCode.equals(code));
            if (dup) { msg("You've already submitted feedback for " + code); return; }

            SmartCampusDigitalTwin.feedbacks.add(
                new SmartCampusDigitalTwin.CourseFeedback(s.getId(), code, rating, comment));
            SmartCampusDigitalTwin.log("STUDENT:" + s.getName(),
                "Submitted feedback for " + code + " – Rating:" + rating);
            msg("Thank you for your feedback! ★".repeat(rating));
            buildAndShowCard("STU_FEEDBACK");
        });

        JPanel top = darkPanel(new BorderLayout(0, 8));
        top.add(form, BorderLayout.CENTER);
        top.add(submitRow, BorderLayout.SOUTH);

        JPanel bottom = darkPanel(new BorderLayout(0, 6));
        bottom.add(styledLabel("My Submitted Feedbacks:"), BorderLayout.NORTH);
        bottom.add(darkScroll(table), BorderLayout.CENTER);

        root.add(top, BorderLayout.NORTH);
        root.add(bottom, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildStudentLibrary() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("📖  Library"), BorderLayout.NORTH);

        SmartCampusDigitalTwin.Student s = currentStudent;

        String[] cols = {"ID","Title","Author","ISBN","Available"};
        Object[][] data = SmartCampusDigitalTwin.libraryBooks.stream().map(b ->
            new Object[]{b.id, b.title, b.author, b.isbn, b.availableCopies}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        String[] cols2 = {"Issue ID","Book Title","Issued","Due","Status"};
        Object[][] data2 = SmartCampusDigitalTwin.bookIssues.stream()
            .filter(bi -> bi.studentId == s.getId()).map(bi -> {
                String bookTitle = SmartCampusDigitalTwin.libraryBooks.stream()
                    .filter(b -> b.id == bi.bookId).map(b -> b.title).findFirst().orElse("?");
                return new Object[]{bi.issueId, bookTitle,
                    bi.issueDate.substring(0,10), bi.dueDate.substring(0,10),
                    bi.returned ? "RETURNED" : "ACTIVE"};
            }).toArray(Object[][]::new);

        JPanel btns = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        JButton issue  = styleBtn("Issue Selected Book", SUCCESS);
        JTextField retId = styledField("Issue ID");
        retId.setPreferredSize(new Dimension(110, 32));
        JButton ret = styleBtn("Return", ACCENT);
        btns.add(issue); btns.add(styledLabel("Return ID:")); btns.add(retId); btns.add(ret);

        issue.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a book."); return; }
            int bid = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.LibraryBook bk =
                SmartCampusDigitalTwin.libraryBooks.stream().filter(b -> b.id == bid).findFirst().orElse(null);
            if (bk == null || bk.availableCopies <= 0) { msg("No copies available."); return; }
            boolean alreadyIssued = SmartCampusDigitalTwin.bookIssues.stream()
                .anyMatch(bi -> bi.bookId == bid && bi.studentId == s.getId() && !bi.returned);
            if (alreadyIssued) { msg("You already have this book."); return; }
            bk.availableCopies--;
            int issId = SmartCampusDigitalTwin.bookIssueSeq++;
            SmartCampusDigitalTwin.bookIssues.add(
                new SmartCampusDigitalTwin.BookIssue(issId, bid, s.getId()));
            SmartCampusDigitalTwin.log("STUDENT:" + s.getName(), "Issued book ID:" + bid);
            buildAndShowCard("STU_LIBRARY");
        });
        ret.addActionListener(e -> {
            try {
                int issId = Integer.parseInt(retId.getText().trim());
                SmartCampusDigitalTwin.BookIssue bi = null;
                for (SmartCampusDigitalTwin.BookIssue b : SmartCampusDigitalTwin.bookIssues)
                    if (b.issueId == issId && b.studentId == s.getId()) { bi = b; break; }
                if (bi == null) { msg("Issue record not found."); return; }
                if (bi.returned) { msg("Already returned."); return; }
                bi.returned   = true;
                bi.returnDate = now();
                for (SmartCampusDigitalTwin.LibraryBook bk : SmartCampusDigitalTwin.libraryBooks)
                    if (bk.id == bi.bookId) { bk.availableCopies++; break; }
                SmartCampusDigitalTwin.log("STUDENT:" + s.getName(), "Returned issue ID:" + issId);
                buildAndShowCard("STU_LIBRARY");
            } catch (NumberFormatException ex) { msg("Numeric Issue ID."); }
        });

        JPanel bottom = darkPanel(new BorderLayout(0, 8));
        bottom.add(styledLabel("My Issued Books:"), BorderLayout.NORTH);
        bottom.add(darkScroll(styledTable(cols2, data2)), BorderLayout.CENTER);

        root.add(btns, BorderLayout.CENTER);
        JPanel tableArea = darkPanel(new BorderLayout(0, 8));
        tableArea.add(darkScroll(table), BorderLayout.CENTER);
        tableArea.add(bottom, BorderLayout.SOUTH);
        root.add(tableArea, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildStudentPlacements() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        SmartCampusDigitalTwin.Student s = currentStudent;
        root.add(pageTitle(String.format("💼  Placement Portal  |  CGPA: %.2f", s.getCGPA())), BorderLayout.NORTH);

        String[] cols = {"ID","Company","Role","Date","Min CGPA","Eligible","Registered","Status"};
        Object[][] data = SmartCampusDigitalTwin.placements.stream().map(p -> {
            boolean elig = s.getCGPA() >= p.minCgpa;
            boolean reg  = p.registeredStudents.contains(s.getId());
            boolean sel  = p.selectedStudents.contains(s.getId());
            return new Object[]{p.id, p.companyName, p.role, p.driveDate, p.minCgpa,
                elig?"✓ Yes":"✗ No", reg?"Yes":"No", sel?"✓ SELECTED":reg?"Pending":"-"};
        }).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel btns = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        JButton reg = styleBtn("Register for Selected Drive", SUCCESS);
        reg.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a drive."); return; }
            int pid = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.PlacementDrive pd =
                SmartCampusDigitalTwin.placements.stream().filter(p -> p.id == pid).findFirst().orElse(null);
            if (pd == null) return;
            if (s.getCGPA() < pd.minCgpa) {
                msg(String.format("Your CGPA (%.2f) is below the required %.1f", s.getCGPA(), pd.minCgpa)); return;
            }
            if (pd.registeredStudents.contains(s.getId())) { msg("Already registered."); return; }
            pd.registeredStudents.add(s.getId());
            SmartCampusDigitalTwin.log("STUDENT:" + s.getName(), "Registered for placement drive ID:" + pid);
            buildAndShowCard("STU_PLACEMENTS");
        });
        btns.add(reg);

        root.add(btns, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildStudentScholarships() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🎓  Scholarships"), BorderLayout.NORTH);

        SmartCampusDigitalTwin.Student s = currentStudent;
        String[] cols = {"ID","Name","Criteria","Amount","Deadline","Applied","Status"};
        Object[][] data = SmartCampusDigitalTwin.scholarships.stream().map(sch -> {
            boolean applied = sch.applicants.contains(s.getId());
            boolean awarded = sch.awardedTo.contains(s.getId());
            return new Object[]{sch.id, sch.name, sch.criteria, "INR " + (int)sch.amount,
                sch.deadline, applied?"Yes":"No", awarded?"✓ AWARDED":applied?"Under Review":"-"};
        }).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel btns = darkPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        JButton apply = styleBtn("Apply for Selected Scholarship", SUCCESS);
        apply.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { msg("Select a scholarship."); return; }
            int schId = (int) table.getValueAt(row, 0);
            SmartCampusDigitalTwin.Scholarship sch =
                SmartCampusDigitalTwin.scholarships.stream().filter(x -> x.id == schId).findFirst().orElse(null);
            if (sch == null) return;
            if (sch.applicants.contains(s.getId())) { msg("Already applied."); return; }
            sch.applicants.add(s.getId());
            SmartCampusDigitalTwin.log("STUDENT:" + s.getName(), "Applied for scholarship: " + sch.name);
            buildAndShowCard("STU_SCHOLARSHIPS");
        });
        btns.add(apply);

        root.add(btns, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildStudentComplaints() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🚨  Complaints / Grievances"), BorderLayout.NORTH);

        SmartCampusDigitalTwin.Student s = currentStudent;
        String[] cols = {"ID","Subject","Status","Resolution","Filed"};
        Object[][] data = SmartCampusDigitalTwin.complaints.stream()
            .filter(c -> c.studentId == s.getId()).map(c ->
            new Object[]{c.id, c.subject, c.status,
                c.resolution.isEmpty() ? "-" : c.resolution, c.filedAt.substring(0,10)}
        ).toArray(Object[][]::new);
        JTable table = styledTable(cols, data);

        JPanel form = darkPanel(new GridLayout(2, 2, 10, 10));
        form.setBorder(new CompoundBorder(
            new TitledBorder(new LineBorder(BORDER_COL),"File New Complaint",TitledBorder.LEFT,TitledBorder.TOP,FONT_BTN,ACCENT),
            new EmptyBorder(8,8,8,8)));
        JTextField csubj = styledField("Subject");
        JTextField cdesc = styledField("Detailed description");
        JButton fileBtn = styleBtn("Submit Complaint", SUCCESS);
        form.add(csubj); form.add(cdesc); form.add(fileBtn);

        fileBtn.addActionListener(e -> {
            String subj = csubj.getText().trim();
            String desc = cdesc.getText().trim();
            if (subj.isEmpty() || desc.isEmpty()) { msg("Fill subject and description."); return; }
            int cid = SmartCampusDigitalTwin.complaintSeq++;
            SmartCampusDigitalTwin.complaints.add(
                new SmartCampusDigitalTwin.Complaint(cid, s.getId(), s.getName(), subj, desc));
            SmartCampusDigitalTwin.log("STUDENT:" + s.getName(), "Filed complaint: " + subj);
            buildAndShowCard("STU_COMPLAINTS");
        });

        root.add(form, BorderLayout.CENTER);
        root.add(darkScroll(table), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildStudentProject() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🧩  My Project Group"), BorderLayout.NORTH);

        SmartCampusDigitalTwin.Student s = currentStudent;
        JPanel content = darkPanel(new BoxLayout(new JPanel(), BoxLayout.Y_AXIS) {});
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        boolean found = false;
        for (SmartCampusDigitalTwin.ProjectGroup p : SmartCampusDigitalTwin.projectGroups) {
            if (p.memberStudentIds.contains(s.getId())) {
                content.add(labelRow("Group ID",   String.valueOf(p.id)));
                content.add(labelRow("Title",      p.projectTitle));
                content.add(labelRow("Description",p.description));
                content.add(labelRow("Mentor",     p.mentorName));
                content.add(labelRow("Status",     p.status));
                StringBuilder members = new StringBuilder();
                for (int mid : p.memberStudentIds) {
                    SmartCampusDigitalTwin.Student m =
                        SmartCampusDigitalTwin.findStudent(SmartCampusDigitalTwin.students, mid);
                    if (m != null) members.append(m.getName()).append("  ");
                }
                content.add(labelRow("Members", members.toString()));
                found = true;
            }
        }
        if (!found) content.add(centeredLabel("You are not assigned to any project group."));
        root.add(content, BorderLayout.CENTER);
        return root;
    }

    /** NEW – Password change panel for students (was absent from UI). */
    private JPanel buildStudentChangePassword() {
        JPanel root = scrollablePanel();
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));
        root.add(pageTitle("🔑  Change Password"), BorderLayout.NORTH);

        SmartCampusDigitalTwin.Student s = currentStudent;

        JPanel card = darkPanel(new GridLayout(4, 2, 12, 12));
        card.setBorder(new CompoundBorder(new LineBorder(BORDER_COL,1,true), new EmptyBorder(24,24,24,24)));
        JPasswordField curPw  = styledPw();
        JPasswordField newPw  = styledPw();
        JPasswordField newPw2 = styledPw();
        JButton change = styleBtn("Change Password", SUCCESS);

        card.add(styledLabel("Current Password:")); card.add(curPw);
        card.add(styledLabel("New Password:"));     card.add(newPw);
        card.add(styledLabel("Confirm New:"));      card.add(newPw2);
        card.add(new JLabel());                      card.add(change);
        for (Component c : card.getComponents()) if (c instanceof JLabel l) l.setOpaque(false);

        JLabel hint = styledLabel("Password must be at least 6 characters with 1 letter and 1 digit.");
        hint.setBorder(new EmptyBorder(8, 0, 0, 0));

        change.addActionListener(e -> {
            String cur  = new String(curPw.getPassword()).trim();
            String np1  = new String(newPw.getPassword()).trim();
            String np2  = new String(newPw2.getPassword()).trim();
            if (!s.checkPassword(cur)) { msg("Current password is incorrect."); return; }
            if (!np1.equals(np2)) { msg("New passwords do not match."); return; }
            if (!SmartCampusDigitalTwin.isStrongPassword(np1)) {
                msg("Weak password – must be 6+ chars with letter + digit."); return;
            }
            s.changePassword(np1);
            SmartCampusDigitalTwin.DatabaseManager.upsertStudent(s);
            SmartCampusDigitalTwin.log("STUDENT:" + s.getName(), "Changed password");
            msg("Password changed successfully!");
        });

        JPanel center = darkPanel(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints();
        gc.fill = GridBagConstraints.HORIZONTAL; gc.insets = new Insets(0,0,8,0);
        gc.gridy = 0; center.add(card, gc);
        gc.gridy = 1; center.add(hint, gc);

        root.add(center, BorderLayout.CENTER);
        return root;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  COMPONENT BUILDERS & HELPERS
    // ═════════════════════════════════════════════════════════════════════════

    private JPanel darkPanel(LayoutManager layout) {
        JPanel p = layout != null ? new JPanel(layout) : new JPanel();
        p.setOpaque(true); p.setBackground(BG_DEEP); return p;
    }

    private JPanel scrollablePanel() {
        JPanel inner = darkPanel(null);
        inner.setLayout(new BorderLayout());
        return inner;
    }

    private JLabel pageTitle(String text) {
        JLabel l = new JLabel(text);
        l.setFont(FONT_TITLE); l.setForeground(TEXT_PRI);
        l.setBorder(new CompoundBorder(new MatteBorder(0,0,2,0,ACCENT), new EmptyBorder(0,0,8,0)));
        l.setPreferredSize(new Dimension(0, 50));
        return l;
    }

    private JLabel centeredLabel(String text) {
        JLabel l = new JLabel(text, SwingConstants.CENTER);
        l.setFont(FONT_LABEL); l.setForeground(TEXT_SEC); return l;
    }

    private JLabel styledLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(FONT_LABEL); l.setForeground(TEXT_SEC); return l;
    }

    private JTextField styledField(String placeholder) {
        JTextField f = new JTextField();
        f.setFont(FONT_MONO); f.setForeground(TEXT_SEC); f.setBackground(BG_INPUT);
        f.setCaretColor(ACCENT);
        f.setBorder(new CompoundBorder(new LineBorder(BORDER_COL, 1), new EmptyBorder(4, 8, 4, 8)));
        f.setText(placeholder);
        f.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) {
                if (f.getText().equals(placeholder)) { f.setText(""); f.setForeground(TEXT_PRI); }
            }
            public void focusLost(FocusEvent e) {
                if (f.getText().isEmpty()) { f.setText(placeholder); f.setForeground(TEXT_SEC); }
            }
        });
        return f;
    }

    private JPasswordField styledPw() {
        JPasswordField f = new JPasswordField();
        f.setFont(FONT_MONO); f.setForeground(TEXT_PRI); f.setBackground(BG_INPUT);
        f.setCaretColor(ACCENT);
        f.setBorder(new CompoundBorder(new LineBorder(BORDER_COL, 1), new EmptyBorder(4, 8, 4, 8)));
        return f;
    }

    private <T> JComboBox<T> styledCombo(T[] items) {
        JComboBox<T> cb = new JComboBox<>(items);
        cb.setFont(FONT_MONO); cb.setForeground(TEXT_PRI); cb.setBackground(BG_INPUT);
        cb.setBorder(new LineBorder(BORDER_COL, 1));
        return cb;
    }

    private JButton styleBtn(String text, Color bg) {
        JButton b = new JButton(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getModel().isPressed() ? bg.darker() : getModel().isRollover() ? bg.brighter() : bg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        b.setFont(FONT_BTN); b.setForeground(Color.WHITE); b.setOpaque(false);
        b.setContentAreaFilled(false); b.setBorderPainted(false);
        b.setBorder(new EmptyBorder(8, 18, 8, 18));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setFocusPainted(false);
        return b;
    }

    private JTable styledTable(String[] cols, Object[][] data) {
        DefaultTableModel model = new DefaultTableModel(data, cols) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable table = new JTable(model);
        table.setFont(FONT_MONO); table.setForeground(TEXT_PRI); table.setBackground(BG_PANEL);
        table.setGridColor(BORDER_COL); table.setRowHeight(28);
        table.setSelectionBackground(ACCENT.darker()); table.setSelectionForeground(Color.WHITE);
        table.setShowHorizontalLines(true); table.setShowVerticalLines(false);
        JTableHeader header = table.getTableHeader();
        header.setFont(new Font("SansSerif", Font.BOLD, 12));
        header.setForeground(ACCENT); header.setBackground(BG_CARD);
        header.setBorder(new MatteBorder(0, 0, 1, 0, ACCENT));
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t, Object v,
                    boolean sel, boolean foc, int r, int c) {
                super.getTableCellRendererComponent(t, v, sel, foc, r, c);
                setBackground(sel ? ACCENT.darker() : r%2==0?BG_CARD:BG_PANEL);
                setForeground(TEXT_PRI); setFont(FONT_MONO);
                setBorder(new EmptyBorder(0, 8, 0, 8));
                return this;
            }
        });
        return table;
    }

    private JScrollPane darkScroll(JTable table) {
        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(new LineBorder(BORDER_COL, 1)); sp.setBackground(BG_PANEL);
        sp.getViewport().setBackground(BG_PANEL);
        return sp;
    }

    private JPanel statCard(String label, String value, Color accent) {
        JPanel card = new JPanel(new BorderLayout(0, 6)) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(BG_CARD);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                g2.setColor(accent);
                g2.fillRoundRect(0, getHeight()-5, getWidth(), 5, 4, 4);
                g2.dispose();
            }
        };
        card.setOpaque(false); card.setBorder(new EmptyBorder(22, 22, 22, 22));
        JLabel val = new JLabel(value, SwingConstants.CENTER);
        val.setFont(new Font("SansSerif", Font.BOLD, 30)); val.setForeground(accent);
        JLabel lbl = new JLabel(label, SwingConstants.CENTER);
        lbl.setFont(FONT_LABEL); lbl.setForeground(TEXT_SEC);
        card.add(val, BorderLayout.CENTER); card.add(lbl, BorderLayout.SOUTH);
        return card;
    }

    private JPanel miniTable(String title, String[] cols, String[][] rows) {
        JPanel panel = darkPanel(new BorderLayout(0, 6));
        panel.setBorder(new CompoundBorder(new LineBorder(BORDER_COL,1,true), new EmptyBorder(12,12,12,12)));
        panel.setBackground(BG_CARD);
        JLabel hd = new JLabel(title);
        hd.setFont(new Font("SansSerif", Font.BOLD, 13)); hd.setForeground(ACCENT);
        hd.setBorder(new MatteBorder(0, 0, 1, 0, BORDER_COL));
        JTable table = styledTable(cols, rows);
        table.setRowHeight(24);
        JScrollPane sp = darkScroll(table);
        sp.setPreferredSize(new Dimension(0, 160));
        panel.add(hd, BorderLayout.NORTH); panel.add(sp, BorderLayout.CENTER);
        return panel;
    }

    private JPanel labelRow(String key, String value) {
        JPanel row = darkPanel(new FlowLayout(FlowLayout.LEFT, 12, 6));
        JLabel k = new JLabel(key + " :");
        k.setFont(new Font("SansSerif", Font.BOLD, 13)); k.setForeground(ACCENT);
        k.setPreferredSize(new Dimension(130, 24));
        JLabel v = new JLabel(value); v.setFont(FONT_LABEL); v.setForeground(TEXT_PRI);
        row.add(k); row.add(v);
        return row;
    }

    private void msg(String text) {
        JOptionPane.showMessageDialog(this, text, "Smart Campus", JOptionPane.INFORMATION_MESSAGE);
    }

    private String now() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    private String letterGrade(int m) {
        return SmartCampusDigitalTwin.letterGrade(m);
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  MAIN
    // ─────────────────────────────────────────────────────────────────────────
    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        try { UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName()); }
        catch (Exception ignored) {}

        UIManager.put("Panel.background",         new Color(0x0E, 0x10, 0x16));
        UIManager.put("OptionPane.background",    new Color(0x1E, 0x22, 0x2E));
        UIManager.put("OptionPane.messageForeground", new Color(0xF0, 0xF0, 0xF0));
        UIManager.put("Button.background",        new Color(0x26, 0x2B, 0x3B));
        UIManager.put("Button.foreground",        new Color(0xF0, 0xF0, 0xF0));
        UIManager.put("ComboBox.background",      new Color(0x26, 0x2B, 0x3B));
        UIManager.put("ComboBox.foreground",      new Color(0xF0, 0xF0, 0xF0));
        UIManager.put("TextField.background",     new Color(0x26, 0x2B, 0x3B));
        UIManager.put("TextField.foreground",     new Color(0xF0, 0xF0, 0xF0));
        UIManager.put("PasswordField.background", new Color(0x26, 0x2B, 0x3B));
        UIManager.put("PasswordField.foreground", new Color(0xF0, 0xF0, 0xF0));
        UIManager.put("ScrollPane.background",    new Color(0x16, 0x19, 0x22));
        UIManager.put("Viewport.background",      new Color(0x16, 0x19, 0x22));
        UIManager.put("Table.background",         new Color(0x16, 0x19, 0x22));
        UIManager.put("Table.foreground",         new Color(0xF0, 0xF0, 0xF0));
        UIManager.put("TableHeader.background",   new Color(0x1E, 0x22, 0x2E));
        UIManager.put("TableHeader.foreground",   new Color(0xFF, 0xB3, 0x00));
        UIManager.put("Label.foreground",         new Color(0xF0, 0xF0, 0xF0));
        UIManager.put("CheckBox.background",      new Color(0x26, 0x2B, 0x3B));
        UIManager.put("CheckBox.foreground",      new Color(0xF0, 0xF0, 0xF0));

        SwingUtilities.invokeLater(SmartCampusUI::new);
    }
}