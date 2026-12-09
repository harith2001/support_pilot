package com.supportpilot.agent.chat;

import com.supportpilot.agent.rag.Citation;

public record ChatResult(String text, Citation citation) {}
