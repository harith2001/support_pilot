package com.supportpilot.agent.web;

public record ApiError(String error, String message, String traceId) {}
