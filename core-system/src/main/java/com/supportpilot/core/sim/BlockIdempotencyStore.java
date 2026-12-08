package com.supportpilot.core.sim;

import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class BlockIdempotencyStore {

  private final ConcurrentHashMap<String, byte[]> hashes = new ConcurrentHashMap<>();

  public byte[] get(String key) {
    return hashes.get(key);
  }

  public void put(String key, byte[] hash) {
    hashes.put(key, hash);
  }

  public void remove(String key) {
    synchronized (this) {
      hashes.remove(key);
    }
  }

  public synchronized void clear() {
    hashes.clear();
  }
}
