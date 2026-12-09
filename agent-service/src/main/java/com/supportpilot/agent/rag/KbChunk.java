package com.supportpilot.agent.rag;

import java.util.Map;

public record KbChunk(String content, Map<String, String> metadata) {}
