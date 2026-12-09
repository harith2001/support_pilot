package com.supportpilot.agent.rag;

public record KbHit(String content, String docId, String section, String title, double score) {}
