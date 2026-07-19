package com.rideshare_backend.security;

import java.io.IOException;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import com.rideshare_backend.entity.User;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * JwtAuthFilter - Intercepts every request and validates JWT tokens.
 *
 * Flow:
 * 1. Extract Bearer token from Authorization header
 * 2. Validate token signature and expiration
 * 3. Rebuild the principal from the token claims (userId + role) — no DB hit
 * 4. Set authentication in SecurityContext so @PreAuthorize works
 *
 * For tokens issued before the userId claim existed, falls back to loading the
 * user from the DB by email (keeps already-issued tokens working until expiry).
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

  private static final Logger logger = LoggerFactory.getLogger(JwtAuthFilter.class);

  @Autowired
  private JwtUtils jwtUtils;

  @Autowired
  private UserDetailsService userDetailsService;

  @Override
  protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
      @NonNull FilterChain filterChain)
      throws ServletException, IOException {
    try {
      // step 1: parse "Bearer <token>" from Authorization header
      String jwt = parseJwt(request);

      if (jwt != null && jwtUtils.validateToken(jwt)) {
        String email = jwtUtils.extractUsername(jwt);
        Long userId = jwtUtils.extractUserId(jwt);

        if (userId != null) {
          // step 3: rebuild principal from claims — avoids a DB lookup per request
          String roleClaim = jwtUtils.extractRole(jwt);
          List<SimpleGrantedAuthority> authorities = roleClaim != null
              ? List.of(new SimpleGrantedAuthority(roleClaim))
              : List.of();
          User principal = User.builder()
              .id(userId)
              .email(email)
              .role(roleClaim != null ? User.Role.valueOf(roleClaim.substring(5)) : User.Role.RIDER)
              .enabled(true)
              .fullName("")
              .phone("")
              .password("")
              .build();

          setAuthentication(principal, authorities, request);
        } else {
          // legacy token: fall back to DB load
          UserDetails userDetails = userDetailsService.loadUserByUsername(email);
          if (jwtUtils.validateToken(jwt, userDetails)) {
            setAuthentication(userDetails, userDetails.getAuthorities(), request);
          }
        }
      }
    } catch (Exception e) {
      logger.error("Cannot set user authentication: {}", e.getMessage());
    }

    // continue the filter chain regardless (security rules applied first)
    filterChain.doFilter(request, response);
  }

  private void setAuthentication(Object principal, java.util.Collection<?> authorities,
      HttpServletRequest request) {
    UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
        principal, null, (java.util.Collection<? extends org.springframework.security.core.GrantedAuthority>) authorities);
    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
    SecurityContextHolder.getContext().setAuthentication(authentication);
  }

  // Extract JWT from "Authorization: Bearer <token" header

  private String parseJwt(HttpServletRequest request) {
    String headerAuth = request.getHeader("Authorization");
    if (StringUtils.hasText(headerAuth) && headerAuth.startsWith("Bearer ")) {
      return headerAuth.substring(7); // removes "Bearer " prefix
    }
    return null;
  }

}
