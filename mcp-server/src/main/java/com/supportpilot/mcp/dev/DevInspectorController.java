package com.supportpilot.mcp.dev;

import com.supportpilot.mcp.identity.InspectorCustomer;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("dev")
public class DevInspectorController {

  @GetMapping("/dev/inspector")
  public Map<String, String> probe() {
    String customerId = InspectorCustomer.get();
    if (customerId == null) {
      customerId = "";
    }
    return Map.of("customerId", customerId);
  }
}
