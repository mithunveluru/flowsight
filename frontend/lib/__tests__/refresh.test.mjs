import { test } from "node:test";
import assert from "node:assert/strict";
import { createRefresher } from "../refresh.ts";

const signedOut = { refreshToken: null, userId: undefined };

// A backend that spends each token once, storage shared by the tabs, and one lock for all of them.
function browser() {
  const world = { stored: { refreshToken: "t1", userId: "u1" }, valid: "t1", issued: 1, exchanges: [], discarded: [] };
  let queue = Promise.resolve();
  world.exchange = async (token) => {
    world.exchanges.push(token);
    await new Promise((r) => setTimeout(r, 5));
    if (token !== world.valid) return null;
    world.valid = `t${++world.issued}`;
    return { refreshToken: world.valid, userId: "u1" };
  };
  world.tab = (overrides = {}) => {
    const tab = { session: { ...world.stored } };
    tab.refresh = createRefresher({
      current: () => tab.session,
      reload: () => { tab.session = { ...world.stored }; },
      lock: (run) => (queue = queue.then(run, run)),
      exchange: (token) => world.exchange(token),
      save: (s) => { tab.session = s; world.stored = { ...s }; },
      discard: (s) => world.discarded.push(s.refreshToken),
      ...overrides,
    });
    return tab;
  };
  return world;
}

test("concurrent requests in one tab share a single exchange", async () => {
  const world = browser();
  const tab = world.tab();
  assert.deepEqual(await Promise.all([tab.refresh(), tab.refresh(), tab.refresh()]), [true, true, true]);
  assert.deepEqual(world.exchanges, ["t1"]);
  assert.equal(tab.session.refreshToken, "t2");
});

test("a second tab adopts the rotated token instead of spending the old one again", async () => {
  const world = browser();
  const [a, b] = [world.tab(), world.tab()];
  assert.deepEqual(await Promise.all([a.refresh(), b.refresh()]), [true, true]);
  assert.deepEqual(world.exchanges, ["t1"]);
  assert.equal(b.session.refreshToken, "t2");
});

test("a later expiry rotates again", async () => {
  const world = browser();
  const tab = world.tab();
  await tab.refresh();
  assert.equal(await tab.refresh(), true);
  assert.deepEqual(world.exchanges, ["t1", "t2"]);
});

test("signing out during a refresh stays signed out and revokes the late session", async () => {
  const world = browser();
  const tab = world.tab();
  const pending = tab.refresh();
  await new Promise((r) => setTimeout(r, 1));
  tab.session = signedOut;
  world.stored = signedOut;
  assert.equal(await pending, false);
  assert.equal(tab.session.refreshToken, null);
  assert.deepEqual(world.discarded, ["t2"]);
});

test("a sign-out in another tab ends the session without an exchange", async () => {
  const world = browser();
  const tab = world.tab();
  world.stored = signedOut;
  assert.equal(await tab.refresh(), false);
  assert.deepEqual(world.exchanges, []);
});

test("a request is never replayed as a different person", async () => {
  const world = browser();
  const tab = world.tab();
  world.stored = { refreshToken: "x1", userId: "u2" };
  await assert.rejects(tab.refresh(), /account changed/);
  assert.deepEqual(world.exchanges, []);
});

test("a rejected token ends the session; a busy server does not", async () => {
  const world = browser();
  const rejected = world.tab({ exchange: async () => null });
  assert.equal(await rejected.refresh(), false);

  const busy = world.tab({ exchange: async () => { throw new Error("503"); } });
  await assert.rejects(busy.refresh(), /503/);
  assert.equal(busy.session.refreshToken, "t1");
});
