// What the What-if form may send. Type-only imports keep it loadable by the node test runner.
import type { ScenarioRequest } from "./types";

/** Only a savings change can be negative; an empty or zero amount has nothing to simulate. */
export function canSimulate(s: Pick<ScenarioRequest, "type" | "amount">): boolean {
  if (!Number.isFinite(s.amount) || s.amount === 0) return false;
  return s.amount > 0 || s.type === "SAVINGS_ADJUSTMENT";
}

// The sign of the amount is the direction. An amount cleared to 0 keeps it as -0,
// so "Decrease" stays selected while a new number is typed.
export const isDecrease = (amount: number): boolean => amount < 0 || Object.is(amount, -0);

export const withDirection = (amount: number, decrease: boolean): number =>
  decrease ? -Math.abs(amount) : Math.abs(amount);
