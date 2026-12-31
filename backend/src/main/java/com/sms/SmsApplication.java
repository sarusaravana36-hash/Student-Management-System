package com.sms;

import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootApplication
public class SmsApplication {
  public static void main(String[] args) {
    SpringApplication.run(SmsApplication.class, args);
  }

  // First admin. Change this password before deploying.
  @Bean CommandLineRunner seed(Users users, PasswordEncoder enc) {
    return args -> {
      if (users.count() == 0)
        users.save(new User("Admin", "admin@sms.com", enc.encode("password123"), "ADMIN"));
    };
  }
}