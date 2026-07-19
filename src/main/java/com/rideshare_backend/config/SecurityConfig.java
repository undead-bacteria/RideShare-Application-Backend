package com.rideshare_backend.config;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.rideshare_backend.repository.UserRepository;
import com.rideshare_backend.security.JwtAuthFilter;

/**
 * SecurityConfig - Central Spring Security configuration.
 *
 * Key decisions:
 * - Stateless sessions (JWT, no server-side session storage)
 * - BCrypt for password hashing (strength 10)
 * - Method-level security with @PreAuthorize
 * - Public endpoints: /auth/**, /ws/** (WebSocket)
 * - All other endpoints require valid JWT
 */

@Configuration
@EnableWebSecurity
@EnableMethodSecurity // enables @PreAuthorize on controller methods
public class SecurityConfig {

  private final JwtAuthFilter jwtAuthFilter;
  private final UserRepository userRepository;

  private final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SecurityConfig.class);

  @Value("${app.cors.allowed-origins:http://localhost:3000}")
  private String allowedOrigins;

  public SecurityConfig(JwtAuthFilter jwtAuthFilter, UserRepository userRepository) {
    this.jwtAuthFilter = jwtAuthFilter;
    this.userRepository = userRepository;
  }

  /**
   * Restricts CORS to the configured frontend origins (ALLOWED_ORIGINS).
   * Credentials are allowed so the JWT header flow works from the SPA.
   *
   * A wildcard ("*") together with allowCredentials would let any site make
   * authenticated requests, so when "*" is present we drop credentials.
   */
  @Bean
  public CorsConfigurationSource corsConfigurationSource() {
    List<String> origins = Arrays.asList(allowedOrigins.split(","));
    boolean wildcard = origins.contains("*");

    if (wildcard) {
      log.warn("CORS is configured with '*' — disabling allowCredentials to avoid an open credentialed CORS policy. "
          + "Set ALLOWED_ORIGINS to explicit frontend origins for production.");
    }

    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOriginPatterns(origins);
    config.setAllowedMethods(List.of("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(List.of("*"));
    config.setAllowCredentials(!wildcard);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/api/**", config);
    return source;
  }

  @Bean
  public SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationProvider authenticationProvider)
      throws Exception {
    http
        .cors(cors -> cors.configurationSource(corsConfigurationSource()))
        .csrf(csrf -> csrf.disable()) // Disabled: stateless JWT API doesn't need CSRF
        .authorizeHttpRequests(auth -> auth
            // Public endpoints - no token needed
            .requestMatchers("/api/auth/**").permitAll()
            .requestMatchers("/ws/**").permitAll() // WebSocket endpoint
            .requestMatchers("/api/admin/**").hasRole("ADMIN")
            // All other endpoints need a valid JWT
            .anyRequest().authenticated())
        // Stateless: no HttpSession, each request is self-contained
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authenticationProvider(authenticationProvider)
        // Add JWT filter BEFORE Spring's default username/password filter
        .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

    return http.build();
  }

  /**
   * Loads user from DB by email for authentication
   */
  @Bean
  public UserDetailsService userDetailsService() {
    return email -> userRepository.findByEmail(email)
        .orElseThrow(() -> new UsernameNotFoundException("user not found: " + email));
  }

  /**
   * DAO-based authentication with BCrypt password matching
   */
  @Bean
  public AuthenticationProvider authenticationProvider(UserDetailsService userDetailsService,
      PasswordEncoder passwordEncoder) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
    provider.setPasswordEncoder(passwordEncoder());
    return provider;
  }

  /**
   * BCrypt with cost factor 10 (good balance of security and performance)
   */
  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(10);
  }

  @Bean
  public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
    return config.getAuthenticationManager();
  }

}
