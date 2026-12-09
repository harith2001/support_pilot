package com.supportpilot.agent.chat;

import java.io.IOException;
import java.io.UncheckedIOException;

public final class ToolCallEvents {

  @FunctionalInterface
  public interface Sink {
    void emit(String name) throws IOException;
  }

  private static final ThreadLocal<Sink> SINK = new ThreadLocal<>();

  private ToolCallEvents() {}

  public static void set(Sink sink) {
    SINK.set(sink);
  }

  public static void clear() {
    SINK.remove();
  }

  public static void running(String name) {
    Sink sink = SINK.get();
    if (sink == null || name == null || name.isBlank()) {
      return;
    }
    try {
      sink.emit(name);
    } catch (IOException ex) {
      throw new UncheckedIOException(ex);
    }
  }
}
