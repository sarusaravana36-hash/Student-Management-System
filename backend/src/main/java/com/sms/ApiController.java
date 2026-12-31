package com.sms;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api")
public class ApiController {
  record Login(String email, String password) {}
  record Session(String token, String role, String name) {}
  record Person(Long id, String name, String email, String password, String role, String rollNo, String department, String phone) {}
  record CourseDto(Long id, String code, String name, Long staffId) {}
  record Enrol(Long studentId, Long courseId) {}
  record Member(Long enrollmentId, String name) {}
  record Mark(Long enrollmentId, LocalDate date, boolean present) {}
  record Grade(Long enrollmentId, String exam, int score) {}
  record Bar(String label, long percentage) {}
  record Report(String course, long attendance, long classes, List<String> marks) {}

  private final Users users; private final Courses courses; private final Enrollments enrollments;
  private final Attendances attendance; private final Scores scores;
  private final PasswordEncoder passwords; private final JwtEncoder jwt;

  ApiController(Users u, Courses c, Enrollments e, Attendances a, Scores s, PasswordEncoder p, JwtEncoder j) {
    users = u; courses = c; enrollments = e; attendance = a; scores = s; passwords = p; jwt = j;
  }

  // Login and profile
  @PostMapping("/login") Session login(@RequestBody Login in) {
    User u = users.findByEmail(in.email())
      .filter(x -> passwords.matches(in.password(), x.passwordHash))
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    var claims = JwtClaimsSet.builder().subject(u.email).claim("scope", u.role)
      .expiresAt(Instant.now().plus(2, ChronoUnit.HOURS)).build();
    var header = JwsHeader.with(MacAlgorithm.HS256).build();
    String token = jwt.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    return new Session(token, u.role, u.name);
  }
  @GetMapping("/me") Person me(Authentication auth) { return person(current(auth)); }
  @PutMapping("/me") void updateMe(Authentication auth, @RequestBody Person in) {
    User u = current(auth); u.phone = in.phone(); users.save(u);
  }
  
  record PasswordChange(String currentPassword, String newPassword) {}

  @PutMapping("/me/password")
  void changePassword(Authentication auth, @RequestBody PasswordChange in) {
    User u = current(auth);
    check(in.currentPassword() != null && passwords.matches(in.currentPassword(), u.passwordHash));
    check(in.newPassword() != null && in.newPassword().length() >= 8);
    u.passwordHash = passwords.encode(in.newPassword());
    users.save(u);
  }

  // Admin
  @GetMapping("/admin/users") List<Person> allUsers() {
    return users.findAll().stream().map(this::person).toList();
  }
  @PostMapping("/admin/users") void addUser(@RequestBody Person in) {
    check(Set.of("STUDENT", "STAFF").contains(in.role()) && in.password() != null && in.password().length() >= 8);
    save(new User(in.name(), in.email(), passwords.encode(in.password()), in.role()), in);
  }
  @PutMapping("/admin/users/{id}") void editUser(@PathVariable Long id, @RequestBody Person in) {
    save(users.findById(id).orElseThrow(), in);
  }
  @DeleteMapping("/admin/users/{id}") void deleteUser(@PathVariable Long id) {
    check(!users.findById(id).orElseThrow().role.equals("ADMIN"));
    users.deleteById(id);
  }
  @PostMapping("/admin/courses") void addCourse(@RequestBody CourseDto in) {
    Course c = new Course(); c.code = in.code(); c.name = in.name();
    if (in.staffId() != null) c.staff = withRole(in.staffId(), "STAFF");
    courses.save(c);
  }
  @PutMapping("/admin/courses/{id}") void assign(@PathVariable Long id, @RequestBody CourseDto in) {
    Course c = courses.findById(id).orElseThrow();
    c.staff = withRole(in.staffId(), "STAFF"); courses.save(c);
  }
  @DeleteMapping("/admin/courses/{id}") void deleteCourse(@PathVariable Long id) { courses.deleteById(id); }
  @PostMapping("/admin/enrollments") void enrol(@RequestBody Enrol in) {
    Enrollment e = new Enrollment();
    e.student = withRole(in.studentId(), "STUDENT");
    e.course = courses.findById(in.courseId()).orElseThrow();
    enrollments.save(e);
  }
  @DeleteMapping("/admin/enrollments/{id}") void unenrol(@PathVariable Long id) { enrollments.deleteById(id); }
  @GetMapping("/admin/summary") List<Bar> monthly() {
    return bars(attendance.findAll(), a -> YearMonth.from(a.date).toString());
  }

  // Courses, attendance and marks
  @GetMapping("/courses") List<CourseDto> myCourses(Authentication auth) {
    User u = current(auth);
    var list = u.role.equals("ADMIN") ? courses.findAll() : courses.findByStaffEmail(u.email);
    return list.stream().map(c -> new CourseDto(c.id, c.code, c.name, c.staff == null ? null : c.staff.id)).toList();
  }
  @GetMapping("/courses/{id}/students") List<Member> members(@PathVariable Long id, Authentication auth) {
    return enrollments.findByCourse(owned(id, auth)).stream().map(e -> new Member(e.id, e.student.name)).toList();
  }
  @GetMapping("/courses/{id}/summary") List<Bar> courseSummary(@PathVariable Long id, Authentication auth) {
    var rows = enrollments.findByCourse(owned(id, auth)).stream()
      .flatMap(e -> attendance.findByEnrollment(e).stream()).toList();
    return bars(rows, a -> a.enrollment.student.name);
  }
  @PostMapping("/staff/attendance") void mark(@RequestBody Mark in, Authentication auth) {
    Enrollment e = enrollments.findById(in.enrollmentId()).orElseThrow();
    owned(e.course.id, auth);
    Attendance a = attendance.findByEnrollmentAndDate(e, in.date()).orElseGet(Attendance::new);
    a.enrollment = e; a.date = in.date(); a.present = in.present();
    attendance.save(a);
  }
  @PostMapping("/staff/marks") void grade(@RequestBody Grade in, Authentication auth) {
    check(in.score() >= 0 && in.score() <= 100);
    Enrollment e = enrollments.findById(in.enrollmentId()).orElseThrow();
    owned(e.course.id, auth);
    Score s = scores.findByEnrollmentAndExam(e, in.exam()).orElseGet(Score::new);
    s.enrollment = e; s.exam = in.exam(); s.score = in.score();
    scores.save(s);
  }
  @GetMapping("/student/report") List<Report> report(Authentication auth) {
    return enrollments.findByStudentEmail(auth.getName()).stream().map(e -> {
      var rows = attendance.findByEnrollment(e);
      long pct = rows.isEmpty() ? 0 : Math.round(100.0 * rows.stream().filter(a -> a.present).count() / rows.size());
      var marks = scores.findByEnrollment(e).stream().map(s -> s.exam + ": " + s.score).toList();
      return new Report(e.course.name, pct, rows.size(), marks);
    }).toList();
  }

  // Helpers
  @ExceptionHandler(DataIntegrityViolationException.class) @ResponseStatus(HttpStatus.CONFLICT)
  void duplicate() {}
  private void check(boolean ok) { if (!ok) throw new ResponseStatusException(HttpStatus.BAD_REQUEST); }
  private User current(Authentication a) { return users.findByEmail(a.getName()).orElseThrow(); }
  private User withRole(Long id, String role) {
    User u = users.findById(id).orElseThrow(); check(u.role.equals(role)); return u;
  }
  private Course owned(Long id, Authentication auth) {
    Course c = courses.findById(id).orElseThrow(); User u = current(auth);
    if (!u.role.equals("ADMIN") && (c.staff == null || !c.staff.id.equals(u.id)))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    return c;
  }
  private Person person(User u) {
    return new Person(u.id, u.name, u.email, null, u.role, u.rollNo, u.department, u.phone);
  }
  private void save(User u, Person in) {
    u.name = in.name(); u.email = in.email(); u.rollNo = in.rollNo();
    u.department = in.department(); u.phone = in.phone(); users.save(u);
  }
  private List<Bar> bars(List<Attendance> rows, Function<Attendance, String> by) {
    return rows.stream()
      .collect(Collectors.groupingBy(by, TreeMap::new, Collectors.averagingInt(a -> a.present ? 100 : 0)))
      .entrySet().stream().map(e -> new Bar(e.getKey(), Math.round(e.getValue()))).toList();
  }
}