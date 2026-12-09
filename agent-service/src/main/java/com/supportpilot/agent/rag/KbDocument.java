package com.supportpilot.agent.rag;

public record KbDocument(
    String docId, String title, String version, String effectiveDate, String sourceFile, String body) {}
