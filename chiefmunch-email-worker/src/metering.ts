import type { UsageMeter } from "./usage-meter";

/**
 * Server-side metering for the AI proxy endpoints.
 *
 * The app enforces the same tiers on-device, but that is a UX affordance —
 * anything checked only on the client can be bypassed by calling these URLs
 * directly. This module is the actual cost control.
 *
 * Every proxy request must identify itself with `X-ChiefMunch-User` (the
 * RevenueCat app user ID, or a random install ID when purchases aren't
 * configured). A request claiming `X-ChiefMunch-Tier: plus` is verified
 * against RevenueCat before it gets the Plus budget; a free claim needs no
 * verification because lying downward gains nothing.
 *
 * Free-tier requests are bounded three ways, so that minting fresh install
 * IDs doesn't reset anything that matters:
 *   1. per user per day
 *   2. per network (hashed IP, IPv6 collapsed to its /64) per day
 *   3. a global daily ceiling across all free users — the real cost cap
 * Plus requests are bounded per user only.
 */

export type Tier = "free" | "plus";

export interface MeterEnv {
  USAGE_METER: DurableObjectNamespace<UsageMeter>;
  REVENUECAT_SECRET_KEY?: string;
  FREE_DAILY_CALLS?: string;
  PLUS_DAILY_CALLS?: string;
  FREE_IP_DAILY_CALLS?: string;
  FREE_GLOBAL_DAILY_CALLS?: string;
  /** Optional secret for hashing IPs. Falls back to another secret if unset. */
  IP_HASH_SALT?: string;
  GEMINI_API_KEY?: string;
}

/** Undo information, used when the upstream AI call fails. */
export interface MeterTicket {
  day: string;
  refunds: Array<{ stub: DurableObjectStub<UsageMeter>; keys: string[] }>;
}

export type MeterOutcome =
  | { allowed: true; tier: Tier; ticket: MeterTicket }
  | { allowed: false; response: Response };

// Entitlement identifiers that mean Plus. "plus" is the original
// cross-platform one; "chiefmunch_pro" is what the RevenueCat dashboard's setup
// flow suggests. The apps accept the same pair (StoreManager.swift,
// BillingManager.kt) — change all three together.
const ENTITLEMENT_IDS = ["plus", "chiefmunch_pro"];
const SHARD_COUNT = 8;

// RevenueCat anonymous IDs look like "$RCAnonymousID:<32 hex>"; install IDs are UUIDs.
const USER_ID_PATTERN = /^[A-Za-z0-9_:\-$.@]{8,128}$/;

const PLUS_CACHE_TTL_MS = 10 * 60_000;
// Short, so a user whose purchase is still propagating is recognised quickly.
const NOT_PLUS_CACHE_TTL_MS = 60_000;
// If RevenueCat is unreachable, trust a cached answer up to this old.
const STALE_FALLBACK_MS = 24 * 60 * 60_000;
const REVENUECAT_TIMEOUT_MS = 4_000;

interface Limits {
  free: number;
  plus: number;
  freePerNetwork: number;
  freeGlobal: number;
}

function intVar(value: string | undefined, fallback: number): number {
  const n = Number.parseInt(value ?? "", 10);
  return Number.isFinite(n) && n >= 0 ? n : fallback;
}

/**
 * Defaults are counted in *proxy calls*, not user-visible scans. One photo
 * scan costs roughly 2–4 calls (identify, then estimate, plus the Cloudflare
 * → Gemini fallback), so these sit comfortably above the app's own 3/day free
 * and 30/day Plus scan limits. They're also sized for the app counting days
 * in local time while this counts in UTC.
 */
function limitsFrom(env: MeterEnv): Limits {
  return {
    free: intVar(env.FREE_DAILY_CALLS, 30),
    plus: intVar(env.PLUS_DAILY_CALLS, 200),
    freePerNetwork: intVar(env.FREE_IP_DAILY_CALLS, 150),
    freeGlobal: intVar(env.FREE_GLOBAL_DAILY_CALLS, 3000),
  };
}

function utcDay(): string {
  return new Date().toISOString().slice(0, 10);
}

function deny(
  status: number,
  body: Record<string, unknown>,
  cors: Record<string, string>,
): MeterOutcome {
  return {
    allowed: false,
    response: new Response(JSON.stringify(body), {
      status,
      headers: { ...cors, "Content-Type": "application/json" },
    }),
  };
}

function meterStub(env: MeterEnv, name: string): DurableObjectStub<UsageMeter> {
  return env.USAGE_METER.get(env.USAGE_METER.idFromName(name));
}

// ── Entitlement verification ────────────────────────────────────────────

/** Exported so the entitlement tests can drive it with a stubbed fetch. */
export async function fetchPlusFromRevenueCat(secretKey: string, userId: string): Promise<boolean> {
  const res = await fetch(
    `https://api.revenuecat.com/v1/subscribers/${encodeURIComponent(userId)}`,
    {
      headers: { Authorization: `Bearer ${secretKey}`, Accept: "application/json" },
      signal: AbortSignal.timeout(REVENUECAT_TIMEOUT_MS),
    },
  );
  if (!res.ok) throw new Error(`RevenueCat responded ${res.status}`);

  const body = (await res.json()) as {
    subscriber?: {
      entitlements?: Record<
        string,
        { expires_date?: string | null; grace_period_expires_date?: string | null }
      >;
    };
  };

  // The entitlements dictionary includes *expired* entitlements too, so
  // presence alone means nothing — the dates decide.
  const now = Date.now();
  return ENTITLEMENT_IDS.some((id) => {
    const ent = body.subscriber?.entitlements?.[id];
    if (!ent) return false;
    if (ent.expires_date === null) return true; // lifetime / non-expiring
    if (typeof ent.expires_date === "string" && Date.parse(ent.expires_date) > now) return true;
    if (
      typeof ent.grace_period_expires_date === "string" &&
      Date.parse(ent.grace_period_expires_date) > now
    ) {
      return true; // billing issue, but still inside the store's grace period
    }
    return false;
  });
}

async function isPlus(
  env: MeterEnv,
  userStub: DurableObjectStub<UsageMeter>,
  userId: string,
): Promise<boolean> {
  const cached = await userStub.getCached("entitlement:plus");
  if (cached) {
    const plus = cached.value === "1";
    if (cached.ageMs < (plus ? PLUS_CACHE_TTL_MS : NOT_PLUS_CACHE_TTL_MS)) return plus;
  }

  if (!env.REVENUECAT_SECRET_KEY) {
    // Fail closed. Honouring unverified Plus claims would let anyone skip
    // the global free-tier ceiling just by setting a header.
    console.error("REVENUECAT_SECRET_KEY is not set; Plus claims are being treated as free.");
    return false;
  }

  try {
    const plus = await fetchPlusFromRevenueCat(env.REVENUECAT_SECRET_KEY, userId);
    await userStub.putCached("entitlement:plus", plus ? "1" : "0");
    return plus;
  } catch (e) {
    console.error(`Entitlement check failed for Plus claim: ${(e as Error).message}`);
    // Don't throttle a paying user because a third party blipped: fall back
    // to a stale answer if we have a recent one.
    if (cached && cached.ageMs < STALE_FALLBACK_MS) return cached.value === "1";
    return false;
  }
}

// ── Network identity ───────────────────────────────────────────────────

/**
 * Collapse IPv6 to its /64: a single device or household is typically handed
 * a whole /64, so per-address limits would be trivial to rotate around.
 */
function networkOf(ip: string): string {
  if (!ip.includes(":")) return ip;
  if (ip.includes(".")) return ip.substring(ip.lastIndexOf(":") + 1); // v4-mapped
  const [head, tail = ""] = ip.split("::");
  const h = head ? head.split(":") : [];
  const t = tail ? tail.split(":") : [];
  const fill = ip.includes("::") ? new Array(Math.max(0, 8 - h.length - t.length)).fill("0") : [];
  return [...h, ...fill, ...t]
    .slice(0, 4)
    .map((g) => g.toLowerCase().replace(/^0+(?=.)/, ""))
    .join(":") + "::/64";
}

/**
 * Keyed, daily-rotating hash of the caller's network. Raw IPs are never
 * stored, and because the key changes every day the same network can't be
 * correlated across days.
 */
async function networkKey(
  request: Request,
  env: MeterEnv,
  day: string,
): Promise<{ key: string; shard: number }> {
  const ip = request.headers.get("CF-Connecting-IP") ?? "unknown";
  const secret = env.IP_HASH_SALT ?? env.GEMINI_API_KEY ?? "chiefmunch";
  const enc = new TextEncoder();
  const hmacKey = await crypto.subtle.importKey(
    "raw",
    enc.encode(`${secret}:${day}`),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const mac = new Uint8Array(await crypto.subtle.sign("HMAC", hmacKey, enc.encode(networkOf(ip))));
  const hex = Array.from(mac.slice(0, 12), (b) => b.toString(16).padStart(2, "0")).join("");
  return { key: hex, shard: mac[0] % SHARD_COUNT };
}

// ── Entry point ────────────────────────────────────────────────────────

/**
 * Decide whether this proxy request may proceed, consuming budget if so.
 * On `allowed`, hand the ticket to [refundLater] if the upstream call fails.
 */
export async function meterRequest(
  request: Request,
  env: MeterEnv,
  cors: Record<string, string>,
): Promise<MeterOutcome> {
  const userId = request.headers.get("X-ChiefMunch-User") ?? "";
  if (!USER_ID_PATTERN.test(userId)) {
    return deny(
      401,
      { code: "missing_identity", message: "Update ChiefMunch to the latest version." },
      cors,
    );
  }

  const limits = limitsFrom(env);
  const day = utcDay();
  const userStub = meterStub(env, `user:${userId}`);

  const claimsPlus = request.headers.get("X-ChiefMunch-Tier") === "plus";
  const tier: Tier = claimsPlus && (await isPlus(env, userStub, userId)) ? "plus" : "free";

  if (tier === "plus") {
    const r = await userStub.consume(day, [{ key: "calls", limit: limits.plus }]);
    if (!r.ok) return deny(402, { code: "quota_exceeded", tier, limit: limits.plus }, cors);
    return { allowed: true, tier, ticket: { day, refunds: [{ stub: userStub, keys: ["calls"] }] } };
  }

  const net = await networkKey(request, env, day);
  const shardStub = meterStub(env, `shard:${net.shard}`);
  const netCounter = `net:${net.key}`;
  const shardKeys = [netCounter, "global"];

  const [userResult, shardResult] = await Promise.all([
    userStub.consume(day, [{ key: "calls", limit: limits.free }]),
    shardStub.consume(day, [
      { key: netCounter, limit: limits.freePerNetwork },
      { key: "global", limit: Math.ceil(limits.freeGlobal / SHARD_COUNT) },
    ]),
  ]);

  if (userResult.ok && shardResult.ok) {
    return {
      allowed: true,
      tier,
      ticket: {
        day,
        refunds: [
          { stub: userStub, keys: ["calls"] },
          { stub: shardStub, keys: shardKeys },
        ],
      },
    };
  }

  // The two halves live in different objects, so undo whichever one succeeded.
  await Promise.all([
    userResult.ok ? userStub.refund(day, ["calls"]) : Promise.resolve(),
    shardResult.ok ? shardStub.refund(day, shardKeys) : Promise.resolve(),
  ]);

  if (!userResult.ok) {
    return deny(402, { code: "quota_exceeded", tier, limit: limits.free }, cors);
  }
  if (!shardResult.ok && shardResult.key === "global") {
    return deny(402, { code: "free_capacity_reached", tier }, cors);
  }
  return deny(402, { code: "network_quota_exceeded", tier }, cors);
}

/**
 * Give budget back after an upstream failure that wasn't the caller's fault
 * (a 429 or 5xx from the provider). Runs after the response is sent.
 */
export function refundLater(ctx: ExecutionContext, ticket: MeterTicket): void {
  ctx.waitUntil(
    Promise.all(ticket.refunds.map((r) => r.stub.refund(ticket.day, r.keys))).catch((e) =>
      console.error(`Refund failed: ${(e as Error).message}`),
    ),
  );
}
