import java.util.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.io.*;
import java.sql.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

public class SmartCampusDigitalTwin {

    // ── Constants ────────────────────────────────────────────────────────────
    static final String ADMIN_PASSWORD  = "superadmin1";
    static final int    MAX_WRONG       = 3;
    static final DateTimeFormatter TS   =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    static final List<String> auditLog  = new ArrayList<>();

    // ── File-persistence paths ────────────────────────────────────────────────
    static final String DATA_DIR        = "campus_data" + File.separator;
    static final String FILE_STUDENTS   = DATA_DIR + "students.csv";
    static final String FILE_FACULTY    = DATA_DIR + "faculty.csv";
    static final String FILE_COURSES    = DATA_DIR + "courses.csv";
    static final String FILE_CLASSROOMS = DATA_DIR + "classrooms.csv";
    static final String FILE_ATTENDANCE = DATA_DIR + "attendance.csv";
    static final String FILE_GRADES     = DATA_DIR + "grades.csv";
    static final String FILE_AUDIT      = DATA_DIR + "audit.log";

    static final String DB_URL  = "jdbc:mysql://localhost:3306/smart_campus?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
    static final String DB_USER = "root";
    static final String DB_PASS = "1234";

    // ── NEW FEATURE : Global in-memory stores (in-session persistence) ────────
    static final List<Assignment>       assignments    = new ArrayList<>();
    static final List<MCQTest>          mcqTests       = new ArrayList<>();
    static final List<ProjectGroup>     projectGroups  = new ArrayList<>();
    static final List<Notice>           notices        = new ArrayList<>();
    static final List<LeaveApplication> leaveApps      = new ArrayList<>();
    static final List<StudyMaterial>    studyMaterials = new ArrayList<>();
    static final List<CourseFeedback>   feedbacks      = new ArrayList<>();
    static final List<ExamSchedule>     examSchedules  = new ArrayList<>();
    static final List<LibraryBook>      libraryBooks   = new ArrayList<>();
    static final List<BookIssue>        bookIssues     = new ArrayList<>();
    static final List<PlacementDrive>   placements     = new ArrayList<>();
    static final List<Scholarship>      scholarships   = new ArrayList<>();
    static final List<Complaint>        complaints     = new ArrayList<>();

    // ── Primary Data Stores (Moved from local to static) ──────────────────────
    static final List<Student>          students       = new ArrayList<>();
    static final List<Faculty>          faculties      = new ArrayList<>();
    static final List<Course>           courses        = new ArrayList<>();
    static final List<Classroom>        classrooms     = new ArrayList<>();

    // ── Auto-increment ID counters ────────────────────────────────────────────
    static int assignmentIdSeq = 1;
    static int mcqTestIdSeq    = 1;
    static int projectGroupSeq = 1;
    static int noticeIdSeq     = 1;
    static int leaveIdSeq      = 1;
    static int materialIdSeq   = 1;
    static int examSchedSeq    = 1;
    static int libBookSeq      = 1;
    static int bookIssueSeq    = 1;
    static int placementSeq    = 1;
    static int scholarshipSeq  = 1;
    static int complaintSeq    = 1;


    // ════════════════════════════════════════════════════════════════════════
    //  ENTITY : Course
    // ════════════════════════════════════════════════════════════════════════
    static class Course {
        String code;
        String name;
        String facultyName;
        int    totalClasses;
        List<String> timetableSlots = new ArrayList<>();

        Course(String code, String name, String facultyName) {
            this.code        = code;
            this.name        = name;
            this.facultyName = facultyName;
        }

        void addSlot(String slot) { timetableSlots.add(slot); }

        @Override public String toString() {
            return code + " - " + name + " [" + facultyName + "]";
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  ENTITY : Classroom
    // ════════════════════════════════════════════════════════════════════════
    static class Classroom {
        String  roomId;
        String  building;
        int     capacity;
        boolean isOccupied;
        String  currentCourse;

        Classroom(String roomId, String building, int capacity) {
            this.roomId        = roomId;
            this.building      = building;
            this.capacity      = capacity;
            this.isOccupied    = false;
            this.currentCourse = "";
        }

        synchronized void occupy(String courseCode) {
            isOccupied    = true;
            currentCourse = courseCode;
        }

        synchronized void vacate() {
            isOccupied    = false;
            currentCourse = "";
        }

        @Override public String toString() {
            String status = isOccupied ? "[IN USE: " + currentCourse + "]" : "[Available]";
            return roomId + " | " + building + " | Cap:" + capacity + " " + status;
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  ENTITY : Faculty
    // ════════════════════════════════════════════════════════════════════════
    static class Faculty {
        int    id;
        String name;
        String password;
        String department;

        Faculty(int id, String name, String password, String department) {
            this.id         = id;
            this.name       = name;
            this.password   = password;
            this.department = department;
        }

        boolean checkPassword(String p) { return password.equals(p); }
        void    setPassword(String p)   { password = p; }

        @Override public String toString() {
            return "ID:" + id + " | " + name + " | Dept:" + department;
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  ENTITY : Student
    // ════════════════════════════════════════════════════════════════════════
    static class Student {
        private int    id;
        private String name;
        String  password;
        String  recoveryOtp;
        int     wrongAttempts;
        boolean locked;

        private final Map<String, int[]>   courseAttendance = new LinkedHashMap<>();
        private final Map<String, Integer> grades           = new LinkedHashMap<>();
        private final List<String>         history          = new ArrayList<>();

        Student(int id, String name, String password, String recoveryOtp) {
            this.id          = id;
            this.name        = name;
            this.password    = password;
            this.recoveryOtp = recoveryOtp;
        }

        public int    getId()       { return id; }
        public String getName()     { return name; }
        public boolean isLocked()   { return locked; }
        public void setName(String n) { name = n; }

        public void enrollCourse(String code) {
            courseAttendance.putIfAbsent(code, new int[]{0, 0});
            grades.putIfAbsent(code, -1);
        }

        public boolean isEnrolled(String code) {
            return courseAttendance.containsKey(code);
        }

        public void markPresent(String code) {
            int[] a = courseAttendance.get(code);
            if (a != null) { a[0]++; a[1]++; }
            history.add(LocalDateTime.now().format(TS) + " | " + code + " | PRESENT");
        }

        public void markAbsent(String code) {
            int[] a = courseAttendance.get(code);
            if (a != null) a[1]++;
            history.add(LocalDateTime.now().format(TS) + " | " + code + " | ABSENT");
        }

        public double getPercentage(String code) {
            int[] a = courseAttendance.get(code);
            if (a == null || a[1] == 0) return 0;
            return (a[0] * 100.0) / a[1];
        }

        public double getOverallPercentage() {
            int p = 0, t = 0;
            for (int[] a : courseAttendance.values()) { p += a[0]; t += a[1]; }
            return t == 0 ? 0 : (p * 100.0) / t;
        }

        /** Rough CGPA: average of graded courses mapped to 10-point scale. */
        public double getCGPA() {
            int total = 0, count = 0;
            for (int m : grades.values()) {
                if (m >= 0) { total += m; count++; }
            }
            if (count == 0) return 0.0;
            return (total / (double) count) / 10.0;
        }

        public void  setGrade(String code, int marks) {
            if (grades.containsKey(code)) grades.put(code, marks);
        }
        public int   getGrade(String code) { return grades.getOrDefault(code, -1); }

        public Map<String, int[]>   getCourseAttendance() { return courseAttendance; }
        public Map<String, Integer> getGrades()           { return grades; }
        public List<String>         getHistory()          { return history; }

        public boolean checkPassword(String pass) {
            if (locked) return false;
            if (password.equals(pass)) { wrongAttempts = 0; return true; }
            if (++wrongAttempts >= MAX_WRONG) locked = true;
            return false;
        }

        public boolean verifyOtp(String otp) { return recoveryOtp.equals(otp); }
        public void resetPassword(String np) { password = np; wrongAttempts = 0; locked = false; }
        public void changePassword(String np) { password = np; }
        public void unlockAccount()           { locked = false; wrongAttempts = 0; }
        public int  getRemainingAttempts()    { return MAX_WRONG - wrongAttempts; }

        public void showDetails() {
            System.out.println("ID      : " + id);
            System.out.println("Name    : " + name);
            System.out.println("Locked  : " + (locked ? "YES" : "No"));
            System.out.printf ("Overall : %.2f%%%n", getOverallPercentage());
            System.out.printf ("CGPA    : %.2f%n",   getCGPA());
        }

        public void showCourseAttendance() {
            System.out.println("\nCourse-wise Attendance:");
            System.out.println("  " + "-".repeat(58));
            System.out.printf("  %-8s %-8s %-8s %-8s%n", "Code", "Present", "Total", "Pct%");
            System.out.println("  " + "-".repeat(58));
            for (Map.Entry<String, int[]> e : courseAttendance.entrySet()) {
                int[]  a   = e.getValue();
                double pct = getPercentage(e.getKey());
                String w   = (pct < 75 && a[1] > 0) ? " ⚠ Low!" : "";
                System.out.printf("  %-8s %-8d %-8d %.2f%%%s%n",
                        e.getKey(), a[0], a[1], pct, w);
            }
            System.out.println("  " + "-".repeat(58));
        }

        public void showGrades() {
            System.out.println("\nGrades:");
            System.out.println("  " + "-".repeat(36));
            System.out.printf("  %-8s %-10s %-6s%n", "Code", "Marks", "Grade");
            System.out.println("  " + "-".repeat(36));
            for (Map.Entry<String, Integer> e : grades.entrySet()) {
                int m = e.getValue();
                System.out.printf("  %-8s %-10s %-6s%n",
                        e.getKey(),
                        m == -1 ? "-" : String.valueOf(m),
                        m == -1 ? "-" : letterGrade(m));
            }
            System.out.println("  " + "-".repeat(36));
        }

        public void showHistory() {
            System.out.println("\nAttendance History:");
            if (history.isEmpty()) { System.out.println("  None."); return; }
            for (String h : history) System.out.println("  " + h);
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  NEW ENTITY : Assignment  (Feature 1 – Student uploads assignment)
    // ════════════════════════════════════════════════════════════════════════
    static class Assignment {
        int    id;
        int    studentId;
        String studentName;
        String courseCode;
        String title;
        String fileName;        // simulated file path / name
        String submittedAt;
        String status;          // "SUBMITTED" | "GRADED"
        int    marksAwarded;    // -1 = not yet graded
        String feedback;

        Assignment(int id, int studentId, String studentName,
                   String courseCode, String title, String fileName) {
            this.id          = id;
            this.studentId   = studentId;
            this.studentName = studentName;
            this.courseCode  = courseCode;
            this.title       = title;
            this.fileName    = fileName;
            this.submittedAt = LocalDateTime.now().format(TS);
            this.status      = "SUBMITTED";
            this.marksAwarded = -1;
            this.feedback    = "";
        }

        @Override public String toString() {
            return String.format("ID:%-3d | Std:%-5d %-15s | Course:%-6s | Title:%-20s | File:%-20s | %s",
                    id, studentId, studentName, courseCode, title, fileName, status);
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  NEW ENTITIES : MCQQuestion & MCQTest  (Feature 2 – MCQ Tests)
    // ════════════════════════════════════════════════════════════════════════
    static class MCQQuestion {
        String   text;
        String[] options;       // always 4 options labelled A-D
        int      correctIndex;  // 0 = A, 1 = B, 2 = C, 3 = D

        MCQQuestion(String text, String[] options, int correctIndex) {
            this.text         = text;
            this.options      = options;
            this.correctIndex = correctIndex;
        }
    }

    static class MCQTest {
        int                    id;
        String                 courseCode;
        String                 title;
        List<MCQQuestion>      questions = new ArrayList<>();
        Map<Integer, Integer>  scores    = new LinkedHashMap<>(); // studentId → score
        String                 createdBy;
        String                 createdAt;

        MCQTest(int id, String courseCode, String title, String createdBy) {
            this.id         = id;
            this.courseCode = courseCode;
            this.title      = title;
            this.createdBy  = createdBy;
            this.createdAt  = LocalDateTime.now().format(TS);
        }

        boolean hasAttempted(int studentId) { return scores.containsKey(studentId); }
        int     totalMarks()                { return questions.size(); }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  NEW ENTITY : ProjectGroup  (Feature 3 – Group Projects)
    // ════════════════════════════════════════════════════════════════════════
    static class ProjectGroup {
        int           id;
        String        projectTitle;
        String        description;
        int           mentorFacultyId;
        String        mentorName;
        List<Integer> memberStudentIds = new ArrayList<>();
        String        status;          // "ACTIVE" | "COMPLETED"
        String        createdAt;

        ProjectGroup(int id, String projectTitle, String description,
                     int mentorFacultyId, String mentorName) {
            this.id             = id;
            this.projectTitle   = projectTitle;
            this.description    = description;
            this.mentorFacultyId = mentorFacultyId;
            this.mentorName     = mentorName;
            this.status         = "ACTIVE";
            this.createdAt      = LocalDateTime.now().format(TS);
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  NEW ENTITY : Notice  (Feature 4 – Notice Board)
    // ════════════════════════════════════════════════════════════════════════
    static class Notice {
        int    id;
        String title;
        String content;
        String postedBy;
        String postedAt;
        String audience;   // "ALL" | "STUDENT" | "FACULTY"

        Notice(int id, String title, String content, String postedBy, String audience) {
            this.id       = id;
            this.title    = title;
            this.content  = content;
            this.postedBy = postedBy;
            this.postedAt = LocalDateTime.now().format(TS);
            this.audience = audience;
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  NEW ENTITY : LeaveApplication  (Feature 5 – Leave Applications)
    // ════════════════════════════════════════════════════════════════════════
    static class LeaveApplication {
        int    id;
        int    studentId;
        String studentName;
        String reason;
        String fromDate;
        String toDate;
        String status;      // "PENDING" | "APPROVED" | "REJECTED"
        String reviewedBy;
        String filedAt;

        LeaveApplication(int id, int studentId, String studentName,
                         String reason, String fromDate, String toDate) {
            this.id          = id;
            this.studentId   = studentId;
            this.studentName = studentName;
            this.reason      = reason;
            this.fromDate    = fromDate;
            this.toDate      = toDate;
            this.status      = "PENDING";
            this.reviewedBy  = "";
            this.filedAt     = LocalDateTime.now().format(TS);
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  NEW ENTITY : StudyMaterial  (Feature 6 – Study Material Upload)
    // ════════════════════════════════════════════════════════════════════════
    static class StudyMaterial {
        int    id;
        String courseCode;
        String title;
        String fileName;      // simulated
        String description;
        String uploadedBy;
        String uploadedAt;

        StudyMaterial(int id, String courseCode, String title,
                      String fileName, String description, String uploadedBy) {
            this.id          = id;
            this.courseCode  = courseCode;
            this.title       = title;
            this.fileName    = fileName;
            this.description = description;
            this.uploadedBy  = uploadedBy;
            this.uploadedAt  = LocalDateTime.now().format(TS);
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  NEW ENTITY : CourseFeedback  (Feature 7 – Course Feedback)
    // ════════════════════════════════════════════════════════════════════════
    static class CourseFeedback {
        int    studentId;
        String courseCode;
        int    rating;        // 1-5 stars
        String comment;
        String submittedAt;

        CourseFeedback(int studentId, String courseCode, int rating, String comment) {
            this.studentId   = studentId;
            this.courseCode  = courseCode;
            this.rating      = rating;
            this.comment     = comment;
            this.submittedAt = LocalDateTime.now().format(TS);
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  NEW ENTITY : ExamSchedule  (Feature 8 – Exam Timetable)
    // ════════════════════════════════════════════════════════════════════════
    static class ExamSchedule {
        int    id;
        String courseCode;
        String courseName;
        String examDate;
        String startTime;
        String duration;
        String venue;
        String examType;    // "MID-TERM" | "END-TERM" | "QUIZ"

        ExamSchedule(int id, String courseCode, String courseName,
                     String examDate, String startTime, String duration,
                     String venue, String examType) {
            this.id         = id;
            this.courseCode = courseCode;
            this.courseName = courseName;
            this.examDate   = examDate;
            this.startTime  = startTime;
            this.duration   = duration;
            this.venue      = venue;
            this.examType   = examType;
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  NEW ENTITIES : LibraryBook & BookIssue  (Feature 9 – Library)
    // ════════════════════════════════════════════════════════════════════════
    static class LibraryBook {
        int    id;
        String title;
        String author;
        String isbn;
        int    totalCopies;
        int    availableCopies;

        LibraryBook(int id, String title, String author, String isbn, int totalCopies) {
            this.id              = id;
            this.title           = title;
            this.author          = author;
            this.isbn            = isbn;
            this.totalCopies     = totalCopies;
            this.availableCopies = totalCopies;
        }

        @Override public String toString() {
            return String.format("ID:%-4d | %-35s | %-22s | ISBN:%-14s | Available:%d/%d",
                    id, title, author, isbn, availableCopies, totalCopies);
        }
    }

    static class BookIssue {
        int     issueId;
        int     bookId;
        int     studentId;
        String  issueDate;
        String  dueDate;
        String  returnDate;
        boolean returned;

        BookIssue(int issueId, int bookId, int studentId) {
            this.issueId    = issueId;
            this.bookId     = bookId;
            this.studentId  = studentId;
            this.issueDate  = LocalDateTime.now().format(TS);
            this.dueDate    = LocalDateTime.now().plusDays(14).format(TS);
            this.returnDate = "";
            this.returned   = false;
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  NEW ENTITY : PlacementDrive  (Feature 10 – Placement Portal)
    // ════════════════════════════════════════════════════════════════════════
    static class PlacementDrive {
        int           id;
        String        companyName;
        String        role;
        String        driveDate;
        double        minCgpa;
        String        description;
        List<Integer> registeredStudents = new ArrayList<>();
        List<Integer> selectedStudents   = new ArrayList<>();

        PlacementDrive(int id, String companyName, String role,
                       String driveDate, double minCgpa, String description) {
            this.id          = id;
            this.companyName = companyName;
            this.role        = role;
            this.driveDate   = driveDate;
            this.minCgpa     = minCgpa;
            this.description = description;
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  NEW ENTITY : Scholarship  (Feature 11 – Scholarship Tracking)
    // ════════════════════════════════════════════════════════════════════════
    static class Scholarship {
        int           id;
        String        name;
        String        criteria;
        double        amount;
        String        deadline;
        List<Integer> applicants = new ArrayList<>();
        List<Integer> awardedTo  = new ArrayList<>();

        Scholarship(int id, String name, String criteria,
                    double amount, String deadline) {
            this.id       = id;
            this.name     = name;
            this.criteria = criteria;
            this.amount   = amount;
            this.deadline = deadline;
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  NEW ENTITY : Complaint  (Feature 12 – Grievance System)
    // ════════════════════════════════════════════════════════════════════════
    static class Complaint {
        int    id;
        int    studentId;
        String studentName;
        String subject;
        String description;
        String status;      // "OPEN" | "IN_REVIEW" | "RESOLVED"
        String resolution;
        String filedAt;

        Complaint(int id, int studentId, String studentName,
                  String subject, String description) {
            this.id          = id;
            this.studentId   = studentId;
            this.studentName = studentName;
            this.subject     = subject;
            this.description = description;
            this.status      = "OPEN";
            this.resolution  = "";
            this.filedAt     = LocalDateTime.now().format(TS);
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  MULTITHREADING : ClassSession
    // ════════════════════════════════════════════════════════════════════════
    static class ClassSession implements Runnable {
        private final Course            course;
        private final Classroom         room;
        private final List<Student>     enrolled;
        private final int               durationSeconds;
        private final AtomicBoolean     running    = new AtomicBoolean(false);
        private final ReentrantLock     lock       = new ReentrantLock();
        private final List<String>      sessionLog = new ArrayList<>();

        ClassSession(Course course, Classroom room,
                     List<Student> enrolled, int durationSeconds) {
            this.course          = course;
            this.room            = room;
            this.enrolled        = enrolled;
            this.durationSeconds = durationSeconds;
        }

        @Override
        public void run() {
            running.set(true);
            room.occupy(course.code);
            String startMsg = "[SESSION] START  | " + course.code
                    + " | Room:" + room.roomId
                    + " | Students:" + enrolled.size()
                    + " | " + LocalDateTime.now().format(TS);
            sessionLog.add(startMsg);
            System.out.println("  " + startMsg);

            try {
                Thread.sleep(durationSeconds * 1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                sessionLog.add("[SESSION] INTERRUPTED | " + course.code);
            }

            lock.lock();
            try {
                course.totalClasses++;
                for (Student s : enrolled)
                    if (s.isEnrolled(course.code)) s.markPresent(course.code);
            } finally { lock.unlock(); }

            room.vacate();
            String endMsg = "[SESSION] END    | " + course.code
                    + " | Room:" + room.roomId
                    + " | " + LocalDateTime.now().format(TS);
            sessionLog.add(endMsg);
            System.out.println("  " + endMsg);
            running.set(false);
        }

        public boolean isRunning()          { return running.get(); }
        public List<String> getLog()        { return sessionLog; }
        public String       getCourseCode() { return course.code; }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  MULTITHREADING : ConcurrencySimulator
    // ════════════════════════════════════════════════════════════════════════
    static class ConcurrencySimulator {
        private final ExecutorService    pool;
        private final List<ClassSession> activeSessions = new ArrayList<>();

        ConcurrencySimulator(int maxConcurrentSessions) {
            pool = Executors.newFixedThreadPool(maxConcurrentSessions);
        }

        void startSession(Course course, Classroom room,
                          List<Student> enrolled, int durationSeconds) {
            if (room.isOccupied) {
                System.out.println("  Room " + room.roomId
                        + " is already occupied. Cannot start " + course.code + ".");
                return;
            }
            ClassSession session = new ClassSession(course, room, enrolled, durationSeconds);
            activeSessions.add(session);
            pool.submit(session);
            log("SIMULATOR", "Session started: " + course.code + " in room " + room.roomId);
        }

        void awaitAll() {
            pool.shutdown();
            try {
                if (!pool.awaitTermination(60, TimeUnit.SECONDS))
                    pool.shutdownNow();
            } catch (InterruptedException e) {
                pool.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }

        void showStatus() {
            separator("CONCURRENT SESSION STATUS");
            if (activeSessions.isEmpty()) { System.out.println("  No sessions have been run yet."); return; }
            for (ClassSession s : activeSessions) {
                System.out.println("  Course: " + s.getCourseCode() + " | Running: " + s.isRunning());
                for (String line : s.getLog()) System.out.println("    " + line);
            }
        }

        boolean isShutdown() { return pool.isShutdown(); }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FILE HANDLING : FileHandler
    // ════════════════════════════════════════════════════════════════════════
    static class FileHandler {

        static void initDir() { new File(DATA_DIR).mkdirs(); }

        // ── Students ─────────────────────────────────────────────────────────
        static void saveStudents(List<Student> students) {
            try (PrintWriter pw = new PrintWriter(new FileWriter(FILE_STUDENTS))) {
                pw.println("id,name,password,recoveryOtp,locked,wrongAttempts");
                for (Student s : students) {
                    pw.println(s.getId() + "," + escape(s.getName()) + ","
                            + escape(s.password) + "," + escape(s.recoveryOtp) + ","
                            + s.isLocked() + "," + s.wrongAttempts);
                }
            } catch (IOException e) {
                System.err.println("[FileHandler] Cannot save students: " + e.getMessage());
            }
        }

        static void loadStudents(List<Student> students, List<Course> courses) {
            File f = new File(FILE_STUDENTS);
            if (!f.exists()) return;
            try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                br.readLine();
                String line;
                while ((line = br.readLine()) != null) {
                    String[] p = splitCsv(line);
                    if (p.length < 6) continue;
                    int     id    = Integer.parseInt(p[0].trim());
                    String  name  = p[1].trim();
                    String  pass  = p[2].trim();
                    String  otp   = p[3].trim();
                    boolean lk    = Boolean.parseBoolean(p[4].trim());
                    int     wrong = Integer.parseInt(p[5].trim());
                    Student s = new Student(id, name, pass, otp);
                    s.locked        = lk;
                    s.wrongAttempts = wrong;
                    for (Course c : courses) s.enrollCourse(c.code);
                    students.add(s);
                }
            } catch (IOException | NumberFormatException e) {
                System.err.println("[FileHandler] Error loading students: " + e.getMessage());
            }
        }

        // ── Attendance ───────────────────────────────────────────────────────
        static void saveAttendance(List<Student> students) {
            try (PrintWriter pw = new PrintWriter(new FileWriter(FILE_ATTENDANCE))) {
                pw.println("studentId,courseCode,present,total");
                for (Student s : students)
                    for (Map.Entry<String, int[]> e : s.getCourseAttendance().entrySet())
                        pw.println(s.getId() + "," + e.getKey() + ","
                                + e.getValue()[0] + "," + e.getValue()[1]);
            } catch (IOException e) {
                System.err.println("[FileHandler] Cannot save attendance: " + e.getMessage());
            }
        }

        static void loadAttendance(List<Student> students) {
            File f = new File(FILE_ATTENDANCE);
            if (!f.exists()) return;
            try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                br.readLine();
                String line;
                while ((line = br.readLine()) != null) {
                    String[] p = splitCsv(line);
                    if (p.length < 4) continue;
                    int    sid   = Integer.parseInt(p[0].trim());
                    String code  = p[1].trim();
                    int    pres  = Integer.parseInt(p[2].trim());
                    int    total = Integer.parseInt(p[3].trim());
                    Student s = findStudent(students, sid);
                    if (s != null) {
                        int[] a = s.getCourseAttendance().get(code);
                        if (a != null) { a[0] = pres; a[1] = total; }
                    }
                }
            } catch (IOException | NumberFormatException e) {
                System.err.println("[FileHandler] Error loading attendance: " + e.getMessage());
            }
        }

        // ── Grades ───────────────────────────────────────────────────────────
        static void saveGrades(List<Student> students) {
            try (PrintWriter pw = new PrintWriter(new FileWriter(FILE_GRADES))) {
                pw.println("studentId,courseCode,marks");
                for (Student s : students)
                    for (Map.Entry<String, Integer> e : s.getGrades().entrySet())
                        pw.println(s.getId() + "," + e.getKey() + "," + e.getValue());
            } catch (IOException e) {
                System.err.println("[FileHandler] Cannot save grades: " + e.getMessage());
            }
        }

        static void loadGrades(List<Student> students) {
            File f = new File(FILE_GRADES);
            if (!f.exists()) return;
            try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                br.readLine();
                String line;
                while ((line = br.readLine()) != null) {
                    String[] p = splitCsv(line);
                    if (p.length < 3) continue;
                    int    sid   = Integer.parseInt(p[0].trim());
                    String code  = p[1].trim();
                    int    marks = Integer.parseInt(p[2].trim());
                    Student s = findStudent(students, sid);
                    if (s != null && s.getGrades().containsKey(code))
                        s.getGrades().put(code, marks);
                }
            } catch (IOException | NumberFormatException e) {
                System.err.println("[FileHandler] Error loading grades: " + e.getMessage());
            }
        }

        // ── Faculty ──────────────────────────────────────────────────────────
        static void saveFaculty(List<Faculty> faculties) {
            try (PrintWriter pw = new PrintWriter(new FileWriter(FILE_FACULTY))) {
                pw.println("id,name,password,department");
                for (Faculty f : faculties)
                    pw.println(f.id + "," + escape(f.name) + ","
                            + escape(f.password) + "," + escape(f.department));
            } catch (IOException e) {
                System.err.println("[FileHandler] Cannot save faculty: " + e.getMessage());
            }
        }

        static void loadFaculty(List<Faculty> faculties) {
            File f = new File(FILE_FACULTY);
            if (!f.exists()) return;
            try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                br.readLine();
                String line;
                while ((line = br.readLine()) != null) {
                    String[] p = splitCsv(line);
                    if (p.length < 4) continue;
                    faculties.add(new Faculty(Integer.parseInt(p[0].trim()),
                            p[1].trim(), p[2].trim(), p[3].trim()));
                }
            } catch (IOException | NumberFormatException e) {
                System.err.println("[FileHandler] Error loading faculty: " + e.getMessage());
            }
        }

        // ── Courses ──────────────────────────────────────────────────────────
        static void saveCourses(List<Course> courses) {
            try (PrintWriter pw = new PrintWriter(new FileWriter(FILE_COURSES))) {
                pw.println("code,name,facultyName,totalClasses,slots");
                for (Course c : courses) {
                    String slots = String.join(";", c.timetableSlots);
                    pw.println(c.code + "," + escape(c.name) + ","
                            + escape(c.facultyName) + "," + c.totalClasses + "," + escape(slots));
                }
            } catch (IOException e) {
                System.err.println("[FileHandler] Cannot save courses: " + e.getMessage());
            }
        }

        static void loadCourses(List<Course> courses) {
            File f = new File(FILE_COURSES);
            if (!f.exists()) return;
            try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                br.readLine();
                String line;
                while ((line = br.readLine()) != null) {
                    String[] p = splitCsv(line);
                    if (p.length < 5) continue;
                    Course c = new Course(p[0].trim(), p[1].trim(), p[2].trim());
                    c.totalClasses = Integer.parseInt(p[3].trim());
                    if (!p[4].trim().isEmpty())
                        for (String s : p[4].trim().split(";"))
                            if (!s.isEmpty()) c.addSlot(s);
                    courses.add(c);
                }
            } catch (IOException | NumberFormatException e) {
                System.err.println("[FileHandler] Error loading courses: " + e.getMessage());
            }
        }

        // ── Classrooms ───────────────────────────────────────────────────────
        static void saveClassrooms(List<Classroom> rooms) {
            try (PrintWriter pw = new PrintWriter(new FileWriter(FILE_CLASSROOMS))) {
                pw.println("roomId,building,capacity");
                for (Classroom r : rooms)
                    pw.println(r.roomId + "," + escape(r.building) + "," + r.capacity);
            } catch (IOException e) {
                System.err.println("[FileHandler] Cannot save classrooms: " + e.getMessage());
            }
        }

        static void loadClassrooms(List<Classroom> rooms) {
            File f = new File(FILE_CLASSROOMS);
            if (!f.exists()) return;
            try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                br.readLine();
                String line;
                while ((line = br.readLine()) != null) {
                    String[] p = splitCsv(line);
                    if (p.length < 3) continue;
                    rooms.add(new Classroom(p[0].trim(), p[1].trim(),
                            Integer.parseInt(p[2].trim())));
                }
            } catch (IOException | NumberFormatException e) {
                System.err.println("[FileHandler] Error loading classrooms: " + e.getMessage());
            }
        }

        // ── Audit log ────────────────────────────────────────────────────────
        static void saveAuditLog() {
            try (PrintWriter pw = new PrintWriter(new FileWriter(FILE_AUDIT, true))) {
                for (String entry : auditLog) pw.println(entry);
            } catch (IOException e) {
                System.err.println("[FileHandler] Cannot save audit log: " + e.getMessage());
            }
        }

        // ── Helpers ──────────────────────────────────────────────────────────
        private static String escape(String s) {
            if (s == null) return "";
            if (s.contains(",") || s.contains("\""))
                return "\"" + s.replace("\"", "\"\"") + "\"";
            return s;
        }

        private static String[] splitCsv(String line) {
            List<String> result = new ArrayList<>();
            boolean inQuotes = false;
            StringBuilder sb = new StringBuilder();
            for (char c : line.toCharArray()) {
                if (c == '"') { inQuotes = !inQuotes; }
                else if (c == ',' && !inQuotes) { result.add(sb.toString()); sb.setLength(0); }
                else sb.append(c);
            }
            result.add(sb.toString());
            return result.toArray(new String[0]);
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  DATABASE MANAGER
    // ════════════════════════════════════════════════════════════════════════
    static class DatabaseManager {

        static Connection getConnection() throws SQLException {
            return DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
        }

        static void initSchema() {
            String[] ddl = {
                "CREATE TABLE IF NOT EXISTS students ("
                + "  id INT PRIMARY KEY, name VARCHAR(100) NOT NULL,"
                + "  password VARCHAR(100) NOT NULL, recovery_otp VARCHAR(10) NOT NULL,"
                + "  locked BOOLEAN DEFAULT FALSE, wrong_attempts INT DEFAULT 0)",

                "CREATE TABLE IF NOT EXISTS faculty ("
                + "  id INT PRIMARY KEY, name VARCHAR(100) NOT NULL,"
                + "  password VARCHAR(100) NOT NULL, department VARCHAR(100) NOT NULL)",

                "CREATE TABLE IF NOT EXISTS courses ("
                + "  code VARCHAR(20) PRIMARY KEY, name VARCHAR(200) NOT NULL,"
                + "  faculty_name VARCHAR(100) NOT NULL, total_classes INT DEFAULT 0, slots TEXT)",

                "CREATE TABLE IF NOT EXISTS classrooms ("
                + "  room_id VARCHAR(20) PRIMARY KEY, building VARCHAR(100) NOT NULL,"
                + "  capacity INT NOT NULL)",

                "CREATE TABLE IF NOT EXISTS attendance ("
                + "  student_id INT NOT NULL, course_code VARCHAR(20) NOT NULL,"
                + "  present INT DEFAULT 0, total INT DEFAULT 0,"
                + "  PRIMARY KEY (student_id, course_code),"
                + "  FOREIGN KEY (student_id)  REFERENCES students(id) ON DELETE CASCADE,"
                + "  FOREIGN KEY (course_code) REFERENCES courses(code) ON DELETE CASCADE)",

                "CREATE TABLE IF NOT EXISTS grades ("
                + "  student_id INT NOT NULL, course_code VARCHAR(20) NOT NULL,"
                + "  marks INT DEFAULT -1,"
                + "  PRIMARY KEY (student_id, course_code),"
                + "  FOREIGN KEY (student_id)  REFERENCES students(id) ON DELETE CASCADE,"
                + "  FOREIGN KEY (course_code) REFERENCES courses(code) ON DELETE CASCADE)",

                "CREATE TABLE IF NOT EXISTS audit_log ("
                + "  id INT AUTO_INCREMENT PRIMARY KEY, entry_time DATETIME NOT NULL,"
                + "  actor VARCHAR(100) NOT NULL, action TEXT NOT NULL)"
            };
            try (Connection con = getConnection(); Statement st = con.createStatement()) {
                for (String sql : ddl) st.execute(sql);
                System.out.println("[DB] Schema initialised successfully.");
            } catch (SQLException e) {
                System.out.println("[DB] Schema init failed (DB may be offline): " + e.getMessage());
            }
        }

        // ── Student CRUD ─────────────────────────────────────────────────────
        static void upsertStudent(Student s) {
            String sql = "INSERT INTO students(id,name,password,recovery_otp,locked,wrong_attempts)"
                    + " VALUES(?,?,?,?,?,?) ON DUPLICATE KEY UPDATE name=VALUES(name),"
                    + " password=VALUES(password), recovery_otp=VALUES(recovery_otp),"
                    + " locked=VALUES(locked), wrong_attempts=VALUES(wrong_attempts)";
            try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, s.getId()); ps.setString(2, s.getName());
                ps.setString(3, s.password); ps.setString(4, s.recoveryOtp);
                ps.setBoolean(5, s.isLocked()); ps.setInt(6, s.wrongAttempts);
                ps.executeUpdate();
            } catch (SQLException e) { System.out.println("[DB] upsertStudent failed: " + e.getMessage()); }
        }

        static void deleteStudent(int id) {
            try (Connection con = getConnection();
                 PreparedStatement ps = con.prepareStatement("DELETE FROM students WHERE id=?")) {
                ps.setInt(1, id); ps.executeUpdate();
            } catch (SQLException e) { System.out.println("[DB] deleteStudent failed: " + e.getMessage()); }
        }

        // ── Faculty CRUD ─────────────────────────────────────────────────────
        static void upsertFaculty(Faculty f) {
            String sql = "INSERT INTO faculty(id,name,password,department) VALUES(?,?,?,?)"
                    + " ON DUPLICATE KEY UPDATE name=VALUES(name), password=VALUES(password),"
                    + " department=VALUES(department)";
            try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, f.id); ps.setString(2, f.name);
                ps.setString(3, f.password); ps.setString(4, f.department);
                ps.executeUpdate();
            } catch (SQLException e) { System.out.println("[DB] upsertFaculty failed: " + e.getMessage()); }
        }

        static void deleteFaculty(int id) {
            try (Connection con = getConnection();
                 PreparedStatement ps = con.prepareStatement("DELETE FROM faculty WHERE id=?")) {
                ps.setInt(1, id); ps.executeUpdate();
            } catch (SQLException e) { System.out.println("[DB] deleteFaculty failed: " + e.getMessage()); }
        }

        // ── Course CRUD ──────────────────────────────────────────────────────
        static void upsertCourse(Course c) {
            String sql = "INSERT INTO courses(code,name,faculty_name,total_classes,slots)"
                    + " VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE name=VALUES(name),"
                    + " faculty_name=VALUES(faculty_name), total_classes=VALUES(total_classes),"
                    + " slots=VALUES(slots)";
            try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, c.code); ps.setString(2, c.name);
                ps.setString(3, c.facultyName); ps.setInt(4, c.totalClasses);
                ps.setString(5, String.join(";", c.timetableSlots));
                ps.executeUpdate();
            } catch (SQLException e) { System.out.println("[DB] upsertCourse failed: " + e.getMessage()); }
        }

        static void deleteCourse(String code) {
            try (Connection con = getConnection();
                 PreparedStatement ps = con.prepareStatement("DELETE FROM courses WHERE code=?")) {
                ps.setString(1, code); ps.executeUpdate();
            } catch (SQLException e) { System.out.println("[DB] deleteCourse failed: " + e.getMessage()); }
        }

        // ── Attendance CRUD ──────────────────────────────────────────────────
        static void upsertAttendance(int studentId, String courseCode, int present, int total) {
            String sql = "INSERT INTO attendance(student_id,course_code,present,total) VALUES(?,?,?,?)"
                    + " ON DUPLICATE KEY UPDATE present=VALUES(present), total=VALUES(total)";
            try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, studentId); ps.setString(2, courseCode);
                ps.setInt(3, present); ps.setInt(4, total);
                ps.executeUpdate();
            } catch (SQLException e) { System.out.println("[DB] upsertAttendance failed: " + e.getMessage()); }
        }

        static void loadAttendance(List<Student> students) {
            try (Connection con = getConnection(); Statement st = con.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM attendance")) {
                while (rs.next()) {
                    Student s = findStudent(students, rs.getInt("student_id"));
                    if (s == null) continue;
                    int[] a = s.getCourseAttendance().get(rs.getString("course_code"));
                    if (a != null) { a[0] = rs.getInt("present"); a[1] = rs.getInt("total"); }
                }
            } catch (SQLException e) { System.out.println("[DB] loadAttendance failed: " + e.getMessage()); }
        }

        // ── Grades CRUD ──────────────────────────────────────────────────────
        static void upsertGrade(int studentId, String courseCode, int marks) {
            String sql = "INSERT INTO grades(student_id,course_code,marks) VALUES(?,?,?)"
                    + " ON DUPLICATE KEY UPDATE marks=VALUES(marks)";
            try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, studentId); ps.setString(2, courseCode); ps.setInt(3, marks);
                ps.executeUpdate();
            } catch (SQLException e) { System.out.println("[DB] upsertGrade failed: " + e.getMessage()); }
        }

        static void loadGrades(List<Student> students) {
            try (Connection con = getConnection(); Statement st = con.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM grades")) {
                while (rs.next()) {
                    Student s = findStudent(students, rs.getInt("student_id"));
                    if (s == null) continue;
                    String code = rs.getString("course_code");
                    int marks = rs.getInt("marks");
                    if (s.getGrades().containsKey(code)) s.getGrades().put(code, marks);
                }
            } catch (SQLException e) { System.out.println("[DB] loadGrades failed: " + e.getMessage()); }
        }

        // ── Classroom CRUD ───────────────────────────────────────────────────
        static void upsertClassroom(Classroom r) {
            String sql = "INSERT INTO classrooms(room_id,building,capacity) VALUES(?,?,?)"
                    + " ON DUPLICATE KEY UPDATE building=VALUES(building), capacity=VALUES(capacity)";
            try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, r.roomId); ps.setString(2, r.building); ps.setInt(3, r.capacity);
                ps.executeUpdate();
            } catch (SQLException e) { System.out.println("[DB] upsertClassroom failed: " + e.getMessage()); }
        }

        // ── Audit log ────────────────────────────────────────────────────────
        static void insertAuditEntry(String actor, String action) {
            String sql = "INSERT INTO audit_log(entry_time,actor,action) VALUES(?,?,?)";
            try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setTimestamp(1, Timestamp.valueOf(LocalDateTime.now()));
                ps.setString(2, actor); ps.setString(3, action);
                ps.executeUpdate();
            } catch (SQLException e) { /* silently swallow - DB may be offline */ }
        }

        // ── DB Load methods ──────────────────────────────────────────────────
        static List<Student> loadStudentsFromDB(List<Course> courses) {
            List<Student> list = new ArrayList<>();
            try (Connection con = getConnection();
                 Statement  st  = con.createStatement();
                 ResultSet  rs  = st.executeQuery("SELECT * FROM students")) {
                while (rs.next()) {
                    Student s = new Student(
                            rs.getInt("id"),
                            rs.getString("name"),
                            rs.getString("password"),
                            rs.getString("recovery_otp"));
                    s.locked        = rs.getBoolean("locked");
                    s.wrongAttempts = rs.getInt("wrong_attempts");
                    for (Course c : courses) s.enrollCourse(c.code);
                    list.add(s);
                }
            } catch (SQLException e) {
                System.out.println("[DB] loadStudentsFromDB failed: " + e.getMessage());
            }
            return list;
        }

        static List<Faculty> loadFacultyFromDB() {
            List<Faculty> list = new ArrayList<>();
            try (Connection con = getConnection();
                 Statement  st  = con.createStatement();
                 ResultSet  rs  = st.executeQuery("SELECT * FROM faculty")) {
                while (rs.next())
                    list.add(new Faculty(rs.getInt("id"),
                            rs.getString("name"),
                            rs.getString("password"),
                            rs.getString("department")));
            } catch (SQLException e) {
                System.out.println("[DB] loadFacultyFromDB failed: " + e.getMessage());
            }
            return list;
        }

        static List<Course> loadCoursesFromDB() {
            List<Course> list = new ArrayList<>();
            try (Connection con = getConnection();
                 Statement  st  = con.createStatement();
                 ResultSet  rs  = st.executeQuery("SELECT * FROM courses")) {
                while (rs.next()) {
                    Course c = new Course(rs.getString("code"),
                            rs.getString("name"), rs.getString("faculty_name"));
                    c.totalClasses = rs.getInt("total_classes");
                    String slots = rs.getString("slots");
                    if (slots != null && !slots.isEmpty())
                        for (String s : slots.split(";")) if (!s.isEmpty()) c.addSlot(s);
                    list.add(c);
                }
            } catch (SQLException e) {
                System.out.println("[DB] loadCoursesFromDB failed: " + e.getMessage());
            }
            return list;
        }

        static List<Classroom> loadClassroomsFromDB() {
            List<Classroom> list = new ArrayList<>();
            try (Connection con = getConnection();
                 Statement  st  = con.createStatement();
                 ResultSet  rs  = st.executeQuery("SELECT * FROM classrooms")) {
                while (rs.next())
                    list.add(new Classroom(rs.getString("room_id"),
                            rs.getString("building"), rs.getInt("capacity")));
            } catch (SQLException e) {
                System.out.println("[DB] loadClassroomsFromDB failed: " + e.getMessage());
            }
            return list;
        }

        // ── Bulk sync ────────────────────────────────────────────────────────
        static void syncAll(List<Student> students, List<Faculty> faculties,
                            List<Course> courses, List<Classroom> classrooms) {
            for (Faculty  f : faculties)   upsertFaculty(f);
            for (Course   c : courses)     upsertCourse(c);
            for (Classroom r : classrooms) upsertClassroom(r);
            for (Student s : students) {
                upsertStudent(s);
                for (Map.Entry<String, int[]> e : s.getCourseAttendance().entrySet())
                    upsertAttendance(s.getId(), e.getKey(), e.getValue()[0], e.getValue()[1]);
                for (Map.Entry<String, Integer> e : s.getGrades().entrySet())
                    upsertGrade(s.getId(), e.getKey(), e.getValue());
            }
            System.out.println("[DB] All data synced to database.");
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  UTILITY METHODS
    // ════════════════════════════════════════════════════════════════════════
    static void log(String actor, String action) {
        String entry = "[" + LocalDateTime.now().format(TS) + "] " + actor + " -> " + action;
        auditLog.add(entry);
        DatabaseManager.insertAuditEntry(actor, action);
    }

    static void showAuditLog() {
        separator("AUDIT LOG");
        if (auditLog.isEmpty()) { System.out.println("  No actions recorded."); return; }
        for (String e : auditLog) System.out.println("  " + e);
    }

    static Student   findStudent  (List<Student>   l, int    id)   { for (Student   s : l) if (s.getId() == id)               return s; return null; }
    static Faculty   findFaculty  (List<Faculty>   l, int    id)   { for (Faculty   f : l) if (f.id == id)                    return f; return null; }
    static Course    findCourse   (List<Course>    l, String code) { for (Course    c : l) if (c.code.equalsIgnoreCase(code)) return c; return null; }
    static Classroom findClassroom(List<Classroom> l, String id)   { for (Classroom r : l) if (r.roomId.equalsIgnoreCase(id)) return r; return null; }

    static boolean isStrongPassword(String p) {
        if (p == null || p.length() < 6) return false;
        boolean letter = false, digit = false;
        for (char c : p.toCharArray()) {
            if (Character.isLetter(c)) letter = true;
            if (Character.isDigit(c))  digit  = true;
        }
        return letter && digit;
    }

    static String generateOtp() { return String.format("%04d", new Random().nextInt(10000)); }

    static int readInt(Scanner sc) {
        while (true) {
            try { return Integer.parseInt(sc.nextLine().trim()); }
            catch (NumberFormatException e) { System.out.print("Enter a valid number: "); }
        }
    }

    static void separator(String title) {
        System.out.println("\n===== " + title + " =====");
    }

    static String letterGrade(int m) {
        if (m >= 90) return "A+";
        if (m >= 80) return "A";
        if (m >= 70) return "B";
        if (m >= 60) return "C";
        if (m >= 50) return "D";
        return "F";
    }


    // ════════════════════════════════════════════════════════════════════════
    //  STUDENT REGISTRATION
    // ════════════════════════════════════════════════════════════════════════
    static void registerStudents(Scanner sc, List<Student> students, List<Course> courses) {
        System.out.print("How many students to register? ");
        int n = readInt(sc);
        for (int i = 0; i < n; i++) {
            System.out.print("Student ID: ");
            int sid = readInt(sc);
            if (findStudent(students, sid) != null) {
                System.out.println("Duplicate ID! Try again."); i--; continue;
            }
            System.out.print("Name: ");
            String name = sc.nextLine().trim();
            if (name.isEmpty()) { System.out.println("Name cannot be empty."); i--; continue; }
            String pass;
            while (true) {
                System.out.print("Password (min 6 chars, 1 letter + 1 digit): ");
                pass = sc.nextLine();
                if (isStrongPassword(pass)) break;
                System.out.println("Weak password! Try again.");
            }
            String otp = generateOtp();
            System.out.println("*** Recovery OTP: " + otp + "  Save this! ***");
            Student s = new Student(sid, name, pass, otp);
            for (Course c : courses) s.enrollCourse(c.code);
            students.add(s);
            DatabaseManager.upsertStudent(s);
            log("SYSTEM", "Student registered: " + sid + " - " + name);
            System.out.println("Registered successfully.");
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 1 : ASSIGNMENT SUBMISSION & GRADING
    // ════════════════════════════════════════════════════════════════════════

    /** Called from Student menu – submit an assignment (simulated file upload). */
    static void studentSubmitAssignment(Scanner sc, Student student, List<Course> courses) {
        separator("SUBMIT ASSIGNMENT");
        if (courses.isEmpty()) { System.out.println("No courses available."); return; }
        System.out.println("Your enrolled courses:");
        boolean any = false;
        for (Course c : courses) {
            if (student.isEnrolled(c.code)) { System.out.println("  " + c.code + " - " + c.name); any = true; }
        }
        if (!any) { System.out.println("You are not enrolled in any courses."); return; }

        System.out.print("Course code: ");
        String code = sc.nextLine().trim().toUpperCase();
        if (findCourse(courses, code) == null || !student.isEnrolled(code)) {
            System.out.println("Invalid course code."); return;
        }
        System.out.print("Assignment title: ");
        String title = sc.nextLine().trim();
        if (title.isEmpty()) { System.out.println("Title cannot be empty."); return; }
        System.out.print("File name (e.g. assignment1.pdf): ");
        String fileName = sc.nextLine().trim();
        if (fileName.isEmpty()) { System.out.println("File name cannot be empty."); return; }

        // Check for duplicate submission (same student + same course + same title)
        for (Assignment a : assignments) {
            if (a.studentId == student.getId() && a.courseCode.equals(code)
                    && a.title.equalsIgnoreCase(title)) {
                System.out.println("You have already submitted an assignment with this title for this course.");
                return;
            }
        }

        Assignment asgn = new Assignment(assignmentIdSeq++, student.getId(), student.getName(),
                code, title, fileName);
        assignments.add(asgn);
        log("STUDENT:" + student.getName(), "Submitted assignment: " + title + " for " + code);
        System.out.println("Assignment submitted successfully! ID: " + asgn.id);
    }

    /** Called from Student menu – view own submissions and their status. */
    static void studentViewMyAssignments(Student student) {
        separator("MY ASSIGNMENTS");
        boolean found = false;
        for (Assignment a : assignments) {
            if (a.studentId == student.getId()) {
                System.out.println("  " + a);
                if (a.status.equals("GRADED"))
                    System.out.printf("    Marks: %d  |  Feedback: %s%n", a.marksAwarded, a.feedback);
                System.out.println("  Submitted: " + a.submittedAt);
                System.out.println();
                found = true;
            }
        }
        if (!found) System.out.println("  No assignments submitted yet.");
    }

    /** Called from Faculty menu – view and grade student assignments. */
    static void facultyViewAndGradeAssignments(Scanner sc, Faculty faculty, List<Course> courses) {
        int choice;
        do {
            separator("ASSIGNMENT MANAGEMENT - " + faculty.name);
            System.out.println("1. View All Submissions");
            System.out.println("2. View Submissions by Course");
            System.out.println("3. Grade an Assignment");
            System.out.println("4. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1:
                    if (assignments.isEmpty()) { System.out.println("No submissions yet."); break; }
                    System.out.printf("  %-4s %-6s %-15s %-8s %-20s %-20s %-10s%n",
                            "ID", "StdID", "Student", "Course", "Title", "File", "Status");
                    System.out.println("  " + "-".repeat(90));
                    for (Assignment a : assignments)
                        System.out.printf("  %-4d %-6d %-15s %-8s %-20s %-20s %-10s%n",
                                a.id, a.studentId, a.studentName, a.courseCode,
                                a.title, a.fileName, a.status);
                    break;

                case 2:
                    System.out.print("Course code: ");
                    String filterCode = sc.nextLine().trim().toUpperCase();
                    boolean anyForCourse = false;
                    for (Assignment a : assignments) {
                        if (a.courseCode.equals(filterCode)) {
                            System.out.println("  " + a);
                            anyForCourse = true;
                        }
                    }
                    if (!anyForCourse) System.out.println("No submissions for that course.");
                    break;

                case 3: {
                    System.out.print("Assignment ID to grade: ");
                    int aId = readInt(sc);
                    Assignment target = null;
                    for (Assignment a : assignments) if (a.id == aId) { target = a; break; }
                    if (target == null) { System.out.println("Assignment not found."); break; }
                    System.out.println("Assignment: " + target);
                    System.out.print("Marks (0-100): ");
                    int marks = readInt(sc);
                    if (marks < 0 || marks > 100) { System.out.println("Marks must be 0-100."); break; }
                    System.out.print("Feedback comment: ");
                    String fb = sc.nextLine().trim();
                    target.marksAwarded = marks;
                    target.feedback     = fb;
                    target.status       = "GRADED";
                    log("FACULTY:" + faculty.name,
                            "Graded assignment ID:" + aId + " -> " + marks + " marks");
                    System.out.println("Assignment graded successfully.");
                    break;
                }
                case 4: break;
                default: System.out.println("Enter 1-4.");
            }
        } while (choice != 4);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 2 : MCQ TESTS
    // ════════════════════════════════════════════════════════════════════════

    /** Faculty: create, manage, and view results of MCQ tests. */
    static void facultyMCQMenu(Scanner sc, Faculty faculty, List<Course> courses) {
        int choice;
        do {
            separator("MCQ TEST MANAGEMENT - " + faculty.name);
            System.out.println("1. Create New MCQ Test");
            System.out.println("2. View All Tests");
            System.out.println("3. View Test Results");
            System.out.println("4. Delete Test");
            System.out.println("5. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1: {
                    if (courses.isEmpty()) { System.out.println("No courses available."); break; }
                    System.out.println("Courses:");
                    courses.forEach(c -> System.out.println("  " + c.code + " - " + c.name));
                    System.out.print("Course code: ");
                    String code = sc.nextLine().trim().toUpperCase();
                    if (findCourse(courses, code) == null) { System.out.println("Course not found."); break; }
                    System.out.print("Test title: ");
                    String title = sc.nextLine().trim();
                    System.out.print("Number of questions: ");
                    int numQ = readInt(sc);
                    if (numQ < 1) { System.out.println("Must have at least 1 question."); break; }

                    MCQTest test = new MCQTest(mcqTestIdSeq++, code, title, faculty.name);
                    for (int i = 0; i < numQ; i++) {
                        System.out.println("\nQuestion " + (i + 1) + ":");
                        System.out.print("  Question text: ");
                        String qText = sc.nextLine().trim();
                        String[] opts = new String[4];
                        char[] labels = {'A', 'B', 'C', 'D'};
                        for (int j = 0; j < 4; j++) {
                            System.out.print("  Option " + labels[j] + ": ");
                            opts[j] = sc.nextLine().trim();
                        }
                        int correctIdx = -1;
                        while (correctIdx < 0 || correctIdx > 3) {
                            System.out.print("  Correct option (A/B/C/D): ");
                            String ans = sc.nextLine().trim().toUpperCase();
                            if (ans.length() == 1 && ans.charAt(0) >= 'A' && ans.charAt(0) <= 'D')
                                correctIdx = ans.charAt(0) - 'A';
                            else System.out.println("  Enter A, B, C, or D.");
                        }
                        test.questions.add(new MCQQuestion(qText, opts, correctIdx));
                    }
                    mcqTests.add(test);
                    log("FACULTY:" + faculty.name,
                            "Created MCQ test: " + title + " for " + code + " (" + numQ + " questions)");
                    System.out.println("MCQ test created! ID: " + test.id);
                    break;
                }

                case 2:
                    if (mcqTests.isEmpty()) { System.out.println("No tests created yet."); break; }
                    separator("ALL MCQ TESTS");
                    System.out.printf("  %-4s %-8s %-25s %-20s %-6s %-8s%n",
                            "ID", "Course", "Title", "Created By", "Qs", "Attempts");
                    System.out.println("  " + "-".repeat(75));
                    for (MCQTest t : mcqTests)
                        System.out.printf("  %-4d %-8s %-25s %-20s %-6d %-8d%n",
                                t.id, t.courseCode, t.title, t.createdBy,
                                t.questions.size(), t.scores.size());
                    break;

                case 3: {
                    if (mcqTests.isEmpty()) { System.out.println("No tests available."); break; }
                    System.out.print("Test ID: ");
                    int testId = readInt(sc);
                    MCQTest t = null;
                    for (MCQTest mt : mcqTests) if (mt.id == testId) { t = mt; break; }
                    if (t == null) { System.out.println("Test not found."); break; }
                    separator("RESULTS: " + t.title + " (" + t.courseCode + ")");
                    if (t.scores.isEmpty()) { System.out.println("  No attempts yet."); break; }
                    System.out.printf("  %-8s %-6s %-6s%n", "Std.ID", "Score", "Max");
                    System.out.println("  " + "-".repeat(25));
                    for (Map.Entry<Integer, Integer> e : t.scores.entrySet())
                        System.out.printf("  %-8d %-6d %-6d%n",
                                e.getKey(), e.getValue(), t.totalMarks());
                    break;
                }

                case 4: {
                    System.out.print("Test ID to delete: ");
                    int delId = readInt(sc);
                    boolean removed = mcqTests.removeIf(t -> t.id == delId);
                    if (removed) {
                        log("FACULTY:" + faculty.name, "Deleted MCQ test ID:" + delId);
                        System.out.println("Test deleted.");
                    } else System.out.println("Test not found.");
                    break;
                }
                case 5: break;
                default: System.out.println("Enter 1-5.");
            }
        } while (choice != 5);
    }

    /** Student: browse and attempt MCQ tests for enrolled courses. */
    static void studentMCQMenu(Scanner sc, Student student) {
        int choice;
        do {
            separator("MCQ TESTS - " + student.getName());
            System.out.println("1. View Available Tests");
            System.out.println("2. Attempt a Test");
            System.out.println("3. View My Scores");
            System.out.println("4. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1: {
                    separator("AVAILABLE MCQ TESTS");
                    boolean anyAvail = false;
                    for (MCQTest t : mcqTests) {
                        if (!student.isEnrolled(t.courseCode)) continue;
                        String attempted = t.hasAttempted(student.getId()) ? "[ATTEMPTED]" : "[PENDING]";
                        System.out.printf("  ID:%-4d | %-8s | %-25s | %dQ | %s%n",
                                t.id, t.courseCode, t.title, t.questions.size(), attempted);
                        anyAvail = true;
                    }
                    if (!anyAvail) System.out.println("  No tests available for your courses.");
                    break;
                }

                case 2: {
                    System.out.print("Test ID to attempt: ");
                    int testId = readInt(sc);
                    MCQTest t = null;
                    for (MCQTest mt : mcqTests)
                        if (mt.id == testId && student.isEnrolled(mt.courseCode)) { t = mt; break; }
                    if (t == null) { System.out.println("Test not found or not available for you."); break; }
                    if (t.hasAttempted(student.getId())) {
                        System.out.println("You have already attempted this test."); break;
                    }
                    if (t.questions.isEmpty()) { System.out.println("This test has no questions."); break; }

                    separator("TEST: " + t.title);
                    System.out.println("Course: " + t.courseCode + " | Questions: " + t.questions.size());
                    System.out.println("Answer each question by entering A, B, C, or D.\n");

                    int score = 0;
                    char[] labels = {'A', 'B', 'C', 'D'};
                    for (int i = 0; i < t.questions.size(); i++) {
                        MCQQuestion q = t.questions.get(i);
                        System.out.println("Q" + (i + 1) + ". " + q.text);
                        for (int j = 0; j < 4; j++)
                            System.out.println("  " + labels[j] + ". " + q.options[j]);
                        int ans = -1;
                        while (ans < 0 || ans > 3) {
                            System.out.print("Your answer: ");
                            String in = sc.nextLine().trim().toUpperCase();
                            if (in.length() == 1 && in.charAt(0) >= 'A' && in.charAt(0) <= 'D')
                                ans = in.charAt(0) - 'A';
                            else System.out.println("Enter A, B, C, or D.");
                        }
                        if (ans == q.correctIndex) { score++; System.out.println("  ✓ Correct!"); }
                        else System.out.println("  ✗ Wrong! Correct: " + labels[q.correctIndex]);
                    }
                    t.scores.put(student.getId(), score);
                    log("STUDENT:" + student.getName(),
                            "Attempted MCQ test ID:" + testId + " -> Score:" + score + "/" + t.totalMarks());
                    System.out.printf("%nYour score: %d / %d  (%.1f%%)%n",
                            score, t.totalMarks(), (score * 100.0 / t.totalMarks()));
                    break;
                }

                case 3:
                    separator("MY MCQ SCORES");
                    boolean anyScore = false;
                    for (MCQTest t : mcqTests) {
                        if (t.scores.containsKey(student.getId())) {
                            int sc3 = t.scores.get(student.getId());
                            System.out.printf("  %-8s | %-25s | Score: %d/%d (%.1f%%)%n",
                                    t.courseCode, t.title, sc3, t.totalMarks(),
                                    (sc3 * 100.0 / t.totalMarks()));
                            anyScore = true;
                        }
                    }
                    if (!anyScore) System.out.println("  No tests attempted yet.");
                    break;

                case 4: break;
                default: System.out.println("Enter 1-4.");
            }
        } while (choice != 4);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 3 : GROUP PROJECTS (Admin creates; Faculty mentors)
    // ════════════════════════════════════════════════════════════════════════
    static void adminGroupProjectMenu(Scanner sc, List<Faculty> faculties, List<Student> students) {
        int choice;
        do {
            separator("GROUP PROJECT MANAGEMENT");
            System.out.println("1. Create New Project Group");
            System.out.println("2. View All Groups");
            System.out.println("3. Add Student to Group");
            System.out.println("4. Mark Group as Completed");
            System.out.println("5. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1: {
                    System.out.print("Project title: ");
                    String title = sc.nextLine().trim();
                    if (title.isEmpty()) { System.out.println("Title cannot be empty."); break; }
                    System.out.print("Project description: ");
                    String desc = sc.nextLine().trim();

                    if (faculties.isEmpty()) { System.out.println("No faculty available for mentoring."); break; }
                    System.out.println("Available faculty:");
                    faculties.forEach(f -> System.out.println("  " + f));
                    System.out.print("Mentor Faculty ID: ");
                    int mentorId = readInt(sc);
                    Faculty mentor = findFaculty(faculties, mentorId);
                    if (mentor == null) { System.out.println("Faculty not found."); break; }

                    ProjectGroup pg = new ProjectGroup(projectGroupSeq++, title, desc,
                            mentorId, mentor.name);

                    System.out.print("How many students to add now? (0 to skip): ");
                    int nStudents = readInt(sc);
                    for (int i = 0; i < nStudents; i++) {
                        System.out.print("  Student ID: ");
                        int sid = readInt(sc);
                        Student s = findStudent(students, sid);
                        if (s == null) { System.out.println("  Not found, skipping."); continue; }
                        if (pg.memberStudentIds.contains(sid)) { System.out.println("  Already in group."); continue; }
                        pg.memberStudentIds.add(sid);
                        System.out.println("  Added: " + s.getName());
                    }

                    projectGroups.add(pg);
                    log("ADMIN", "Created project group: " + title + " | Mentor: " + mentor.name);
                    System.out.println("Project group created! ID: " + pg.id);
                    break;
                }

                case 2:
                    if (projectGroups.isEmpty()) { System.out.println("No project groups yet."); break; }
                    for (ProjectGroup pg : projectGroups) {
                        System.out.println("\n  Group ID : " + pg.id);
                        System.out.println("  Title    : " + pg.projectTitle);
                        System.out.println("  Desc     : " + pg.description);
                        System.out.println("  Mentor   : " + pg.mentorName);
                        System.out.println("  Status   : " + pg.status);
                        System.out.print  ("  Members  : ");
                        if (pg.memberStudentIds.isEmpty()) System.out.println("(none)");
                        else {
                            for (int sid : pg.memberStudentIds) {
                                Student s = findStudent(students, sid);
                                System.out.print((s != null ? s.getName() : "ID:" + sid) + "  ");
                            }
                            System.out.println();
                        }
                        System.out.println("  Created  : " + pg.createdAt);
                        System.out.println("  " + "-".repeat(60));
                    }
                    break;

                case 3: {
                    if (projectGroups.isEmpty()) { System.out.println("No groups exist."); break; }
                    System.out.print("Group ID: ");
                    int pgId = readInt(sc);
                    ProjectGroup pg = null;
                    for (ProjectGroup g : projectGroups) if (g.id == pgId) { pg = g; break; }
                    if (pg == null) { System.out.println("Group not found."); break; }
                    System.out.print("Student ID to add: ");
                    int sid = readInt(sc);
                    Student s = findStudent(students, sid);
                    if (s == null) { System.out.println("Student not found."); break; }
                    if (pg.memberStudentIds.contains(sid)) { System.out.println("Already in group."); break; }
                    pg.memberStudentIds.add(sid);
                    log("ADMIN", "Added student " + sid + " to project group " + pgId);
                    System.out.println(s.getName() + " added to group: " + pg.projectTitle);
                    break;
                }

                case 4: {
                    System.out.print("Group ID to mark complete: ");
                    int pgId = readInt(sc);
                    for (ProjectGroup g : projectGroups) {
                        if (g.id == pgId) { g.status = "COMPLETED";
                            log("ADMIN", "Marked project group " + pgId + " as COMPLETED");
                            System.out.println("Group marked as COMPLETED."); break;
                        }
                    }
                    break;
                }
                case 5: break;
                default: System.out.println("Enter 1-5.");
            }
        } while (choice != 5);
    }

    /** Student: view the project group they belong to. */
    static void studentViewProjectGroup(Student student, List<Student> students) {
        separator("MY PROJECT GROUP");
        boolean found = false;
        for (ProjectGroup pg : projectGroups) {
            if (pg.memberStudentIds.contains(student.getId())) {
                System.out.println("  Group ID  : " + pg.id);
                System.out.println("  Title     : " + pg.projectTitle);
                System.out.println("  Desc      : " + pg.description);
                System.out.println("  Mentor    : " + pg.mentorName);
                System.out.println("  Status    : " + pg.status);
                System.out.print  ("  Members   : ");
                for (int sid : pg.memberStudentIds) {
                    Student s = findStudent(students, sid);
                    System.out.print((s != null ? s.getName() : "ID:" + sid) + "  ");
                }
                System.out.println();
                found = true;
            }
        }
        if (!found) System.out.println("  You are not assigned to any project group.");
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 4 : NOTICE BOARD
    // ════════════════════════════════════════════════════════════════════════
    static void adminNoticeMenu(Scanner sc) {
        int choice;
        do {
            separator("NOTICE BOARD MANAGEMENT");
            System.out.println("1. Post New Notice");
            System.out.println("2. View All Notices");
            System.out.println("3. Delete Notice");
            System.out.println("4. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1: {
                    System.out.print("Notice title: ");
                    String title = sc.nextLine().trim();
                    System.out.print("Content: ");
                    String content = sc.nextLine().trim();
                    System.out.print("Audience (1=ALL, 2=STUDENT, 3=FACULTY): ");
                    int aud = readInt(sc);
                    String audience = (aud == 2) ? "STUDENT" : (aud == 3) ? "FACULTY" : "ALL";
                    notices.add(new Notice(noticeIdSeq++, title, content, "ADMIN", audience));
                    log("ADMIN", "Posted notice: " + title);
                    System.out.println("Notice posted.");
                    break;
                }
                case 2:
                    if (notices.isEmpty()) { System.out.println("No notices."); break; }
                    for (Notice n : notices) {
                        System.out.println("  [" + n.id + "] " + n.title + " | For:" + n.audience
                                + " | Posted:" + n.postedAt);
                        System.out.println("  " + n.content);
                        System.out.println("  " + "-".repeat(55));
                    }
                    break;
                case 3: {
                    System.out.print("Notice ID to delete: ");
                    int nId = readInt(sc);
                    boolean rm = notices.removeIf(n -> n.id == nId);
                    System.out.println(rm ? "Notice deleted." : "Not found.");
                    if (rm) log("ADMIN", "Deleted notice ID:" + nId);
                    break;
                }
                case 4: break;
                default: System.out.println("Enter 1-4.");
            }
        } while (choice != 4);
    }

    /** Shared viewer – called for students ("STUDENT") and faculty ("FACULTY"). */
    static void viewNotices(String role) {
        separator("NOTICE BOARD");
        boolean any = false;
        for (Notice n : notices) {
            if (n.audience.equals("ALL") || n.audience.equals(role)) {
                System.out.println("  [" + n.id + "] " + n.title
                        + " | Posted by:" + n.postedBy + " | " + n.postedAt);
                System.out.println("  " + n.content);
                System.out.println("  " + "-".repeat(60));
                any = true;
            }
        }
        if (!any) System.out.println("  No notices for you.");
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 5 : LEAVE APPLICATIONS
    // ════════════════════════════════════════════════════════════════════════
    static void studentLeaveMenu(Scanner sc, Student student) {
        int choice;
        do {
            separator("LEAVE APPLICATIONS - " + student.getName());
            System.out.println("1. Apply for Leave");
            System.out.println("2. View My Leave Applications");
            System.out.println("3. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1: {
                    System.out.print("Reason for leave: ");
                    String reason = sc.nextLine().trim();
                    System.out.print("From date (yyyy-mm-dd): ");
                    String fromDate = sc.nextLine().trim();
                    System.out.print("To date   (yyyy-mm-dd): ");
                    String toDate = sc.nextLine().trim();
                    LeaveApplication la = new LeaveApplication(leaveIdSeq++,
                            student.getId(), student.getName(), reason, fromDate, toDate);
                    leaveApps.add(la);
                    log("STUDENT:" + student.getName(), "Filed leave application ID:" + la.id);
                    System.out.println("Leave application submitted. ID: " + la.id);
                    break;
                }
                case 2:
                    separator("MY LEAVE APPLICATIONS");
                    boolean any = false;
                    for (LeaveApplication la : leaveApps) {
                        if (la.studentId == student.getId()) {
                            System.out.printf("  ID:%-4d | %s to %s | Status:%-10s | Reason:%s%n",
                                    la.id, la.fromDate, la.toDate, la.status, la.reason);
                            if (!la.reviewedBy.isEmpty())
                                System.out.println("         Reviewed by: " + la.reviewedBy);
                            any = true;
                        }
                    }
                    if (!any) System.out.println("  No applications filed.");
                    break;
                case 3: break;
                default: System.out.println("Enter 1-3.");
            }
        } while (choice != 3);
    }

    /** Faculty: approve or reject student leave applications. */
    static void facultyLeaveApprovalMenu(Scanner sc, Faculty faculty) {
        int choice;
        do {
            separator("LEAVE APPROVAL - " + faculty.name);
            System.out.println("1. View Pending Leaves");
            System.out.println("2. Approve / Reject Leave");
            System.out.println("3. View All Leaves");
            System.out.println("4. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1:
                    boolean anyPending = false;
                    for (LeaveApplication la : leaveApps) {
                        if (la.status.equals("PENDING")) {
                            System.out.printf("  ID:%-4d | %-15s | %s to %s | Reason:%s%n",
                                    la.id, la.studentName, la.fromDate, la.toDate, la.reason);
                            anyPending = true;
                        }
                    }
                    if (!anyPending) System.out.println("  No pending leave applications.");
                    break;

                case 2: {
                    System.out.print("Leave Application ID: ");
                    int laId = readInt(sc);
                    LeaveApplication la = null;
                    for (LeaveApplication l : leaveApps) if (l.id == laId) { la = l; break; }
                    if (la == null) { System.out.println("Not found."); break; }
                    if (!la.status.equals("PENDING")) {
                        System.out.println("Already reviewed: " + la.status); break;
                    }
                    System.out.print("Decision (1=Approve, 2=Reject): ");
                    int dec = readInt(sc);
                    la.status     = (dec == 1) ? "APPROVED" : "REJECTED";
                    la.reviewedBy = faculty.name;
                    log("FACULTY:" + faculty.name,
                            "Leave ID:" + laId + " -> " + la.status);
                    System.out.println("Leave application " + la.status + ".");
                    break;
                }

                case 3:
                    if (leaveApps.isEmpty()) { System.out.println("No applications."); break; }
                    System.out.printf("  %-4s %-15s %-12s %-12s %-10s %-15s%n",
                            "ID", "Student", "From", "To", "Status", "Reviewed By");
                    System.out.println("  " + "-".repeat(70));
                    for (LeaveApplication la : leaveApps)
                        System.out.printf("  %-4d %-15s %-12s %-12s %-10s %-15s%n",
                                la.id, la.studentName, la.fromDate, la.toDate,
                                la.status, la.reviewedBy);
                    break;

                case 4: break;
                default: System.out.println("Enter 1-4.");
            }
        } while (choice != 4);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 6 : STUDY MATERIAL UPLOAD
    // ════════════════════════════════════════════════════════════════════════
    static void facultyStudyMaterialMenu(Scanner sc, Faculty faculty, List<Course> courses) {
        int choice;
        do {
            separator("STUDY MATERIAL MANAGEMENT - " + faculty.name);
            System.out.println("1. Upload Study Material");
            System.out.println("2. View My Uploads");
            System.out.println("3. Delete Material");
            System.out.println("4. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1: {
                    if (courses.isEmpty()) { System.out.println("No courses."); break; }
                    courses.forEach(c -> System.out.println("  " + c.code + " - " + c.name));
                    System.out.print("Course code: ");
                    String code = sc.nextLine().trim().toUpperCase();
                    if (findCourse(courses, code) == null) { System.out.println("Course not found."); break; }
                    System.out.print("Material title: ");
                    String title = sc.nextLine().trim();
                    System.out.print("File name (e.g. lecture1.pdf): ");
                    String fileName = sc.nextLine().trim();
                    System.out.print("Description: ");
                    String desc = sc.nextLine().trim();
                    StudyMaterial sm = new StudyMaterial(materialIdSeq++, code, title,
                            fileName, desc, faculty.name);
                    studyMaterials.add(sm);
                    log("FACULTY:" + faculty.name, "Uploaded material: " + title + " for " + code);
                    System.out.println("Study material uploaded! ID: " + sm.id);
                    break;
                }
                case 2:
                    boolean any = false;
                    for (StudyMaterial sm : studyMaterials) {
                        if (sm.uploadedBy.equals(faculty.name)) {
                            System.out.printf("  ID:%-4d | %-8s | %-25s | %-20s | %s%n",
                                    sm.id, sm.courseCode, sm.title, sm.fileName, sm.description);
                            any = true;
                        }
                    }
                    if (!any) System.out.println("  No materials uploaded yet.");
                    break;
                case 3: {
                    System.out.print("Material ID to delete: ");
                    int smId = readInt(sc);
                    boolean rm = studyMaterials.removeIf(
                            sm -> sm.id == smId && sm.uploadedBy.equals(faculty.name));
                    System.out.println(rm ? "Material deleted." : "Not found or not yours.");
                    if (rm) log("FACULTY:" + faculty.name, "Deleted study material ID:" + smId);
                    break;
                }
                case 4: break;
                default: System.out.println("Enter 1-4.");
            }
        } while (choice != 4);
    }

    static void studentViewStudyMaterials(Scanner sc, Student student, List<Course> courses) {
        separator("STUDY MATERIALS");
        System.out.print("Filter by course code (or press Enter for all enrolled): ");
        String filter = sc.nextLine().trim().toUpperCase();
        boolean any = false;
        for (StudyMaterial sm : studyMaterials) {
            if (!student.isEnrolled(sm.courseCode)) continue;
            if (!filter.isEmpty() && !sm.courseCode.equals(filter)) continue;
            System.out.printf("  ID:%-4d | %-8s | %-25s | File:%-20s | %s%n",
                    sm.id, sm.courseCode, sm.title, sm.fileName, sm.description);
            System.out.println("  Uploaded by: " + sm.uploadedBy + " | " + sm.uploadedAt);
            System.out.println();
            any = true;
        }
        if (!any) System.out.println("  No study materials available for your courses.");
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 7 : COURSE FEEDBACK
    // ════════════════════════════════════════════════════════════════════════
    static void studentFeedbackMenu(Scanner sc, Student student, List<Course> courses) {
        separator("COURSE FEEDBACK - " + student.getName());
        if (courses.isEmpty()) { System.out.println("No courses."); return; }
        System.out.println("Enrolled courses:");
        for (Course c : courses)
            if (student.isEnrolled(c.code)) System.out.println("  " + c.code + " - " + c.name);

        System.out.print("Course code to give feedback for: ");
        String code = sc.nextLine().trim().toUpperCase();
        if (findCourse(courses, code) == null || !student.isEnrolled(code)) {
            System.out.println("Invalid course."); return;
        }
        // Check if already submitted
        for (CourseFeedback fb : feedbacks) {
            if (fb.studentId == student.getId() && fb.courseCode.equals(code)) {
                System.out.println("You have already submitted feedback for this course."); return;
            }
        }
        int rating = 0;
        while (rating < 1 || rating > 5) {
            System.out.print("Rating (1-5 stars): ");
            rating = readInt(sc);
            if (rating < 1 || rating > 5) System.out.println("Enter 1 to 5.");
        }
        System.out.print("Comment: ");
        String comment = sc.nextLine().trim();
        feedbacks.add(new CourseFeedback(student.getId(), code, rating, comment));
        log("STUDENT:" + student.getName(), "Submitted feedback for " + code + " - Rating:" + rating);
        System.out.println("Thank you for your feedback!");
    }

    /** Faculty: view aggregate feedback for their courses. */
    static void facultyViewFeedback(Scanner sc, Faculty faculty, List<Course> courses) {
        separator("COURSE FEEDBACK SUMMARY - " + faculty.name);
        System.out.println("Courses:");
        courses.forEach(c -> System.out.println("  " + c.code + " - " + c.name));
        System.out.print("Course code: ");
        String code = sc.nextLine().trim().toUpperCase();
        if (findCourse(courses, code) == null) { System.out.println("Course not found."); return; }

        List<CourseFeedback> courseFbs = new ArrayList<>();
        for (CourseFeedback fb : feedbacks)
            if (fb.courseCode.equals(code)) courseFbs.add(fb);

        if (courseFbs.isEmpty()) { System.out.println("No feedback submitted for this course."); return; }

        double avgRating = courseFbs.stream().mapToInt(f -> f.rating).average().orElse(0);
        System.out.printf("%nTotal responses: %d  |  Average rating: %.2f / 5.0%n",
                courseFbs.size(), avgRating);
        System.out.println("\nIndividual comments:");
        System.out.println("  " + "-".repeat(60));
        for (CourseFeedback fb : courseFbs)
            System.out.printf("  Student:%-6d | Rating:%d/5 | %s  [%s]%n",
                    fb.studentId, fb.rating, fb.comment, fb.submittedAt);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 8 : EXAM SCHEDULE / TIMETABLE
    // ════════════════════════════════════════════════════════════════════════
    static void adminExamScheduleMenu(Scanner sc, List<Course> courses) {
        int choice;
        do {
            separator("EXAM SCHEDULE MANAGEMENT");
            System.out.println("1. Add Exam");
            System.out.println("2. View All Exams");
            System.out.println("3. Delete Exam");
            System.out.println("4. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1: {
                    if (courses.isEmpty()) { System.out.println("No courses."); break; }
                    courses.forEach(c -> System.out.println("  " + c.code + " - " + c.name));
                    System.out.print("Course code: ");
                    String code = sc.nextLine().trim().toUpperCase();
                    Course c = findCourse(courses, code);
                    if (c == null) { System.out.println("Course not found."); break; }
                    System.out.print("Exam type (MID-TERM/END-TERM/QUIZ): ");
                    String type = sc.nextLine().trim().toUpperCase();
                    System.out.print("Exam date (yyyy-mm-dd): ");
                    String date = sc.nextLine().trim();
                    System.out.print("Start time (e.g. 09:00): ");
                    String time = sc.nextLine().trim();
                    System.out.print("Duration (e.g. 3 hours): ");
                    String dur = sc.nextLine().trim();
                    System.out.print("Venue: ");
                    String venue = sc.nextLine().trim();
                    ExamSchedule es = new ExamSchedule(examSchedSeq++, code, c.name,
                            date, time, dur, venue, type);
                    examSchedules.add(es);
                    log("ADMIN", "Added exam: " + type + " for " + code + " on " + date);
                    System.out.println("Exam added to schedule. ID: " + es.id);
                    break;
                }
                case 2:
                    viewExamSchedule();
                    break;
                case 3: {
                    System.out.print("Exam ID to delete: ");
                    int esId = readInt(sc);
                    boolean rm = examSchedules.removeIf(es -> es.id == esId);
                    System.out.println(rm ? "Exam deleted." : "Not found.");
                    if (rm) log("ADMIN", "Deleted exam ID:" + esId);
                    break;
                }
                case 4: break;
                default: System.out.println("Enter 1-4.");
            }
        } while (choice != 4);
    }

    static void viewExamSchedule() {
        separator("EXAM SCHEDULE");
        if (examSchedules.isEmpty()) { System.out.println("  No exams scheduled."); return; }
        System.out.printf("  %-4s %-8s %-25s %-10s %-12s %-10s %-10s %-10s%n",
                "ID", "Code", "Course", "Type", "Date", "Time", "Duration", "Venue");
        System.out.println("  " + "-".repeat(90));
        for (ExamSchedule es : examSchedules)
            System.out.printf("  %-4d %-8s %-25s %-10s %-12s %-10s %-10s %-10s%n",
                    es.id, es.courseCode, es.courseName, es.examType,
                    es.examDate, es.startTime, es.duration, es.venue);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 9 : LIBRARY MANAGEMENT
    // ════════════════════════════════════════════════════════════════════════
    static void adminLibraryMenu(Scanner sc) {
        int choice;
        do {
            separator("LIBRARY MANAGEMENT");
            System.out.println("1. Add Book");
            System.out.println("2. View All Books");
            System.out.println("3. Remove Book");
            System.out.println("4. View All Issued Books");
            System.out.println("5. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1: {
                    System.out.print("Book title: ");
                    String title = sc.nextLine().trim();
                    System.out.print("Author: ");
                    String author = sc.nextLine().trim();
                    System.out.print("ISBN: ");
                    String isbn = sc.nextLine().trim();
                    System.out.print("Total copies: ");
                    int copies = readInt(sc);
                    LibraryBook book = new LibraryBook(libBookSeq++, title, author, isbn, copies);
                    libraryBooks.add(book);
                    log("ADMIN", "Added library book: " + title);
                    System.out.println("Book added. ID: " + book.id);
                    break;
                }
                case 2:
                    if (libraryBooks.isEmpty()) { System.out.println("No books in library."); break; }
                    libraryBooks.forEach(b -> System.out.println("  " + b));
                    break;
                case 3: {
                    System.out.print("Book ID to remove: ");
                    int bId = readInt(sc);
                    boolean rm = libraryBooks.removeIf(b -> b.id == bId);
                    System.out.println(rm ? "Book removed." : "Not found.");
                    if (rm) log("ADMIN", "Removed library book ID:" + bId);
                    break;
                }
                case 4:
                    if (bookIssues.isEmpty()) { System.out.println("No books issued."); break; }
                    System.out.printf("  %-6s %-6s %-6s %-20s %-20s %-20s %-10s%n",
                            "IssID", "BookID", "StdID", "IssueDate", "DueDate", "ReturnDate", "Returned");
                    System.out.println("  " + "-".repeat(90));
                    for (BookIssue bi : bookIssues)
                        System.out.printf("  %-6d %-6d %-6d %-20s %-20s %-20s %-10s%n",
                                bi.issueId, bi.bookId, bi.studentId,
                                bi.issueDate, bi.dueDate,
                                bi.returned ? bi.returnDate : "-",
                                bi.returned ? "YES" : "NO");
                    break;
                case 5: break;
                default: System.out.println("Enter 1-5.");
            }
        } while (choice != 5);
    }

    static void studentLibraryMenu(Scanner sc, Student student) {
        int choice;
        do {
            separator("LIBRARY - " + student.getName());
            System.out.println("1. View Available Books");
            System.out.println("2. Issue a Book");
            System.out.println("3. Return a Book");
            System.out.println("4. My Issued Books");
            System.out.println("5. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1:
                    if (libraryBooks.isEmpty()) { System.out.println("Library is empty."); break; }
                    libraryBooks.forEach(b -> System.out.println("  " + b));
                    break;

                case 2: {
                    System.out.print("Book ID to issue: ");
                    int bId = readInt(sc);
                    LibraryBook book = null;
                    for (LibraryBook b : libraryBooks) if (b.id == bId) { book = b; break; }
                    if (book == null) { System.out.println("Book not found."); break; }
                    if (book.availableCopies <= 0) { System.out.println("No copies available."); break; }
                    // Check not already issued to this student
                    for (BookIssue bi : bookIssues) {
                        if (bi.bookId == bId && bi.studentId == student.getId() && !bi.returned) {
                            System.out.println("You already have this book issued."); break;
                        }
                    }
                    book.availableCopies--;
                    BookIssue bi = new BookIssue(bookIssueSeq++, bId, student.getId());
                    bookIssues.add(bi);
                    log("STUDENT:" + student.getName(), "Issued book ID:" + bId + " - " + book.title);
                    System.out.printf("Book issued! Due date: %s%n", bi.dueDate);
                    break;
                }

                case 3: {
                    System.out.print("Issue ID to return: ");
                    int issId = readInt(sc);
                    BookIssue bi = null;
                    for (BookIssue b : bookIssues)
                        if (b.issueId == issId && b.studentId == student.getId()) { bi = b; break; }
                    if (bi == null) { System.out.println("Issue record not found."); break; }
                    if (bi.returned) { System.out.println("Already returned."); break; }
                    bi.returned   = true;
                    bi.returnDate = LocalDateTime.now().format(TS);
                    for (LibraryBook bk : libraryBooks)
                        if (bk.id == bi.bookId) { bk.availableCopies++; break; }
                    log("STUDENT:" + student.getName(), "Returned book issue ID:" + issId);
                    System.out.println("Book returned successfully.");
                    break;
                }

                case 4:
                    boolean any = false;
                    for (BookIssue bi : bookIssues) {
                        if (bi.studentId == student.getId()) {
                            String bookTitle = "Unknown";
                            for (LibraryBook bk : libraryBooks)
                                if (bk.id == bi.bookId) { bookTitle = bk.title; break; }
                            System.out.printf("  IssueID:%-4d | %-30s | Issued:%s | Due:%s | %s%n",
                                    bi.issueId, bookTitle, bi.issueDate, bi.dueDate,
                                    bi.returned ? "RETURNED on " + bi.returnDate : "ACTIVE");
                            any = true;
                        }
                    }
                    if (!any) System.out.println("  No books issued.");
                    break;

                case 5: break;
                default: System.out.println("Enter 1-5.");
            }
        } while (choice != 5);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 10 : PLACEMENT PORTAL
    // ════════════════════════════════════════════════════════════════════════
    static void adminPlacementMenu(Scanner sc, List<Student> students) {
        int choice;
        do {
            separator("PLACEMENT PORTAL - ADMIN");
            System.out.println("1. Add Placement Drive");
            System.out.println("2. View All Drives");
            System.out.println("3. Mark Selected Students");
            System.out.println("4. View Drive Registrations");
            System.out.println("5. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1: {
                    System.out.print("Company name: ");
                    String company = sc.nextLine().trim();
                    System.out.print("Role/Position: ");
                    String role = sc.nextLine().trim();
                    System.out.print("Drive date (yyyy-mm-dd): ");
                    String date = sc.nextLine().trim();
                    System.out.print("Minimum CGPA required (e.g. 6.5): ");
                    double minCgpa;
                    try { minCgpa = Double.parseDouble(sc.nextLine().trim()); }
                    catch (NumberFormatException e) { minCgpa = 0.0; }
                    System.out.print("Job description: ");
                    String desc = sc.nextLine().trim();
                    PlacementDrive pd = new PlacementDrive(placementSeq++, company, role,
                            date, minCgpa, desc);
                    placements.add(pd);
                    log("ADMIN", "Added placement drive: " + company + " - " + role);
                    System.out.println("Placement drive added. ID: " + pd.id);
                    break;
                }
                case 2:
                    if (placements.isEmpty()) { System.out.println("No placement drives."); break; }
                    for (PlacementDrive pd : placements) {
                        System.out.printf("  ID:%-3d | %-20s | %-20s | Date:%-12s | MinCGPA:%.1f%n",
                                pd.id, pd.companyName, pd.role, pd.driveDate, pd.minCgpa);
                        System.out.println("         " + pd.description);
                        System.out.println("         Registered:" + pd.registeredStudents.size()
                                + " | Selected:" + pd.selectedStudents.size());
                    }
                    break;
                case 3: {
                    System.out.print("Drive ID: ");
                    int pdId = readInt(sc);
                    PlacementDrive pd = null;
                    for (PlacementDrive p : placements) if (p.id == pdId) { pd = p; break; }
                    if (pd == null) { System.out.println("Drive not found."); break; }
                    if (pd.registeredStudents.isEmpty()) {
                        System.out.println("No students registered for this drive."); break;
                    }
                    System.out.println("Registered students:");
                    for (int sid : pd.registeredStudents) {
                        Student s = findStudent(students, sid);
                        System.out.println("  ID:" + sid + " - " + (s != null ? s.getName() : "Unknown"));
                    }
                    System.out.print("Enter student IDs to mark as selected (comma-separated, e.g. 101,102): ");
                    String[] ids = sc.nextLine().trim().split(",");
                    for (String idStr : ids) {
                        try {
                            int sid = Integer.parseInt(idStr.trim());
                            if (pd.registeredStudents.contains(sid) && !pd.selectedStudents.contains(sid)) {
                                pd.selectedStudents.add(sid);
                                Student s = findStudent(students, sid);
                                System.out.println("  Marked as selected: "
                                        + (s != null ? s.getName() : "ID:" + sid));
                            }
                        } catch (NumberFormatException ignored) {}
                    }
                    log("ADMIN", "Marked selected students for drive: " + pd.companyName);
                    break;
                }
                case 4: {
                    System.out.print("Drive ID: ");
                    int pdId = readInt(sc);
                    PlacementDrive pd = null;
                    for (PlacementDrive p : placements) if (p.id == pdId) { pd = p; break; }
                    if (pd == null) { System.out.println("Drive not found."); break; }
                    System.out.println("\n" + pd.companyName + " | " + pd.role);
                    System.out.println("Registered (" + pd.registeredStudents.size() + "):");
                    for (int sid : pd.registeredStudents) {
                        Student s = findStudent(students, sid);
                        String sel = pd.selectedStudents.contains(sid) ? " ✓ SELECTED" : "";
                        System.out.println("  " + sid + " - " + (s != null ? s.getName() : "?") + sel);
                    }
                    break;
                }
                case 5: break;
                default: System.out.println("Enter 1-5.");
            }
        } while (choice != 5);
    }

    static void studentPlacementMenu(Scanner sc, Student student) {
        int choice;
        do {
            separator("PLACEMENT PORTAL - " + student.getName());
            System.out.printf("  Your CGPA: %.2f%n%n", student.getCGPA());
            System.out.println("1. View All Placement Drives");
            System.out.println("2. Register for a Drive");
            System.out.println("3. My Registrations & Status");
            System.out.println("4. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1:
                    if (placements.isEmpty()) { System.out.println("No placement drives announced."); break; }
                    for (PlacementDrive pd : placements) {
                        boolean eligible = student.getCGPA() >= pd.minCgpa;
                        System.out.printf("  ID:%-3d | %-20s | %-20s | Date:%-12s | MinCGPA:%.1f | %s%n",
                                pd.id, pd.companyName, pd.role, pd.driveDate, pd.minCgpa,
                                eligible ? "Eligible" : "Not Eligible");
                        System.out.println("         " + pd.description);
                    }
                    break;

                case 2: {
                    System.out.print("Drive ID to register: ");
                    int pdId = readInt(sc);
                    PlacementDrive pd = null;
                    for (PlacementDrive p : placements) if (p.id == pdId) { pd = p; break; }
                    if (pd == null) { System.out.println("Drive not found."); break; }
                    if (student.getCGPA() < pd.minCgpa) {
                        System.out.printf("Sorry! Your CGPA (%.2f) does not meet the minimum requirement (%.1f).%n",
                                student.getCGPA(), pd.minCgpa);
                        break;
                    }
                    if (pd.registeredStudents.contains(student.getId())) {
                        System.out.println("You are already registered."); break;
                    }
                    pd.registeredStudents.add(student.getId());
                    log("STUDENT:" + student.getName(), "Registered for placement drive ID:" + pdId);
                    System.out.println("Registered for " + pd.companyName + " - " + pd.role);
                    break;
                }

                case 3:
                    boolean any = false;
                    for (PlacementDrive pd : placements) {
                        if (pd.registeredStudents.contains(student.getId())) {
                            String status = pd.selectedStudents.contains(student.getId())
                                    ? "✓ SELECTED" : "Registered (Result Pending)";
                            System.out.printf("  %-20s | %-20s | %s to %s | %s%n",
                                    pd.companyName, pd.role, pd.driveDate, pd.driveDate, status);
                            any = true;
                        }
                    }
                    if (!any) System.out.println("  Not registered for any drives.");
                    break;

                case 4: break;
                default: System.out.println("Enter 1-4.");
            }
        } while (choice != 4);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 11 : SCHOLARSHIP TRACKING
    // ════════════════════════════════════════════════════════════════════════
    static void adminScholarshipMenu(Scanner sc, List<Student> students) {
        int choice;
        do {
            separator("SCHOLARSHIP MANAGEMENT");
            System.out.println("1. Add Scholarship");
            System.out.println("2. View All Scholarships");
            System.out.println("3. Award Scholarship to Applicants");
            System.out.println("4. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1: {
                    System.out.print("Scholarship name: ");
                    String name = sc.nextLine().trim();
                    System.out.print("Eligibility criteria: ");
                    String criteria = sc.nextLine().trim();
                    System.out.print("Amount (INR): ");
                    double amount;
                    try { amount = Double.parseDouble(sc.nextLine().trim()); }
                    catch (NumberFormatException e) { amount = 0; }
                    System.out.print("Application deadline (yyyy-mm-dd): ");
                    String deadline = sc.nextLine().trim();
                    scholarships.add(new Scholarship(scholarshipSeq++, name, criteria, amount, deadline));
                    log("ADMIN", "Added scholarship: " + name);
                    System.out.println("Scholarship added.");
                    break;
                }
                case 2:
                    if (scholarships.isEmpty()) { System.out.println("No scholarships."); break; }
                    for (Scholarship s : scholarships) {
                        System.out.printf("  ID:%-3d | %-25s | Amount:%.0f | Deadline:%s%n",
                                s.id, s.name, s.amount, s.deadline);
                        System.out.println("  Criteria: " + s.criteria);
                        System.out.println("  Applicants:" + s.applicants.size()
                                + " | Awarded:" + s.awardedTo.size());
                        System.out.println();
                    }
                    break;
                case 3: {
                    System.out.print("Scholarship ID: ");
                    int schId = readInt(sc);
                    Scholarship sch = null;
                    for (Scholarship s : scholarships) if (s.id == schId) { sch = s; break; }
                    if (sch == null) { System.out.println("Not found."); break; }
                    if (sch.applicants.isEmpty()) { System.out.println("No applicants."); break; }
                    System.out.println("Applicants:");
                    for (int sid : sch.applicants) {
                        Student st = findStudent(students, sid);
                        System.out.println("  " + sid + " - " + (st != null ? st.getName() : "Unknown"));
                    }
                    System.out.print("Enter student IDs to award (comma-separated): ");
                    for (String idStr : sc.nextLine().trim().split(",")) {
                        try {
                            int sid = Integer.parseInt(idStr.trim());
                            if (sch.applicants.contains(sid) && !sch.awardedTo.contains(sid)) {
                                sch.awardedTo.add(sid);
                                Student st = findStudent(students, sid);
                                System.out.println("  Awarded to: " + (st != null ? st.getName() : "ID:" + sid));
                            }
                        } catch (NumberFormatException ignored) {}
                    }
                    log("ADMIN", "Awarded scholarship: " + sch.name);
                    break;
                }
                case 4: break;
                default: System.out.println("Enter 1-4.");
            }
        } while (choice != 4);
    }

    static void studentScholarshipMenu(Scanner sc, Student student) {
        int choice;
        do {
            separator("SCHOLARSHIP - " + student.getName());
            System.out.println("1. View Available Scholarships");
            System.out.println("2. Apply for Scholarship");
            System.out.println("3. My Applications & Status");
            System.out.println("4. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1:
                    if (scholarships.isEmpty()) { System.out.println("No scholarships available."); break; }
                    for (Scholarship s : scholarships) {
                        System.out.printf("  ID:%-3d | %-25s | Amount:INR %.0f | Deadline:%s%n",
                                s.id, s.name, s.amount, s.deadline);
                        System.out.println("  Criteria: " + s.criteria);
                    }
                    break;

                case 2: {
                    System.out.print("Scholarship ID to apply: ");
                    int schId = readInt(sc);
                    Scholarship sch = null;
                    for (Scholarship s : scholarships) if (s.id == schId) { sch = s; break; }
                    if (sch == null) { System.out.println("Not found."); break; }
                    if (sch.applicants.contains(student.getId())) {
                        System.out.println("Already applied."); break;
                    }
                    sch.applicants.add(student.getId());
                    log("STUDENT:" + student.getName(), "Applied for scholarship: " + sch.name);
                    System.out.println("Applied for: " + sch.name);
                    break;
                }

                case 3:
                    boolean any = false;
                    for (Scholarship s : scholarships) {
                        if (s.applicants.contains(student.getId())) {
                            String status = s.awardedTo.contains(student.getId())
                                    ? "✓ AWARDED (INR " + (int)s.amount + ")"
                                    : "Under Review";
                            System.out.printf("  %-25s | %s%n", s.name, status);
                            any = true;
                        }
                    }
                    if (!any) System.out.println("  No scholarship applications.");
                    break;

                case 4: break;
                default: System.out.println("Enter 1-4.");
            }
        } while (choice != 4);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 12 : COMPLAINT / GRIEVANCE SYSTEM
    // ════════════════════════════════════════════════════════════════════════
    static void studentComplaintMenu(Scanner sc, Student student) {
        int choice;
        do {
            separator("COMPLAINT / GRIEVANCE - " + student.getName());
            System.out.println("1. File New Complaint");
            System.out.println("2. View My Complaints");
            System.out.println("3. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1: {
                    System.out.print("Subject: ");
                    String subject = sc.nextLine().trim();
                    System.out.print("Detailed description: ");
                    String desc = sc.nextLine().trim();
                    Complaint c = new Complaint(complaintSeq++, student.getId(),
                            student.getName(), subject, desc);
                    complaints.add(c);
                    log("STUDENT:" + student.getName(), "Filed complaint: " + subject);
                    System.out.println("Complaint filed. ID: " + c.id);
                    break;
                }
                case 2:
                    boolean any = false;
                    for (Complaint c : complaints) {
                        if (c.studentId == student.getId()) {
                            System.out.printf("  ID:%-4d | %-30s | Status:%-10s | Filed:%s%n",
                                    c.id, c.subject, c.status, c.filedAt);
                            if (!c.resolution.isEmpty())
                                System.out.println("         Resolution: " + c.resolution);
                            any = true;
                        }
                    }
                    if (!any) System.out.println("  No complaints filed.");
                    break;
                case 3: break;
                default: System.out.println("Enter 1-3.");
            }
        } while (choice != 3);
    }

    static void adminGrievanceMenu(Scanner sc) {
        int choice;
        do {
            separator("GRIEVANCE / COMPLAINT MANAGEMENT");
            System.out.println("1. View Open Complaints");
            System.out.println("2. View All Complaints");
            System.out.println("3. Resolve a Complaint");
            System.out.println("4. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1:
                    boolean anyOpen = false;
                    for (Complaint c : complaints) {
                        if (!c.status.equals("RESOLVED")) {
                            System.out.printf("  ID:%-4d | %-15s | %-30s | %s | %s%n",
                                    c.id, c.studentName, c.subject, c.status, c.filedAt);
                            System.out.println("  Desc: " + c.description);
                            anyOpen = true;
                        }
                    }
                    if (!anyOpen) System.out.println("  No open complaints.");
                    break;
                case 2:
                    if (complaints.isEmpty()) { System.out.println("No complaints."); break; }
                    for (Complaint c : complaints) {
                        System.out.printf("  ID:%-4d | %-15s | %-30s | %s%n",
                                c.id, c.studentName, c.subject, c.status);
                        if (!c.resolution.isEmpty())
                            System.out.println("  Resolution: " + c.resolution);
                    }
                    break;
                case 3: {
                    System.out.print("Complaint ID: ");
                    int cId = readInt(sc);
                    Complaint comp = null;
                    for (Complaint c : complaints) if (c.id == cId) { comp = c; break; }
                    if (comp == null) { System.out.println("Not found."); break; }
                    System.out.print("Set status (1=IN_REVIEW, 2=RESOLVED): ");
                    int st = readInt(sc);
                    comp.status = (st == 2) ? "RESOLVED" : "IN_REVIEW";
                    if (st == 2) {
                        System.out.print("Resolution note: ");
                        comp.resolution = sc.nextLine().trim();
                    }
                    log("ADMIN", "Updated complaint ID:" + cId + " -> " + comp.status);
                    System.out.println("Complaint updated.");
                    break;
                }
                case 4: break;
                default: System.out.println("Enter 1-4.");
            }
        } while (choice != 4);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FEATURE 13 : PERFORMANCE ANALYTICS (Faculty view)
    // ════════════════════════════════════════════════════════════════════════
    static void facultyPerformanceAnalytics(Scanner sc, List<Student> students,
                                            List<Course> courses) {
        separator("PERFORMANCE ANALYTICS");
        if (courses.isEmpty()) { System.out.println("No courses."); return; }
        courses.forEach(c -> System.out.println("  " + c.code + " - " + c.name));
        System.out.print("Course code (or ALL for class-wide): ");
        String input = sc.nextLine().trim().toUpperCase();

        List<String> targetCodes = new ArrayList<>();
        if (input.equals("ALL")) {
            for (Course c : courses) targetCodes.add(c.code);
        } else {
            if (findCourse(courses, input) != null) targetCodes.add(input);
            else { System.out.println("Course not found."); return; }
        }

        for (String code : targetCodes) {
            Course c = findCourse(courses, code);
            System.out.println("\n  Course: " + code + (c != null ? " - " + c.name : ""));
            System.out.println("  " + "-".repeat(50));

            int sum = 0, count = 0, highest = -1, lowest = 101;
            int aPlus = 0, a = 0, b = 0, cGrade = 0, dGrade = 0, fail = 0;
            for (Student s : students) {
                if (!s.isEnrolled(code)) continue;
                int marks = s.getGrade(code);
                if (marks < 0) continue;
                sum += marks; count++;
                if (marks > highest) highest = marks;
                if (marks < lowest)  lowest  = marks;
                if      (marks >= 90) aPlus++;
                else if (marks >= 80) a++;
                else if (marks >= 70) b++;
                else if (marks >= 60) cGrade++;
                else if (marks >= 50) dGrade++;
                else fail++;
            }

            if (count == 0) {
                System.out.println("  No graded students for this course.");
                continue;
            }
            System.out.printf("  Graded Students : %d%n", count);
            System.out.printf("  Average Marks   : %.2f / 100%n", (double) sum / count);
            System.out.printf("  Highest Marks   : %d%n", highest);
            System.out.printf("  Lowest Marks    : %d%n", lowest);
            System.out.println("\n  Grade Distribution:");
            System.out.printf("    A+ (90-100): %d  |  A (80-89): %d  |  B (70-79): %d%n",
                    aPlus, a, b);
            System.out.printf("    C  (60-69) : %d  |  D (50-59): %d  |  F (<50)  : %d%n",
                    cGrade, dGrade, fail);

            // Attendance summary
            double totalPct = 0; int attCount = 0;
            for (Student s : students) {
                if (!s.isEnrolled(code)) continue;
                double pct = s.getPercentage(code);
                if (s.getCourseAttendance().get(code)[1] > 0) { totalPct += pct; attCount++; }
            }
            if (attCount > 0)
                System.out.printf("%n  Avg Attendance  : %.2f%%%n", totalPct / attCount);
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  ADMIN MENU  (Updated with 8 new features)
    // ════════════════════════════════════════════════════════════════════════
    static void adminMenu(Scanner sc, List<Faculty> faculties, List<Student> students,
                          List<Course> courses, List<Classroom> classrooms) {
        System.out.print("Enter Admin Password: ");
        String ap = sc.nextLine();
        if (!ap.equals(ADMIN_PASSWORD)) {
            System.out.println("Wrong admin password!");
            log("ADMIN", "Failed login attempt"); return;
        }
        log("ADMIN", "Logged in");

        int choice;
        do {
            separator("ADMIN MENU");
            System.out.println(" 1.  Add Faculty");
            System.out.println(" 2.  Remove Faculty");
            System.out.println(" 3.  View All Faculty");
            System.out.println(" 4.  Change Faculty Password");
            System.out.println(" 5.  Add Course");
            System.out.println(" 6.  Remove Course");
            System.out.println(" 7.  View All Courses");
            System.out.println(" 8.  View Audit Log");
            System.out.println(" 9.  Register Students");
            System.out.println("10.  Manage Classrooms");
            System.out.println("11.  Save All Data (File + DB)");
            System.out.println("--- NEW FEATURES ---");
            System.out.println("12.  Group Project Management");       // Feature 3
            System.out.println("13.  Notice Board");                   // Feature 4
            System.out.println("14.  Exam Schedule");                  // Feature 8
            System.out.println("15.  Library Management");             // Feature 9
            System.out.println("16.  Placement Portal");               // Feature 10
            System.out.println("17.  Scholarship Management");         // Feature 11
            System.out.println("18.  Grievance / Complaints");         // Feature 12
            System.out.println("19.  Logout");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {

                case 1: {
                    System.out.print("Faculty ID: ");
                    int fid = readInt(sc);
                    if (findFaculty(faculties, fid) != null) { System.out.println("ID exists!"); break; }
                    System.out.print("Name: ");       String fn = sc.nextLine().trim();
                    String fp;
                    while (true) {
                        System.out.print("Password: "); fp = sc.nextLine();
                        if (isStrongPassword(fp)) break; System.out.println("Weak password!");
                    }
                    System.out.print("Department: "); String dept = sc.nextLine().trim();
                    Faculty f = new Faculty(fid, fn, fp, dept);
                    faculties.add(f);
                    DatabaseManager.upsertFaculty(f);
                    log("ADMIN", "Added faculty: " + fid + " - " + fn);
                    System.out.println("Faculty added.");
                    break;
                }
                case 2: {
                    System.out.print("Faculty ID to remove: ");
                    int rfid = readInt(sc);
                    Faculty toRm = findFaculty(faculties, rfid);
                    if (toRm == null) { System.out.println("Not found."); break; }
                    faculties.remove(toRm);
                    DatabaseManager.deleteFaculty(rfid);
                    log("ADMIN", "Removed faculty: " + rfid);
                    System.out.println("Faculty removed.");
                    break;
                }
                case 3:
                    separator("ALL FACULTY");
                    if (faculties.isEmpty()) System.out.println("No faculty.");
                    else faculties.forEach(f -> System.out.println("  " + f));
                    break;

                case 4: {
                    System.out.print("Faculty ID: ");
                    int cfid = readInt(sc);
                    Faculty cf = findFaculty(faculties, cfid);
                    if (cf == null) { System.out.println("Not found."); break; }
                    String np;
                    while (true) {
                        System.out.print("New password: "); np = sc.nextLine();
                        if (isStrongPassword(np)) break; System.out.println("Weak password!");
                    }
                    cf.setPassword(np);
                    DatabaseManager.upsertFaculty(cf);
                    log("ADMIN", "Reset password for faculty: " + cfid);
                    System.out.println("Password updated.");
                    break;
                }
                case 5: {
                    System.out.print("Course Code (e.g. CS401): ");
                    String cc = sc.nextLine().trim().toUpperCase();
                    if (findCourse(courses, cc) != null) { System.out.println("Already exists!"); break; }
                    System.out.print("Course Name: ");                  String cname  = sc.nextLine().trim();
                    System.out.print("Faculty Name for this course: "); String cfname = sc.nextLine().trim();
                    Course nc = new Course(cc, cname, cfname);
                    System.out.print("Add timetable slots? (Y/N): ");
                    if (sc.nextLine().trim().equalsIgnoreCase("Y")) {
                        System.out.print("How many slots? "); int ns = readInt(sc);
                        for (int i = 0; i < ns; i++) {
                            System.out.print("Slot " + (i + 1) + " (e.g. MON 09:00-10:00): ");
                            nc.addSlot(sc.nextLine().trim());
                        }
                    }
                    courses.add(nc);
                    for (Student s : students) s.enrollCourse(cc);
                    DatabaseManager.upsertCourse(nc);
                    log("ADMIN", "Added course: " + cc + " - " + cname);
                    System.out.println("Course added and all students enrolled.");
                    break;
                }
                case 6: {
                    System.out.print("Course Code to remove: ");
                    String rc = sc.nextLine().trim().toUpperCase();
                    Course toRmC = findCourse(courses, rc);
                    if (toRmC == null) { System.out.println("Not found."); break; }
                    courses.remove(toRmC);
                    DatabaseManager.deleteCourse(rc);
                    log("ADMIN", "Removed course: " + rc);
                    System.out.println("Course removed.");
                    break;
                }
                case 7:
                    separator("ALL COURSES");
                    if (courses.isEmpty()) { System.out.println("No courses."); break; }
                    for (Course c : courses) {
                        System.out.println("  " + c);
                        if (c.timetableSlots.isEmpty()) System.out.println("    No slots.");
                        else c.timetableSlots.forEach(s -> System.out.println("    " + s));
                    }
                    break;

                case 8:  showAuditLog(); break;
                case 9:  registerStudents(sc, students, courses); break;
                case 10: classroomMenu(sc, classrooms); break;

                case 11:
                    saveAllData(students, faculties, courses, classrooms);
                    System.out.println("Data saved to files and DB.");
                    break;

                // ── NEW FEATURE OPTIONS ──────────────────────────────────────
                case 12: adminGroupProjectMenu(sc, faculties, students); break;
                case 13: adminNoticeMenu(sc); break;
                case 14: adminExamScheduleMenu(sc, courses); break;
                case 15: adminLibraryMenu(sc); break;
                case 16: adminPlacementMenu(sc, students); break;
                case 17: adminScholarshipMenu(sc, students); break;
                case 18: adminGrievanceMenu(sc); break;

                case 19:
                    log("ADMIN", "Logged out");
                    System.out.println("Admin logged out."); break;

                default: System.out.println("Invalid choice. Enter 1-19.");
            }
        } while (choice != 19);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  CLASSROOM MANAGEMENT
    // ════════════════════════════════════════════════════════════════════════
    static void classroomMenu(Scanner sc, List<Classroom> classrooms) {
        int choice;
        do {
            separator("CLASSROOM MANAGEMENT");
            System.out.println("1. Add Classroom");
            System.out.println("2. Remove Classroom");
            System.out.println("3. View All Classrooms");
            System.out.println("4. Back");
            System.out.print("Choice: ");
            choice = readInt(sc);
            switch (choice) {
                case 1: {
                    System.out.print("Room ID (e.g. LH-101): ");
                    String rid = sc.nextLine().trim().toUpperCase();
                    if (findClassroom(classrooms, rid) != null) { System.out.println("Already exists!"); break; }
                    System.out.print("Building: "); String bld = sc.nextLine().trim();
                    System.out.print("Capacity: "); int cap = readInt(sc);
                    Classroom r = new Classroom(rid, bld, cap);
                    classrooms.add(r);
                    DatabaseManager.upsertClassroom(r);
                    log("ADMIN", "Added classroom: " + rid);
                    System.out.println("Classroom added.");
                    break;
                }
                case 2: {
                    System.out.print("Room ID to remove: ");
                    String rid = sc.nextLine().trim().toUpperCase();
                    Classroom rm = findClassroom(classrooms, rid);
                    if (rm == null) { System.out.println("Not found."); break; }
                    if (rm.isOccupied) { System.out.println("Room is occupied."); break; }
                    classrooms.remove(rm);
                    log("ADMIN", "Removed classroom: " + rid);
                    System.out.println("Classroom removed.");
                    break;
                }
                case 3:
                    separator("ALL CLASSROOMS");
                    if (classrooms.isEmpty()) { System.out.println("No classrooms."); break; }
                    classrooms.forEach(r -> System.out.println("  " + r));
                    break;
                case 4: break;
                default: System.out.println("Enter 1-4.");
            }
        } while (choice != 4);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  FACULTY MENU  (Updated with 7 new features)
    // ════════════════════════════════════════════════════════════════════════
    static void facultyMenu(Scanner sc, List<Faculty> faculties, List<Student> students,
                             List<Course> courses, List<Classroom> classrooms,
                             ConcurrencySimulator simulator) {
        System.out.print("Enter Faculty ID: ");
        int fid = readInt(sc);
        Faculty faculty = findFaculty(faculties, fid);
        if (faculty == null) {
            System.out.println("Faculty not found.");
            log("FACULTY:" + fid, "Login failed - ID not found"); return;
        }
        System.out.print("Enter Password: ");
        if (!faculty.checkPassword(sc.nextLine())) {
            System.out.println("Wrong password!");
            log("FACULTY:" + fid, "Login failed - wrong password"); return;
        }
        log("FACULTY:" + faculty.name, "Logged in");
        System.out.println("Welcome, " + faculty.name + "!");

        int choice;
        do {
            separator("FACULTY MENU - " + faculty.name);
            System.out.println(" 1.  Mark Attendance");
            System.out.println(" 2.  View All Students");
            System.out.println(" 3.  Search Student");
            System.out.println(" 4.  Unlock Student Account");
            System.out.println(" 5.  Add Student");
            System.out.println(" 6.  Remove Student");
            System.out.println(" 7.  Edit Student Name");
            System.out.println(" 8.  Reset Student Password");
            System.out.println(" 9.  Low Attendance Report");
            System.out.println("10.  Enter Grades");
            System.out.println("11.  View Grade Report");
            System.out.println("12.  View Timetable");
            System.out.println("13.  Simulate Class Session (Multithreading)");
            System.out.println("14.  View Session Status");
            System.out.println("--- NEW FEATURES ---");
            System.out.println("15.  MCQ Test Management");             // Feature 2
            System.out.println("16.  Assignment Management & Grading"); // Feature 1
            System.out.println("17.  Study Material Upload");           // Feature 6
            System.out.println("18.  View Course Feedback");            // Feature 7
            System.out.println("19.  Performance Analytics");           // Feature 13
            System.out.println("20.  Leave Application Approval");      // Feature 5
            System.out.println("21.  View Notice Board");               // Feature 4
            System.out.println("22.  Logout");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {

                case 1: {
                    if (courses.isEmpty()) { System.out.println("No courses."); break; }
                    System.out.println("Courses:");
                    courses.forEach(c -> System.out.println("  " + c.code + " - " + c.name));
                    System.out.print("Course code: ");
                    String attCode = sc.nextLine().trim().toUpperCase();
                    Course attCourse = findCourse(courses, attCode);
                    if (attCourse == null) { System.out.println("Course not found."); break; }
                    attCourse.totalClasses++;
                    System.out.println("Marking attendance for " + attCourse.name
                            + " - Class #" + attCourse.totalClasses);
                    for (Student s : students) {
                        if (!s.isEnrolled(attCode)) continue;
                        System.out.print("  Is " + s.getName() + " present? (Y/N): ");
                        if (sc.nextLine().trim().equalsIgnoreCase("Y")) s.markPresent(attCode);
                        else s.markAbsent(attCode);
                    }
                    for (Student s : students) {
                        if (!s.isEnrolled(attCode)) continue;
                        int[] a = s.getCourseAttendance().get(attCode);
                        if (a != null) DatabaseManager.upsertAttendance(s.getId(), attCode, a[0], a[1]);
                    }
                    DatabaseManager.upsertCourse(attCourse);
                    log("FACULTY:" + faculty.name,
                            "Marked attendance for " + attCode + " (Class #" + attCourse.totalClasses + ")");
                    System.out.println("Attendance saved.");
                    break;
                }
                case 2:
                    if (students.isEmpty()) { System.out.println("No students."); break; }
                    for (Student s : students) {
                        s.showDetails(); s.showCourseAttendance();
                        System.out.println("-".repeat(42));
                    }
                    break;

                case 3: {
                    System.out.print("Student ID: ");
                    Student s3 = findStudent(students, readInt(sc));
                    if (s3 == null) { System.out.println("Not found."); break; }
                    s3.showDetails(); s3.showCourseAttendance();
                    s3.showGrades(); s3.showHistory();
                    break;
                }
                case 4: {
                    System.out.print("Student ID to unlock: ");
                    Student su = findStudent(students, readInt(sc));
                    if (su == null) { System.out.println("Not found."); break; }
                    su.unlockAccount();
                    DatabaseManager.upsertStudent(su);
                    log("FACULTY:" + faculty.name, "Unlocked: " + su.getId());
                    System.out.println("Unlocked: " + su.getName());
                    break;
                }
                case 5: {
                    System.out.print("Student ID: ");
                    int nid = readInt(sc);
                    if (findStudent(students, nid) != null) { System.out.println("ID exists!"); break; }
                    System.out.print("Name: ");
                    String nn = sc.nextLine().trim();
                    if (nn.isEmpty()) { System.out.println("Name empty."); break; }
                    String np5;
                    while (true) {
                        System.out.print("Password: "); np5 = sc.nextLine();
                        if (isStrongPassword(np5)) break; System.out.println("Weak password!");
                    }
                    String otp5 = generateOtp();
                    System.out.println("*** Recovery OTP: " + otp5 + " ***");
                    Student ns = new Student(nid, nn, np5, otp5);
                    for (Course c : courses) ns.enrollCourse(c.code);
                    students.add(ns);
                    DatabaseManager.upsertStudent(ns);
                    log("FACULTY:" + faculty.name, "Added student: " + nid + " - " + nn);
                    System.out.println("Student added.");
                    break;
                }
                case 6: {
                    System.out.print("Student ID to remove: ");
                    int rid = readInt(sc);
                    Student sr = findStudent(students, rid);
                    if (sr == null) { System.out.println("Not found."); break; }
                    students.remove(sr);
                    DatabaseManager.deleteStudent(rid);
                    log("FACULTY:" + faculty.name, "Removed student: " + rid);
                    System.out.println(sr.getName() + " removed.");
                    break;
                }
                case 7: {
                    System.out.print("Student ID: ");
                    Student se = findStudent(students, readInt(sc));
                    if (se == null) { System.out.println("Not found."); break; }
                    System.out.print("New name: ");
                    String en = sc.nextLine().trim();
                    if (en.isEmpty()) { System.out.println("Empty."); break; }
                    String old = se.getName(); se.setName(en);
                    DatabaseManager.upsertStudent(se);
                    log("FACULTY:" + faculty.name, "Renamed " + se.getId() + ": " + old + " -> " + en);
                    System.out.println("Name updated.");
                    break;
                }
                case 8: {
                    System.out.print("Student ID: ");
                    Student srp = findStudent(students, readInt(sc));
                    if (srp == null) { System.out.println("Not found."); break; }
                    String rp;
                    while (true) {
                        System.out.print("New password: "); rp = sc.nextLine();
                        if (isStrongPassword(rp)) break; System.out.println("Weak!");
                    }
                    String newOtp = generateOtp();
                    System.out.println("*** New Recovery OTP: " + newOtp + " ***");
                    srp.resetPassword(rp); srp.recoveryOtp = newOtp;
                    DatabaseManager.upsertStudent(srp);
                    log("FACULTY:" + faculty.name, "Reset password for: " + srp.getId());
                    System.out.println("Password reset.");
                    break;
                }
                case 9: {
                    System.out.print("Course code (or ALL): ");
                    String lac = sc.nextLine().trim().toUpperCase();
                    separator("LOW ATTENDANCE REPORT (< 75%)");
                    boolean any = false;
                    for (Student s : students) {
                        double pct = lac.equals("ALL") ? s.getOverallPercentage()
                                                       : s.getPercentage(lac);
                        if (pct < 75) {
                            System.out.printf("  ID:%-6d | %-20s | %.2f%%%n",
                                    s.getId(), s.getName(), pct);
                            any = true;
                        }
                    }
                    if (!any) System.out.println("  All students >= 75%.");
                    break;
                }
                case 10: {
                    System.out.println("Courses:");
                    courses.forEach(c -> System.out.println("  " + c.code + " - " + c.name));
                    System.out.print("Course code: ");
                    String gc = sc.nextLine().trim().toUpperCase();
                    if (findCourse(courses, gc) == null) { System.out.println("Not found."); break; }
                    for (Student s : students) {
                        if (!s.isEnrolled(gc)) continue;
                        System.out.print("  Marks for " + s.getName() + " (0-100, -1=skip): ");
                        int marks = readInt(sc);
                        if (marks >= 0 && marks <= 100) {
                            s.setGrade(gc, marks);
                            DatabaseManager.upsertGrade(s.getId(), gc, marks);
                        }
                    }
                    log("FACULTY:" + faculty.name, "Entered grades for: " + gc);
                    System.out.println("Grades saved.");
                    break;
                }
                case 11: {
                    System.out.println("Courses:");
                    courses.forEach(c -> System.out.println("  " + c.code + " - " + c.name));
                    System.out.print("Course code: ");
                    String gr = sc.nextLine().trim().toUpperCase();
                    separator("GRADE REPORT - " + gr);
                    System.out.printf("  %-6s %-20s %-8s %-6s%n", "ID", "Name", "Marks", "Grade");
                    System.out.println("  " + "-".repeat(44));
                    for (Student s : students) {
                        if (!s.isEnrolled(gr)) continue;
                        int m = s.getGrade(gr);
                        System.out.printf("  %-6d %-20s %-8s %-6s%n",
                                s.getId(), s.getName(),
                                m == -1 ? "-" : String.valueOf(m),
                                m == -1 ? "-" : letterGrade(m));
                    }
                    break;
                }
                case 12:
                    separator("TIMETABLE");
                    if (courses.isEmpty()) { System.out.println("No courses."); break; }
                    for (Course c : courses) {
                        System.out.println("  " + c);
                        if (c.timetableSlots.isEmpty()) System.out.println("    No slots.");
                        else c.timetableSlots.forEach(s -> System.out.println("    " + s));
                    }
                    break;

                case 13: {
                    if (courses.isEmpty())    { System.out.println("No courses."); break; }
                    if (classrooms.isEmpty()) { System.out.println("No classrooms."); break; }
                    if (simulator.isShutdown()){ System.out.println("Simulator pool is shut down."); break; }
                    System.out.println("Courses:");
                    courses.forEach(c -> System.out.println("  " + c.code + " - " + c.name));
                    System.out.print("Course code: ");
                    String sc13 = sc.nextLine().trim().toUpperCase();
                    Course c13  = findCourse(courses, sc13);
                    if (c13 == null) { System.out.println("Not found."); break; }
                    System.out.println("Available rooms:");
                    classrooms.forEach(r -> System.out.println("  " + r));
                    System.out.print("Room ID: ");
                    String rid13    = sc.nextLine().trim().toUpperCase();
                    Classroom room13 = findClassroom(classrooms, rid13);
                    if (room13 == null) { System.out.println("Room not found."); break; }
                    System.out.print("Session duration in seconds (1-30): ");
                    int dur = readInt(sc);
                    if (dur < 1 || dur > 30) { System.out.println("Enter 1-30."); break; }
                    List<Student> enrolled = new ArrayList<>();
                    for (Student s : students)
                        if (s.isEnrolled(c13.code)) enrolled.add(s);
                    simulator.startSession(c13, room13, enrolled, dur);
                    System.out.println("Session started in background.");
                    break;
                }
                case 14: simulator.showStatus(); break;

                // ── NEW FEATURE OPTIONS ──────────────────────────────────────
                case 15: facultyMCQMenu(sc, faculty, courses); break;
                case 16: facultyViewAndGradeAssignments(sc, faculty, courses); break;
                case 17: facultyStudyMaterialMenu(sc, faculty, courses); break;
                case 18: facultyViewFeedback(sc, faculty, courses); break;
                case 19: facultyPerformanceAnalytics(sc, students, courses); break;
                case 20: facultyLeaveApprovalMenu(sc, faculty); break;
                case 21: viewNotices("FACULTY"); break;

                case 22:
                    log("FACULTY:" + faculty.name, "Logged out");
                    System.out.println("Logged out."); break;

                default: System.out.println("Invalid choice. Enter 1-22.");
            }
        } while (choice != 22);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  STUDENT MENU  (Updated with 13 new features)
    // ════════════════════════════════════════════════════════════════════════
    static void studentMenu(Scanner sc, List<Student> students, List<Course> courses) {
        System.out.print("Student ID: ");
        int sid = readInt(sc);
        Student logged = findStudent(students, sid);
        if (logged == null) {
            System.out.println("Student not found.");
            log("STUDENT:" + sid, "Login failed - ID not found"); return;
        }

        if (logged.isLocked()) {
            System.out.println("Account locked!");
            System.out.print("Use recovery OTP? (Y/N): ");
            if (sc.nextLine().trim().equalsIgnoreCase("Y")) {
                System.out.print("4-digit OTP: ");
                if (logged.verifyOtp(sc.nextLine().trim())) {
                    String np;
                    while (true) {
                        System.out.print("New password: "); np = sc.nextLine();
                        if (isStrongPassword(np)) break; System.out.println("Weak!");
                    }
                    logged.resetPassword(np);
                    DatabaseManager.upsertStudent(logged);
                    log("STUDENT:" + sid, "Self-unlocked via OTP");
                    System.out.println("Password reset. Please log in again.");
                } else {
                    System.out.println("Wrong OTP. Contact faculty.");
                    log("STUDENT:" + sid, "OTP recovery failed");
                }
            }
            return;
        }

        System.out.print("Password: ");
        if (!logged.checkPassword(sc.nextLine())) {
            if (logged.isLocked()) System.out.println("Account locked after 3 wrong attempts!");
            else System.out.println("Wrong password. " + logged.getRemainingAttempts() + " attempt(s) left.");
            DatabaseManager.upsertStudent(logged);
            log("STUDENT:" + sid, "Login failed - wrong password"); return;
        }

        log("STUDENT:" + logged.getName(), "Logged in");
        System.out.println("Welcome, " + logged.getName() + "!");

        int choice;
        do {
            separator("STUDENT MENU - " + logged.getName());
            System.out.println(" 1.  My Details & Overall Attendance");
            System.out.println(" 2.  Course-wise Attendance");
            System.out.println(" 3.  My Grades");
            System.out.println(" 4.  My Timetable");
            System.out.println(" 5.  Attendance History");
            System.out.println(" 6.  Change Password");
            System.out.println("--- NEW FEATURES ---");
            System.out.println(" 7.  Submit Assignment");             // Feature 1
            System.out.println(" 8.  My Submitted Assignments");      // Feature 1
            System.out.println(" 9.  MCQ Tests");                    // Feature 2
            System.out.println("10.  View Study Materials");          // Feature 6
            System.out.println("11.  View Notice Board");             // Feature 4
            System.out.println("12.  Apply / View Leave");            // Feature 5
            System.out.println("13.  Submit Course Feedback");        // Feature 7
            System.out.println("14.  Library (Issue / Return)");      // Feature 9
            System.out.println("15.  Placement Portal");              // Feature 10
            System.out.println("16.  Scholarship");                   // Feature 11
            System.out.println("17.  Complaints / Grievances");       // Feature 12
            System.out.println("18.  My Project Group");              // Feature 3
            System.out.println("19.  Exam Schedule");                 // Feature 8
            System.out.println("20.  Logout");
            System.out.print("Choice: ");
            choice = readInt(sc);

            switch (choice) {
                case 1:  logged.showDetails(); break;
                case 2:  logged.showCourseAttendance(); break;
                case 3:  logged.showGrades(); break;
                case 4: {
                    separator("MY TIMETABLE");
                    boolean any = false;
                    for (Course c : courses) {
                        if (!logged.isEnrolled(c.code)) continue;
                        System.out.println("  " + c.code + " - " + c.name);
                        if (c.timetableSlots.isEmpty()) System.out.println("    No slots yet.");
                        else c.timetableSlots.forEach(s -> System.out.println("    " + s));
                        any = true;
                    }
                    if (!any) System.out.println("  Not enrolled in any courses.");
                    break;
                }
                case 5:  logged.showHistory(); break;
                case 6: {
                    String np;
                    while (true) {
                        System.out.print("New password: "); np = sc.nextLine();
                        if (isStrongPassword(np)) break; System.out.println("Weak!");
                    }
                    logged.changePassword(np);
                    DatabaseManager.upsertStudent(logged);
                    log("STUDENT:" + logged.getName(), "Changed password");
                    System.out.println("Password changed.");
                    break;
                }

                // ── NEW FEATURE OPTIONS ──────────────────────────────────────
                case 7:  studentSubmitAssignment(sc, logged, courses); break;
                case 8:  studentViewMyAssignments(logged); break;
                case 9:  studentMCQMenu(sc, logged); break;
                case 10: studentViewStudyMaterials(sc, logged, courses); break;
                case 11: viewNotices("STUDENT"); break;
                case 12: studentLeaveMenu(sc, logged); break;
                case 13: studentFeedbackMenu(sc, logged, courses); break;
                case 14: studentLibraryMenu(sc, logged); break;
                case 15: studentPlacementMenu(sc, logged); break;
                case 16: studentScholarshipMenu(sc, logged); break;
                case 17: studentComplaintMenu(sc, logged); break;
                case 18: studentViewProjectGroup(logged, students); break;
                case 19: viewExamSchedule(); break;

                case 20:
                    log("STUDENT:" + logged.getName(), "Logged out");
                    System.out.println("Logged out."); break;

                default: System.out.println("Enter 1-20.");
            }
        } while (choice != 20);
    }


    // ════════════════════════════════════════════════════════════════════════
    //  PERSISTENCE HELPERS & UTILITIES
    // ════════════════════════════════════════════════════════════════════════
    static void saveAllData() {
        saveAllData(students, faculties, courses, classrooms);
    }

    static void saveAllData(List<Student> students, List<Faculty> faculties,
                            List<Course> courses, List<Classroom> classrooms) {
        FileHandler.initDir();
        FileHandler.saveFaculty(faculties);
        FileHandler.saveCourses(courses);
        FileHandler.saveClassrooms(classrooms);
        FileHandler.saveStudents(students);
        FileHandler.saveAttendance(students);
        FileHandler.saveGrades(students);
        FileHandler.saveAuditLog();
        DatabaseManager.syncAll(students, faculties, courses, classrooms);
    }

    static void loadAllData(List<Student> students, List<Faculty> faculties,
                            List<Course> courses, List<Classroom> classrooms) {
        FileHandler.initDir();

        List<Faculty> fFromFile = new ArrayList<>();
        FileHandler.loadFaculty(fFromFile);
        faculties.addAll(fFromFile);

        List<Course> cFromFile = new ArrayList<>();
        FileHandler.loadCourses(cFromFile);
        courses.addAll(cFromFile);

        List<Classroom> rFromFile = new ArrayList<>();
        FileHandler.loadClassrooms(rFromFile);
        classrooms.addAll(rFromFile);

        FileHandler.loadStudents(students, courses);
        FileHandler.loadAttendance(students);
        FileHandler.loadGrades(students);

        System.out.println("[FileHandler] Data loaded from " + DATA_DIR);
    }


    static void initBackend() {
        DatabaseManager.initSchema();
        loadAllData(students, faculties, courses, classrooms);

        if (faculties.isEmpty()) {
            faculties.add(new Faculty(1, "Dr. Rajesh Kumar", "admin123", "CSE"));
            log("SYSTEM", "Default faculty seeded: ID=1");
        }
        if (courses.isEmpty()) {
            Course c1 = new Course("CS401", "Advanced Java", "Dr. Rajesh Kumar");
            c1.addSlot("MON 09:00-10:00"); c1.addSlot("WED 09:00-10:00");
            Course c2 = new Course("CS402", "Data Structures", "Dr. Rajesh Kumar");
            c2.addSlot("TUE 10:00-11:00"); c2.addSlot("THU 10:00-11:00");
            courses.add(c1); courses.add(c2);
            log("SYSTEM", "Default courses seeded: CS401, CS402");
        }
        if (classrooms.isEmpty()) {
            classrooms.add(new Classroom("LH-101", "Lecture Block A", 60));
            classrooms.add(new Classroom("LH-102", "Lecture Block A", 60));
            classrooms.add(new Classroom("LAB-201", "CS Lab Block",   30));
            log("SYSTEM", "Default classrooms seeded.");
        }
        if (libraryBooks.isEmpty()) {
            libraryBooks.add(new LibraryBook(libBookSeq++, "Introduction to Algorithms", "CLRS", "978-0262033848", 5));
            libraryBooks.add(new LibraryBook(libBookSeq++, "Clean Code", "Robert C. Martin", "978-0132350884", 3));
            libraryBooks.add(new LibraryBook(libBookSeq++, "The Pragmatic Programmer", "Hunt & Thomas", "978-0135957059", 3));
            log("SYSTEM", "Default library books seeded.");
        }
    }


    // ════════════════════════════════════════════════════════════════════════
    //  MAIN
    // ════════════════════════════════════════════════════════════════════════
    public static void main(String[] args) {

        Scanner sc = new Scanner(System.in);
        ConcurrencySimulator simulator = new ConcurrencySimulator(5);

        separator("SMART CAMPUS DIGITAL TWIN");
        log("SYSTEM", "Application started");

        initBackend();

        if (students.isEmpty()) {
            System.out.println("Register initial students (enter 0 to skip):");
            registerStudents(sc, students, courses);
        }

        int roleChoice;
        do {
            separator("LOGIN AS");
            System.out.println("1. Admin");
            System.out.println("2. Faculty");
            System.out.println("3. Student");
            System.out.println("4. Exit");
            System.out.print("Choice: ");
            roleChoice = readInt(sc);

            switch (roleChoice) {
                case 1: adminMenu(sc, faculties, students, courses, classrooms); break;
                case 2: facultyMenu(sc, faculties, students, courses, classrooms, simulator); break;
                case 3: studentMenu(sc, students, courses); break;
                case 4:
                    System.out.println("Waiting for any running class sessions to finish...");
                    simulator.awaitAll();
                    System.out.println("Saving all data...");
                    saveAllData(students, faculties, courses, classrooms);
                    log("SYSTEM", "Application exited");
                    System.out.println("Goodbye!");
                    break;
                default: System.out.println("Enter 1, 2, 3 or 4.");
            }
        } while (roleChoice != 4);

        sc.close();
    }
}