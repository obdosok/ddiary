"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { slotCount, slotDir, isStale, tryAcquire, acquire, runInSlot, MAX_AGE_MS } = require("./build-slot");

function tempDir() {
  return fs.mkdtempSync(path.join(os.tmpdir(), "build-slot-test-"));
}

test("slotCount defaults to 2 and reads DDIARY_BUILD_SLOTS", () => {
  assert.equal(slotCount({}), 2);
  assert.equal(slotCount({ DDIARY_BUILD_SLOTS: "3" }), 3);
  assert.equal(slotCount({ DDIARY_BUILD_SLOTS: "0" }), 2);
  assert.equal(slotCount({ DDIARY_BUILD_SLOTS: "x" }), 2);
});

test("slotDir is machine-wide unless overridden", () => {
  assert.equal(slotDir({}), path.join(os.tmpdir(), "ddiary-build-slots"));
  assert.equal(slotDir({ DDIARY_BUILD_SLOT_DIR: "/x" }), "/x");
});

test("tryAcquire takes free slots and refuses when all are held by live owners", () => {
  const dir = tempDir();
  const alive = () => true;
  const a = tryAcquire({ dir, slots: 2, pid: 101, alive });
  const b = tryAcquire({ dir, slots: 2, pid: 102, alive });
  assert.notEqual(a, b);
  assert.equal(tryAcquire({ dir, slots: 2, pid: 103, alive }), null);
  fs.rmSync(a);
  assert.equal(tryAcquire({ dir, slots: 2, pid: 103, alive }), a);
});

test("a slot whose owner pid is gone is taken over", () => {
  const dir = tempDir();
  const held = tryAcquire({ dir, slots: 1, pid: 201, alive: () => true });
  assert.equal(tryAcquire({ dir, slots: 1, pid: 202, alive: () => true }), null);
  assert.equal(tryAcquire({ dir, slots: 1, pid: 202, alive: () => false }), held);
  assert.equal(JSON.parse(fs.readFileSync(held, "utf8")).pid, 202);
});

test("a slot older than the maximum age is stale even if its pid is alive", () => {
  const dir = tempDir();
  const file = path.join(dir, "slot-0.lock");
  fs.writeFileSync(file, JSON.stringify({ pid: 301, started: 0 }));
  assert.equal(isStale(file, { now: MAX_AGE_MS + 1, alive: () => true }), true);
  assert.equal(isStale(file, { now: MAX_AGE_MS - 1, alive: () => true }), false);
});

test("a missing slot file is not stale", () => {
  assert.equal(isStale(path.join(tempDir(), "none.lock")), false);
});

test("acquire waits until a slot frees up, then release removes the lock", () => {
  const dir = tempDir();
  const env = { DDIARY_BUILD_SLOT_DIR: dir, DDIARY_BUILD_SLOTS: "1" };
  const blocker = path.join(dir, "slot-0.lock");
  fs.writeFileSync(blocker, JSON.stringify({ pid: process.pid, started: Date.now() }));
  const logs = [];
  let waits = 0;
  const release = acquire({
    env,
    log: (m) => logs.push(m),
    wait: () => {
      waits += 1;
      fs.rmSync(blocker);
    },
  });
  assert.equal(waits, 1);
  assert.match(logs[0], /Waiting for a free build slot/);
  assert.equal(JSON.parse(fs.readFileSync(blocker, "utf8")).pid, process.pid);
  release();
  assert.equal(fs.existsSync(blocker), false);
});

test("runInSlot releases the slot even when the command throws", () => {
  let released = 0;
  const acquireFn = () => () => {
    released += 1;
  };
  assert.throws(() =>
    runInSlot("x", [], {}, {
      env: {},
      acquireFn,
      spawn: () => {
        throw new Error("boom");
      },
    }),
  );
  assert.equal(released, 1);
});

test("runInSlot skips the slot on CI", () => {
  let acquired = false;
  const res = runInSlot("x", ["a"], {}, {
    env: { CI: "true" },
    acquireFn: () => {
      acquired = true;
      return () => {};
    },
    spawn: (cmd, args) => ({ status: 0, cmd, args }),
  });
  assert.equal(acquired, false);
  assert.deepEqual(res.args, ["a"]);
});
