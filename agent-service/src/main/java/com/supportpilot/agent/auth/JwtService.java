package com.supportpilot.agent.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.supportpilot.agent.config.AgentProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

  private final Clock clock;
  private final byte[] hmacKey;

  public JwtService(Clock clock, AgentProperties properties) {
    this.clock = clock;
    this.hmacKey = sha256(properties.jwtSecret());
  }

  public String issue(String customerId) {
    Instant issuedAt = clock.instant();
    Instant expiresAt = issuedAt.plus(2, ChronoUnit.HOURS);
    try {
      JWSSigner signer = new MACSigner(hmacKey);
      JWTClaimsSet claims = new JWTClaimsSet.Builder()
          .subject(customerId)
          .claim("customerId", customerId)
          .claim("demo", Boolean.TRUE)
          .issueTime(Date.from(issuedAt))
          .expirationTime(Date.from(expiresAt))
          .build();
      SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
      jwt.sign(signer);
      return jwt.serialize();
    } catch (JOSEException ex) {
      throw new IllegalStateException("The token could not be issued.", ex);
    }
  }

  public String customerId(Jwt jwt) {
    String claim = jwt.getClaimAsString("customerId");
    return claim == null ? jwt.getSubject() : claim;
  }

  public SecretKey hmacKey() {
    return new SecretKeySpec(hmacKey, "HmacSHA256");
  }

  static byte[] sha256(String secret) {
    try {
      String value = secret == null ? "" : secret;
      return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 is not available.", ex);
    }
  }
}
