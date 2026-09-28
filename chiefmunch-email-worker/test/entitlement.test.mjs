// Which RevenueCat answers count as Plus.
//
//   node --experimental-strip-types --test test/entitlement.test.mjs
//
// No Worker runtime needed: fetch is stubbed, so this runs anywhere Node does.

import { test } from "node:test";
import assert from "node:assert/strict";
import { fetchPlusFromRevenueCat } from "../src/metering.ts";

const HOUR = 3_600_000;
const iso = (offsetMs) => new Date(Date.now() + offsetMs).toISOString();

/** Answer the next RevenueCat call with this entitlements dictionary. */
function respondWith(entitlements, { status = 200 } = {}) {
  globalThis.fetch = async () =>
    new Response(JSON.stringify({ subscriber: { entitlements } }), {
      status,
      headers: { "Content-Type": "application/json" },
    });
}

const plus = () => fetchPlusFromRevenueCat("sk_test", "user-1");

test("an entitlement named plus still counts", async () => {
  respondWith({ plus: { expires_date: iso(HOUR) } });
  assert.equal(await plus(), true);
});

test("so does one named chiefmunch_pro", async () => {
  respondWith({ chiefmunch_pro: { expires_date: iso(HOUR) } });
  assert.equal(await plus(), true);
});

test("a lifetime entitlement never expires", async () => {
  respondWith({ chiefmunch_pro: { expires_date: null } });
  assert.equal(await plus(), true);
});

test("an expired entitlement does not count, whichever it is named", async () => {
  respondWith({ plus: { expires_date: iso(-HOUR) } });
  assert.equal(await plus(), false);
  respondWith({ chiefmunch_pro: { expires_date: iso(-HOUR) } });
  assert.equal(await plus(), false);
});

test("a lapsed payment still counts inside the store's grace period", async () => {
  respondWith({
    chiefmunch_pro: { expires_date: iso(-HOUR), grace_period_expires_date: iso(HOUR) },
  });
  assert.equal(await plus(), true);
});

test("an expired grace period does not", async () => {
  respondWith({
    plus: { expires_date: iso(-2 * HOUR), grace_period_expires_date: iso(-HOUR) },
  });
  assert.equal(await plus(), false);
});

test("one live entitlement is enough when the other has lapsed", async () => {
  respondWith({
    plus: { expires_date: iso(-HOUR) },
    chiefmunch_pro: { expires_date: iso(HOUR) },
  });
  assert.equal(await plus(), true);
});

test("an unrelated entitlement grants nothing", async () => {
  respondWith({ some_other_product: { expires_date: iso(HOUR) } });
  assert.equal(await plus(), false);
});

test("no entitlements at all is not Plus", async () => {
  respondWith({});
  assert.equal(await plus(), false);
});

test("a RevenueCat error is raised, not read as 'not Plus'", async () => {
  // The caller decides what to do with an outage; silently downgrading a
  // paying user would meter them as free.
  respondWith({ plus: { expires_date: null } }, { status: 500 });
  await assert.rejects(plus, /RevenueCat responded 500/);
});
