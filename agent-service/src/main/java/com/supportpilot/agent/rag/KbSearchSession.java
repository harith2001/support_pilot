package com.supportpilot.agent.rag;

import java.util.List;

public final class KbSearchSession {

  private record State(boolean ran, List<KbHit> hits) {}

  private static final ThreadLocal<State> CURRENT = new ThreadLocal<>();

  private KbSearchSession() {}

  public static void set(List<KbHit> hits) {
    List<KbHit> copy = hits == null ? List.of() : List.copyOf(hits);
    CURRENT.set(new State(true, copy));
  }

  public static boolean searchRan() {
    State state = CURRENT.get();
    return state != null && state.ran();
  }

  public static List<KbHit> get() {
    State state = CURRENT.get();
    return state == null ? List.of() : state.hits();
  }

  public static void clear() {
    CURRENT.remove();
  }
}
