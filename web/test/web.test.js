const test = require("node:test");
const assert = require("node:assert/strict");

process.env.HUB_ADMIN_SECRET = "test-secret-key-for-unit-tests-123456";

const {
  ALLOWED_COMMANDS,
  issueHubToken,
  verifyHubToken,
  evaluateSubscription,
  timingSafeEqualStr,
} = require("../lib/security");

test("ALLOWED_COMMANDS contains all 7 Play-safe remote commands and excludes audio/wipe", () => {
  const expected = [
    "RING_ALARM",
    "STOP_ALARM",
    "LOCATE_NOW",
    "START_LOST_MODE",
    "STOP_LOST_MODE",
    "SHOW_MESSAGE",
    "LOCK_NOW",
  ];
  for (const cmd of expected) {
    assert.equal(ALLOWED_COMMANDS.has(cmd), true, `missing ${cmd}`);
  }
  assert.equal(ALLOWED_COMMANDS.has("RECORD_AUDIO"), false);
  assert.equal(ALLOWED_COMMANDS.has("FACTORY_RESET"), false);
});

test("issueHubToken and verifyHubToken validate signature and reject tampering", () => {
  const token = issueHubToken("Eder.Godoi@gmail.com");
  const decoded = verifyHubToken(token);
  assert.ok(decoded);
  assert.equal(decoded.email, "eder.godoi@gmail.com");

  const tampered = `${token.slice(0, -2)}xx`;
  assert.equal(verifyHubToken(tampered), null);
});

test("evaluateSubscription handles trial, active paid, and expired states consistently", () => {
  const now = 1_750_000_000_000;
  const dayMs = 24 * 60 * 60 * 1000;

  const trial = evaluateSubscription(
    { subscriptionStatus: "trial", trialEndsAt: now + 5 * dayMs, paidUntil: 0 },
    now,
  );
  assert.equal(trial.hasActiveProtection, true);
  assert.equal(trial.isTrial, true);
  assert.equal(trial.daysRemaining, 5);

  const paid = evaluateSubscription(
    { subscriptionStatus: "active", trialEndsAt: now - 10 * dayMs, paidUntil: now + 365 * dayMs },
    now,
  );
  assert.equal(paid.hasActiveProtection, true);
  assert.equal(paid.isPaidActive, true);
  assert.equal(paid.daysRemaining, 365);

  const expired = evaluateSubscription(
    { subscriptionStatus: "active", trialEndsAt: now - 400 * dayMs, paidUntil: now - 1000 },
    now,
  );
  assert.equal(expired.hasActiveProtection, false);
  assert.equal(expired.isExpired, true);
  assert.equal(expired.daysRemaining, 0);
});

test("timingSafeEqualStr compares strings accurately", () => {
  assert.equal(timingSafeEqualStr("abc123", "abc123"), true);
  assert.equal(timingSafeEqualStr("abc123", "abc124"), false);
  assert.equal(timingSafeEqualStr("abc", "abcd"), false);
});
