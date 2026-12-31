package com.sms;

import jakarta.persistence.*;
import java.time.LocalDate;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity @Table(name = "users")
class User {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
  String name;
  @Column(unique = true) String email;
  String passwordHash, role, rollNo, department, phone;
  protected User() {}
  User(String name, String email, String hash, String role) {
    this.name = name; this.email = email; passwordHash = hash; this.role = role;
  }
}

@Entity
class Course {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
  @Column(unique = true) String code;
  String name;
  @ManyToOne @OnDelete(action = OnDeleteAction.SET_NULL) User staff;
}

@Entity @Table(uniqueConstraints = @UniqueConstraint(columnNames = {"student_id", "course_id"}))
class Enrollment {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
  @ManyToOne @JoinColumn(name = "student_id") @OnDelete(action = OnDeleteAction.CASCADE) User student;
  @ManyToOne @JoinColumn(name = "course_id") @OnDelete(action = OnDeleteAction.CASCADE) Course course;
}

@Entity @Table(uniqueConstraints = @UniqueConstraint(columnNames = {"enrollment_id", "date"}))
class Attendance {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
  @ManyToOne @JoinColumn(name = "enrollment_id") @OnDelete(action = OnDeleteAction.CASCADE) Enrollment enrollment;
  LocalDate date;
  boolean present;
}

@Entity @Table(uniqueConstraints = @UniqueConstraint(columnNames = {"enrollment_id", "exam"}))
class Score {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
  @ManyToOne @JoinColumn(name = "enrollment_id") @OnDelete(action = OnDeleteAction.CASCADE) Enrollment enrollment;
  String exam;
  int score;
}