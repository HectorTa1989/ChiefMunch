import { DurableObject } from "cloudflare:workers";

/** One counter to check-and-increment. */
export interface CounterRequest {
  key: string;
  limit: number;
}

export type ConsumeResult =
  | { ok: true }
  | { ok: false; key: string; limit: number };

const DAY_MS = 86_400_000;

/**
 * Strongly-consistent daily usage counters.
 *
 * Instances are addressed by name, never as one global object:
 *
 *  - `user:<appUserId>` — that user's daily call count, plus a short-lived
 *    cache of whether RevenueCat says they have the `plus` entitlement.
 *  - `shard:<n>` — a fixed set of shards chosen by hashed client IP. Each one
 *    holds the per-IP counters for IPs that hash to it, and 1/N of the global
 *    free-tier budget. Sharding keeps the global circuit breaker from turning
 *    into a single-object bottleneck.
 *
 * All counter mutation is synchronous SQL with no `await` in between, so a
 * whole consume() commits atomically: either every counter is incremented or
 * none is.
 *
 * Retention: rows are kept for today and yesterday only (yesterday so a
 * refund that lands just after midnight UTC still finds its row). An alarm
 * sweeps older rows daily, and wipes the object's storage entirely once
 * nothing is left, so an inactive user leaves nothing behind.
 */
// The meter never reads bindings, so it takes no Env of its own.
export class UsageMeter extends DurableObject<unknown> {
  private schemaReady = false;
  /** In-memory hint only; lost on eviction, in which case we re-check storage. */
  private sweepScheduled = false;

  constructor(ctx: DurableObjectState, env: unknown) {
    super(ctx, env);
    ctx.blockConcurrencyWhile(async () => {
      this.ensureSchema();
    });
  }

  // ── Schema ────────────────────────────────────────────────────────────

  /**
   * Idempotent. Also re-run after the alarm wipes storage, because the
   * in-memory instance can outlive a deleteAll().
   */
  private ensureSchema(): void {
    if (this.schemaReady) return;
    const sql = this.ctx.storage.sql;
    sql.exec(`
      CREATE TABLE IF NOT EXISTS _sql_schema_migrations (
        id INTEGER PRIMARY KEY,
        applied_at TEXT NOT NULL DEFAULT (datetime('now'))
      )
    `);
    const version = sql
      .exec<{ version: number }>(
        "SELECT COALESCE(MAX(id), 0) AS version FROM _sql_schema_migrations",
      )
      .one().version;
    if (version < 1) {
      sql.exec(`
        CREATE TABLE IF NOT EXISTS counters (
          day TEXT NOT NULL,
          key TEXT NOT NULL,
          n   INTEGER NOT NULL,
          PRIMARY KEY (day, key)
        );
        CREATE TABLE IF NOT EXISTS cache (
          key        TEXT PRIMARY KEY,
          value      TEXT NOT NULL,
          updated_at INTEGER NOT NULL
        );
        INSERT INTO _sql_schema_migrations (id) VALUES (1);
      `);
    }
    this.schemaReady = true;
  }

  // ── Counters ──────────────────────────────────────────────────────────

  /**
   * If every counter is under its limit for [day], increment all of them and
   * return ok. Otherwise change nothing and report the first one that's full.
   */
  async consume(day: string, counters: CounterRequest[]): Promise<ConsumeResult> {
    this.ensureSchema();
    const sql = this.ctx.storage.sql;

    for (const c of counters) {
      if (this.read(day, c.key) >= c.limit) {
        return { ok: false, key: c.key, limit: c.limit };
      }
    }
    for (const c of counters) {
      sql.exec(
        `INSERT INTO counters (day, key, n) VALUES (?, ?, 1)
         ON CONFLICT(day, key) DO UPDATE SET n = n + 1`,
        day,
        c.key,
      );
    }

    // Scheduling the sweep is the only async step, and it happens after the
    // counter writes have already been queued, so it can't split them.
    await this.scheduleSweepIfNeeded();
    return { ok: true };
  }

  /** Undo one increment per key, e.g. after the upstream AI call failed. */
  async refund(day: string, keys: string[]): Promise<void> {
    this.ensureSchema();
    for (const key of keys) {
      this.ctx.storage.sql.exec(
        "UPDATE counters SET n = MAX(n - 1, 0) WHERE day = ? AND key = ?",
        day,
        key,
      );
    }
  }

  private read(day: string, key: string): number {
    const rows = this.ctx.storage.sql
      .exec<{ n: number }>(
        "SELECT n FROM counters WHERE day = ? AND key = ?",
        day,
        key,
      )
      .toArray();
    return rows[0]?.n ?? 0;
  }

  // ── Small TTL cache (used for RevenueCat entitlement lookups) ─────────

  /** Returns the cached value and its age, or null if absent. */
  async getCached(key: string): Promise<{ value: string; ageMs: number } | null> {
    this.ensureSchema();
    const rows = this.ctx.storage.sql
      .exec<{ value: string; updated_at: number }>(
        "SELECT value, updated_at FROM cache WHERE key = ?",
        key,
      )
      .toArray();
    const row = rows[0];
    if (!row) return null;
    return { value: row.value, ageMs: Date.now() - row.updated_at };
  }

  async putCached(key: string, value: string): Promise<void> {
    this.ensureSchema();
    this.ctx.storage.sql.exec(
      `INSERT INTO cache (key, value, updated_at) VALUES (?, ?, ?)
       ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at`,
      key,
      value,
      Date.now(),
    );
    await this.scheduleSweepIfNeeded();
  }

  // ── Retention ─────────────────────────────────────────────────────────

  private async scheduleSweepIfNeeded(): Promise<void> {
    if (this.sweepScheduled) return;
    const existing = await this.ctx.storage.getAlarm();
    if (existing === null) {
      await this.ctx.storage.setAlarm(Date.now() + DAY_MS);
    }
    this.sweepScheduled = true;
  }

  async alarm(): Promise<void> {
    // The alarm that was pending has now fired.
    this.sweepScheduled = false;
    this.ensureSchema();
    const sql = this.ctx.storage.sql;
    const yesterday = new Date(Date.now() - DAY_MS).toISOString().slice(0, 10);

    sql.exec("DELETE FROM counters WHERE day < ?", yesterday);
    sql.exec("DELETE FROM cache WHERE updated_at < ?", Date.now() - 2 * DAY_MS);

    const remaining =
      sql.exec<{ c: number }>("SELECT COUNT(*) AS c FROM counters").one().c +
      sql.exec<{ c: number }>("SELECT COUNT(*) AS c FROM cache").one().c;

    if (remaining > 0) {
      await this.ctx.storage.setAlarm(Date.now() + DAY_MS);
      this.sweepScheduled = true;
    } else {
      // Nothing left: drop the object's storage completely. Mark the schema
      // stale *before* wiping, so any request after this recreates tables.
      this.schemaReady = false;
      await this.ctx.storage.deleteAll();
    }
  }
}
