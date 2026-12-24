import { test } from "node:test";
import assert from "node:assert/strict";
import { isoDate, monthToDate, parseDate, queryKeys, shouldRetryQuery, wholeMonth } from "../query-core.ts";

test("retries a network or server failure once and never a client error", () => {
  assert.equal(shouldRetryQuery(0, new TypeError("Failed to fetch")), true);
  assert.equal(shouldRetryQuery(0, { status: 503 }), true);
  assert.equal(shouldRetryQuery(1, { status: 503 }), false);
  assert.equal(shouldRetryQuery(0, { status: 404 }), false);
  assert.equal(shouldRetryQuery(0, { status: 429 }), false);
  assert.equal(shouldRetryQuery(0, null), true);
});

test("query keys separate parameters so caches never mix", () => {
  assert.notDeepEqual(queryKeys.analytics.overview("2026-10-01", "2026-10-16"), queryKeys.analytics.overview("2026-09-01", "2026-09-30"));
  assert.deepEqual(queryKeys.receipts.list(0, 50), ["receipts", "list", 0, 50]);
  assert.equal(queryKeys.transactions.list({ size: 1 })[0], queryKeys.transactions.all()[0]);
});

test("dates use the viewer's calendar day, not UTC", () => {
  const lateNight = new Date(2026, 9, 16, 23, 50);
  assert.equal(isoDate(lateNight), "2026-10-16");
  assert.equal(isoDate(new Date(2026, 0, 1, 0, 5)), "2026-01-01");
  assert.deepEqual(monthToDate(lateNight), { from: "2026-10-01", to: "2026-10-16" });
});

function inTimeZone(tz, run) {
  const saved = process.env.TZ;
  process.env.TZ = tz;
  try {
    run();
  } finally {
    if (saved === undefined) delete process.env.TZ;
    else process.env.TZ = saved;
  }
}

for (const tz of ["Asia/Kolkata", "UTC", "America/Los_Angeles"]) {
  test(`month ranges and date-only strings keep their calendar day in ${tz}`, () => {
    inTimeZone(tz, () => {
      const now = new Date(2026, 11, 24, 1, 30);
      assert.deepEqual(monthToDate(now), { from: "2026-12-01", to: "2026-12-24" });
      assert.deepEqual(wholeMonth(2026, 10), { from: "2026-11-01", to: "2026-11-30" });

      const day = parseDate("2026-12-01");
      assert.deepEqual([day.getFullYear(), day.getMonth(), day.getDate()], [2026, 11, 1]);
      assert.equal(isoDate(day), "2026-12-01");
      assert.equal(parseDate("2026-12-01T10:00:00Z").getTime(), Date.UTC(2026, 11, 1, 10));
    });
  });
}

test("ranges cross the year and never skip a short month", () => {
  assert.deepEqual(wholeMonth(2027, -1), { from: "2026-12-01", to: "2026-12-31" });
  assert.deepEqual(wholeMonth(2028, 1), { from: "2028-02-01", to: "2028-02-29" });
  // five months before 31 July is February, not March
  assert.deepEqual(monthToDate(new Date(2026, 6, 31), 5), { from: "2026-02-01", to: "2026-07-31" });
});
