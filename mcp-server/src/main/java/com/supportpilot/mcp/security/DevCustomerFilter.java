package com.supportpilot.mcp.security;

import com.supportpilot.mcp.identity.InspectorCustomer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Profile("dev")
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class DevCustomerFilter extends OncePerRequestFilter {

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String customerId = request.getHeader("X-Customer-Id");
    if (customerId != null && !customerId.isBlank()) {
      InspectorCustomer.set(customerId.trim());
    }
    try {
      filterChain.doFilter(request, response);
    } finally {
      InspectorCustomer.clear();
    }
  }
}
