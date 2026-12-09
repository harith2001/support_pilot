package com.supportpilot.agent.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.openai.api.common.OpenAiApiConstants;

class OpenAiApiFactoryTest {

  @Test
  void blankBaseUrlUsesDefaultOpenAiHost() throws Exception {
    OpenAiApi api = ChatModelConfig.openAiApi("sk-test", "");
    assertEquals(OpenAiApiConstants.DEFAULT_BASE_URL, baseUrl(api));
  }

  @Test
  void customBaseUrlIsExactString() throws Exception {
    OpenAiApi lmStudio = ChatModelConfig.openAiApi("sk-test", "http://127.0.0.1:1234");
    assertEquals("http://127.0.0.1:1234", baseUrl(lmStudio));
    OpenAiApi withV1 = ChatModelConfig.openAiApi("sk-test", "http://127.0.0.1:1234/v1");
    assertEquals("http://127.0.0.1:1234/v1", baseUrl(withV1));
  }

  @Test
  void whitespaceBaseUrlUsesDefaultOpenAiHost() throws Exception {
    OpenAiApi api = ChatModelConfig.openAiApi("sk-test", "  ");
    assertEquals(OpenAiApiConstants.DEFAULT_BASE_URL, baseUrl(api));
  }

  private static String baseUrl(OpenAiApi api) throws Exception {
    Method method = OpenAiApi.class.getDeclaredMethod("getBaseUrl");
    method.setAccessible(true);
    return (String) method.invoke(api);
  }
}
