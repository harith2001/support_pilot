package com.supportpilot.eval;

public interface AgentClient {

  Transcript run(EvalCase evalCase, int runIndex);
}
