package com.sms;

import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

interface Users extends JpaRepository<User, Long> {
  Optional<User> findByEmail(String email);
}

interface Courses extends JpaRepository<Course, Long> {
  List<Course> findByStaffEmail(String email);
}

interface Enrollments extends JpaRepository<Enrollment, Long> {
  List<Enrollment> findByCourse(Course course);
  List<Enrollment> findByStudentEmail(String email);
}

interface Attendances extends JpaRepository<Attendance, Long> {
  Optional<Attendance> findByEnrollmentAndDate(Enrollment e, LocalDate date);
  List<Attendance> findByEnrollment(Enrollment e);
}

interface Scores extends JpaRepository<Score, Long> {
  Optional<Score> findByEnrollmentAndExam(Enrollment e, String exam);
  List<Score> findByEnrollment(Enrollment e);
}