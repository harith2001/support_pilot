package com.supportpilot.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ResetSeedNotMappedTest extends AbstractPostgresTest {

  @Autowired
  private RequestMappingHandlerMapping mapping;

  @Autowired
  private MockMvc mockMvc;

  @Test
  void resetSeedPostIsNotMapped() {
    boolean mapped = false;
    for (RequestMappingInfo info : mapping.getHandlerMethods().keySet()) {
      if (info.getPathPatternsCondition() == null) {
        continue;
      }
      boolean path = info.getPathPatternsCondition().getPatternValues()
          .contains("/api/v1/dev/reset-seed");
      boolean post = info.getMethodsCondition().getMethods().isEmpty()
          || info.getMethodsCondition().getMethods().contains(RequestMethod.POST);
      if (path && post) {
        mapped = true;
      }
    }
    assertFalse(mapped);
  }

  @Test
  void postWithTestKeyReturns404() throws Exception {
    mockMvc.perform(post("/api/v1/dev/reset-seed").header("X-API-Key", "test-core-key"))
        .andExpect(status().isNotFound());
  }
}
