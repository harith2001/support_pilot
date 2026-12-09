package com.supportpilot.agent.tool;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.io.IOException;
import org.springframework.ai.tool.annotation.ToolParam;

@JsonDeserialize(using = KnowledgeQuery.Deserializer.class)
public record KnowledgeQuery(
    @ToolParam(description = "The question about a policy, a fee, or a limit.", required = true) String query) {

  static final class Deserializer extends JsonDeserializer<KnowledgeQuery> {
    @Override
    public KnowledgeQuery deserialize(JsonParser parser, DeserializationContext context) throws IOException {
      if (parser.currentToken() == JsonToken.VALUE_STRING) {
        return new KnowledgeQuery(parser.getValueAsString());
      }
      JsonNode node = parser.readValueAsTree();
      if (node.isTextual()) {
        return new KnowledgeQuery(node.asText());
      }
      return new KnowledgeQuery(node.path("query").asText(""));
    }
  }
}
