package cn.linkdeck.adb;

import java.util.ArrayDeque;
import java.util.function.Consumer;

/**
 * Bounded FIFO for remote keys. Rapid presses queue and execute in order
 * instead of being dropped while a send is in flight. Pure Java so the
 * host test runner can exercise it; MainActivity owns the drainer thread.
 */
public final class KeyQueue {
  public static final int CAPACITY = 12;

  public static final class Job {
    public final int code;
    /** 224/223 when the sender wants wake/sleep verified, else 0. */
    public final int powerVerify;
    /** Called with an optional note (null when plain success). */
    public final Consumer<String> sent;
    public final Consumer<String> failed;

    public Job(int code, int powerVerify, Consumer<String> sent, Consumer<String> failed) {
      this(code,powerVerify,sent,failed,null);
    }
    final Object owner;
    final long created = System.nanoTime();
    public Job(int code, int powerVerify, Consumer<String> sent, Consumer<String> failed,Object owner) {
      this.owner = owner;
      this.code = code;
      this.powerVerify = powerVerify;
      this.sent = sent;
      this.failed = failed;
    }
  }

  public synchronized void discardPending() {
    Job job;
    while ((job=queue.poll())!=null) if(job.failed!=null) job.failed.accept("连接已变化，已取消按键");
  }

  private final ArrayDeque<Job> queue = new ArrayDeque<>();
  private boolean draining;

  /**
   * Enqueue a job. Beyond capacity prefer discarding old direction keys (most
   * recent intent wins when mashing) and its failure callback fires.
   * Returns true when the caller must start the drainer.
   */
  public synchronized boolean offer(Job job) {
    while (queue.size() >= CAPACITY) {
      Job dropped = null;
      for (Job old : queue) {
        if (old.code>=19 && old.code<=22) { dropped=old; break; }
      }
      if(dropped!=null) queue.remove(dropped);
      else dropped=queue.poll();
      if (dropped != null && dropped.failed != null) {
        dropped.failed.accept("按键太多，前面一个还没发出去就被跳过了");
      }
    }
    queue.offer(job);
    if (draining) return false;
    draining = true;
    return true;
  }

  /** Next job, or null when empty (drainer may stop). */
  public synchronized Job poll() {
    Job job = queue.poll();
    if (job == null) draining = false;
    return job;
  }

  public synchronized boolean busy() {
    return draining;
  }

  public synchronized int size() {
    return queue.size();
  }
}
