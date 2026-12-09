package com.supportpilot.agent.auth;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

  @Bean
  JwtDecoder jwtDecoder(JwtService jwtService) {
    return NimbusJwtDecoder.withSecretKey(jwtService.hmacKey()).macAlgorithm(MacAlgorithm.HS256).build();
  }

  @Bean
  @Order(1)
  SecurityFilterChain chatChain(
      HttpSecurity http, JwtService jwtService, AgentAuthenticationEntryPoint entryPoint) throws Exception {
    http.securityMatcher("/api/chat", "/api/conversations/**", "/api/approvals/**", "/api/traces/**")
        .csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
        .exceptionHandling(handler -> handler.authenticationEntryPoint(entryPoint))
        .oauth2ResourceServer(oauth -> oauth
            .authenticationEntryPoint(entryPoint)
            .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter(jwtService))));
    return http.build();
  }

  @Bean
  @Order(2)
  SecurityFilterChain openChain(HttpSecurity http) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
    return http.build();
  }

  private static Converter<Jwt, JwtAuthenticationToken> jwtAuthenticationConverter(JwtService jwtService) {
    return jwt -> new JwtAuthenticationToken(jwt, List.of(), jwtService.customerId(jwt));
  }
}
