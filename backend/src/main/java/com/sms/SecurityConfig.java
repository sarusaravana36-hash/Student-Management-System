package com.sms;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
  @Value("${app.jwt-secret}") String secret;

  SecretKeySpec key() {
    return new SecretKeySpec(secret.getBytes(), "HmacSHA256");
  }

  @Bean PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean JwtEncoder jwtEncoder() {
    return new NimbusJwtEncoder(new ImmutableSecret<>(key()));
  }

  @Bean JwtDecoder jwtDecoder() {
    return NimbusJwtDecoder.withSecretKey(key()).macAlgorithm(MacAlgorithm.HS256).build();
  }

  @Bean SecurityFilterChain chain(HttpSecurity http) throws Exception {
    return http.csrf(c -> c.disable())
      .authorizeHttpRequests(a -> a
        .requestMatchers("/api/login", "/error").permitAll()
        .requestMatchers("/api/admin/**").hasAuthority("SCOPE_ADMIN")
        .requestMatchers("/api/staff/**").hasAuthority("SCOPE_STAFF")
        .requestMatchers("/api/student/**").hasAuthority("SCOPE_STUDENT")
        .anyRequest().authenticated())
      .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))
      .build();
  }
}