package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.SignedJWT;
import com.supportpilot.agent.auth.DemoLoginController;
import com.supportpilot.agent.auth.DemoLoginRequest;
import io.swagger.v3.oas.annotations.Operation;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class DemoLoginTest extends AbstractAgentPostgresTest {

  @Test
  void seededCustomersReceiveDemoTokens() throws Exception {
    for (String customerId : new String[] {"C-1001", "C-1002", "C-1003", "C-1004", "C-1005"}) {
      MvcResult result = mockMvc.perform(post("/api/auth/demo-login")
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"customerId\":\"" + customerId + "\"}"))
          .andExpect(status().isOk())
          .andReturn();
      var body = objectMapper.readTree(result.getResponse().getContentAsString());
      assertEquals("Bearer", body.get("tokenType").asText());
      assertTrue(body.get("demo").asBoolean());
      SignedJWT jwt = SignedJWT.parse(body.get("token").asText());
      assertEquals(JWSAlgorithm.HS256, jwt.getHeader().getAlgorithm());
      byte[] hmacKey = MessageDigest.getInstance("SHA-256")
          .digest("test-jwt-secret-value-32b".getBytes(StandardCharsets.UTF_8));
      assertTrue(jwt.verify(new MACVerifier(hmacKey)));
      assertEquals(customerId, jwt.getJWTClaimsSet().getClaim("customerId"));
      assertEquals(customerId, jwt.getJWTClaimsSet().getSubject());
      long delta = jwt.getJWTClaimsSet().getExpirationTime().getTime()
          - jwt.getJWTClaimsSet().getIssueTime().getTime();
      assertEquals(7_200_000L, delta);
    }
  }

  @Test
  void unknownCustomerReturnsNotFound() throws Exception {
    MvcResult result = mockMvc.perform(post("/api/auth/demo-login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"customerId\":\"C-9999\"}"))
        .andExpect(status().isNotFound())
        .andReturn();
    var body = objectMapper.readTree(result.getResponse().getContentAsString());
    assertEquals("NOT_FOUND", body.get("error").asText());
    assertEquals("Customer not found.", body.get("message").asText());
    assertEquals(result.getResponse().getHeader("X-Trace-Id"), body.get("traceId").asText());
    assertTrue(body.get("traceId").asText() != null && !body.get("traceId").asText().isBlank());
  }

  @Test
  void blankCustomerIdIsInvalid() throws Exception {
    MvcResult result = mockMvc.perform(post("/api/auth/demo-login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"customerId\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andReturn();
    var body = objectMapper.readTree(result.getResponse().getContentAsString());
    assertEquals("VALIDATION_ERROR", body.get("error").asText());
    assertEquals("The request is invalid.", body.get("message").asText());
    assertEquals(result.getResponse().getHeader("X-Trace-Id"), body.get("traceId").asText());
  }

  @Test
  void operationDescribesTheDemo() throws Exception {
    Operation operation = DemoLoginController.class
        .getDeclaredMethod("login", DemoLoginRequest.class)
        .getAnnotation(Operation.class);
    assertTrue(operation.description().contains("This login is a demo."));
  }
}
