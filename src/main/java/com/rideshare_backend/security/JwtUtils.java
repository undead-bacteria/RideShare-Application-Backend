package com.rideshare_backend.security;

import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import jakarta.annotation.PostConstruct;

/**
 * JwtUtils - Handles JWT token generation, parsing, and validation.
 *
 * Tokens contain: email (subject), role (claim), issued-at, expiration.
 * Default expiration: 24 hours (configurable in application.properties).
 **/

@Component
public class JwtUtils {

  private static final Logger logger = LoggerFactory.getLogger(JwtUtils.class);

  // HS256 needs at least 256 bits (32 bytes) of key material
  private static final int MIN_SECRET_BYTES = 32;

  @Value("${app.jwt.secret}")
  private String jwtSecret;

  @Value("${app.jwt.expiration-ms}")
  private int jwtExpirationMs;

  private Key signingKey;

  /**
   * Validate the configured secret at startup so a misconfigured JWT_SECRET
   * fails fast with a clear message instead of 500-ing on the first login.
   */
  @PostConstruct
  public void init() {
    if (jwtSecret == null || jwtSecret.isBlank()) {
      throw new IllegalStateException(
          "JWT secret is not configured. Set the JWT_SECRET environment variable to a "
              + "Base64-encoded 256-bit (32-byte) value, e.g. `openssl rand -base64 32`.");
    }
    try {
      byte[] keyBytes = Decoders.BASE64.decode(jwtSecret);
      if (keyBytes.length < MIN_SECRET_BYTES) {
        throw new IllegalStateException("JWT secret must decode to at least 32 bytes (256 bits).");
      }
      this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(
          "JWT secret is not valid Base64. Generate one with `openssl rand -base64 32`.", e);
    }
  }

  /**
   * Generate JWT token for authenticated user.
   * Embeds role as a custom claim for authorization checks.
   **/

  public String generateToken(UserDetails userDetails) {
    Map<String, Object> claims = new HashMap<>();
    // store the role in the token to avoid DB lookups on every request
    claims.put("role", userDetails.getAuthorities().iterator().next().getAuthority());
    // embed the numeric id so the filter can rebuild the principal without a DB hit
    if (userDetails instanceof com.rideshare_backend.entity.User user) {
      claims.put("userId", user.getId());
    }
    return buildToken(claims, userDetails.getUsername());
  }

  private String buildToken(Map<String, Object> extraClaims, String subject) {
    return Jwts.builder()
        .setClaims(extraClaims)
        .setSubject(subject)
        .setIssuedAt(new Date())
        .setExpiration(new Date(System.currentTimeMillis() + jwtExpirationMs))
        .signWith(signingKey, SignatureAlgorithm.HS256)
        .compact();
  }

  // Extract email (subject) from token
  public String extractUsername(String token) {
    return extractClaim(token, Claims::getSubject);
  }

  // Extract the embedded role claim (e.g. "ROLE_DRIVER")
  public String extractRole(String token) {
    return extractClaim(token, claims -> claims.get("role", String.class));
  }

  // Extract the embedded user id (null for tokens issued before this claim existed)
  public Long extractUserId(String token) {
    Number n = extractClaim(token, claims -> claims.get("userId", Number.class));
    return n == null ? null : n.longValue();
  }

  // Validate token against UserDetails and check expiration
  public boolean validateToken(String token, UserDetails userDetails) {
    final String username = extractUsername(token);
    return username.equals(userDetails.getUsername()) && !isTokenExpired(token);
  }

  // Validate token structure and signature (without UserDetails)
  public boolean validateToken(String token) {
    try {
      Jwts.parserBuilder().setSigningKey(signingKey).build().parseClaimsJws(token);
      return true;
    } catch (JwtException | IllegalArgumentException e) {
      // invalid signature, expired, malformed, or empty — treat as not authenticated
      logger.debug("Rejected JWT token: {}", e.getMessage());
      return false;
    }
  }

  private boolean isTokenExpired(String token) {
    return extractExpiration(token).before(new Date());
  }

  public Date extractExpiration(String token) {
    return extractClaim(token, Claims::getExpiration);
  }

  public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
    final Claims claims = extractAllClaims(token);
    return claimsResolver.apply(claims);
  }

  public Claims extractAllClaims(String token) {
    return Jwts.parserBuilder()
        .setSigningKey(signingKey)
        .build()
        .parseClaimsJws(token)
        .getBody();
  }
}
