package com.supportpilot.core.web;

public record ApiError(String error, String message, String traceId) {}
