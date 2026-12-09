package com.supportpilot.mcp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.mcp.config.McpProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class McpTokenFilter extends OncePerRequestFilter {

  private final String token;
  private final ObjectMapper objectMapper;

  public McpTokenFilter(McpProperties properties, ObjectMapper objectMapper) {
    this.token = properties.token();
    this.objectMapper = objectMapper;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String presented = presentedToken(request);
    byte[] provided = sha256(presented == null ? "" : presented);
    byte[] expected = sha256(token == null ? "" : token);
    if (!MessageDigest.isEqual(provided, expected)) {
      writeUnauthorized(response);
      return;
    }
    filterChain.doFilter(request, response);
  }

  private static String presentedToken(HttpServletRequest request) {
    String authorization = request.getHeader("Authorization");
    if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
      return authorization.substring(7).trim();
    }
    String header = request.getHeader("X-MCP-Token");
    if (header == null) {
      return "";
    }
    return header.trim();
  }

  private void writeUnauthorized(HttpServletResponse response) throws IOException {
    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    objectMapper.writeValue(
        response.getWriter(), new ErrorBody("UNAUTHORIZED", "MCP token is missing or invalid."));
  }

  private static byte[] sha256(String value) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 is not available.", ex);
    }
  }

  private record ErrorBody(String error, String message) {}
}
