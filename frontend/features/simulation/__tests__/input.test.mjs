import { test } from "node:test";
import assert from "node:assert/strict";
import { canSimulate, isDecrease, withDirection } from "../input.ts";

test("only a savings change may be negative", () => {
  assert.equal(canSimulate({ type: "SAVINGS_ADJUSTMENT", amount: -5000 }), true);
  assert.equal(canSimulate({ type: "SAVINGS_ADJUSTMENT", amount: 5000 }), true);
  assert.equal(canSimulate({ type: "ONE_TIME_PURCHASE", amount: 5000 }), true);
  assert.equal(canSimulate({ type: "LOAN_EMI", amount: -5000 }), false);
});

test("an empty, zero or unreadable amount is not simulated", () => {
  for (const amount of [0, -0, NaN]) {
    assert.equal(canSimulate({ type: "SAVINGS_ADJUSTMENT", amount }), false);
    assert.equal(canSimulate({ type: "ONE_TIME_PURCHASE", amount }), false);
  }
});

test("the direction survives clearing and retyping the amount", () => {
  const cleared = withDirection(0, isDecrease(-10000));
  assert.equal(isDecrease(cleared), true);
  assert.equal(withDirection(250, isDecrease(cleared)), -250);
  assert.equal(isDecrease(withDirection(0, isDecrease(10000))), false);
  assert.equal(withDirection(-250, false), 250);
});
