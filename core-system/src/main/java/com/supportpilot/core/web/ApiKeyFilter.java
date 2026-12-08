package com.supportpilot.core.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class ApiKeyFilter extends OncePerRequestFilter implements Ordered {

  private final String apiKey;
  private final ObjectMapper objectMapper;

  public ApiKeyFilter(Environment environment, ObjectMapper objectMapper) {
    this.apiKey = environment.getProperty("core.api-key", "");
    this.objectMapper = objectMapper;
  }

  @Override
  public int getOrder() {
    return Ordered.HIGHEST_PRECEDENCE + 1;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String uri = request.getRequestURI();
    return uri == null || !uri.startsWith("/api/");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String header = request.getHeader("X-API-Key");
    byte[] provided = Digests.sha256(header == null ? "" : header);
    byte[] expected = Digests.sha256(apiKey);
    if (!MessageDigest.isEqual(provided, expected)) {
      writeUnauthorized(request, response);
      return;
    }
    filterChain.doFilter(request, response);
  }

  private void writeUnauthorized(HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    Object trace = request.getAttribute("traceId");
    String traceId = trace == null ? "" : trace.toString();
    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    objectMapper.writeValue(
        response.getWriter(),
        new ApiError("UNAUTHORIZED", "API key is missing or invalid.", traceId));
  }
}
