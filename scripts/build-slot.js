#!/usr/bin/env node
"use strict";

/**
 * Machine-wide build slots: at most DDIARY_BUILD_SLOTS (default 2) Gradle builds run at once across
 * every clone and worktree of this user, so parallel leads and developer runs queue instead of
 * exhausting memory (D216). A slot is a lock file holding the owner's pid; a file whose pid is gone or
 * that is older than MAX_AGE_MS is stale and taken over.
 *
 * CLI: node scripts/build-slot.js gradle [gradle args...]  runs this checkout's Gradle wrapper inside a slot
 *      (the developer runs `node scripts/build-slot.js gradle -q :diary:jvmTest ...`).
 */

const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const DEFAULT_SLOTS = 2;
const MAX_AGE_MS = 3 * 60 * 60 * 1000;
const POLL_MS = 5000;
const ROOT = path.resolve(__dirname, "..");

function slotCount(env = process.env) {
  const n = Number.parseInt(env.DDIARY_BUILD_SLOTS || "", 10);
  return Number.isInteger(n) && n > 0 ? n : DEFAULT_SLOTS;
}

function slotDir(env = process.env) {
  return env.DDIARY_BUILD_SLOT_DIR || path.join(os.tmpdir(), "ddiary-build-slots");
}

function pidAlive(pid) {
  try {
    process.kill(pid, 0);
    return true;
  } catch (err) {
    return err.code === "EPERM";
  }
}

function isStale(file, { now = Date.now(), alive = pidAlive } = {}) {
  let owner;
  try {
    owner = JSON.parse(fs.readFileSync(file, "utf8"));
  } catch (err) {
    if (err.code === "ENOENT") return false;
    // A half-written or corrupt file: judge it by age only.
    owner = null;
  }
  const started = owner && Number.isFinite(owner.started) ? owner.started : fs.statSync(file).mtimeMs;
  if (now - started > MAX_AGE_MS) return true;
  return Boolean(owner && Number.isInteger(owner.pid)) && !alive(owner.pid);
}

/** Tries every slot once; returns the taken slot file or null. */
function tryAcquire({ dir, slots, pid = process.pid, now = Date.now(), alive = pidAlive }) {
  fs.mkdirSync(dir, { recursive: true });
  for (let i = 0; i < slots; i += 1) {
    const file = path.join(dir, `slot-${i}.lock`);
    if (fs.existsSync(file) && isStale(file, { now, alive })) {
      fs.rmSync(file, { force: true });
    }
    try {
      fs.writeFileSync(file, JSON.stringify({ pid, started: now }), { flag: "wx" });
      return file;
    } catch (err) {
      if (err.code !== "EEXIST") throw err;
    }
  }
  return null;
}

function sleep(ms) {
  Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);
}

/** Blocks until a slot is free and returns a release function. */
function acquire({ env = process.env, log = (msg) => process.stderr.write(`${msg}\n`), wait = sleep } = {}) {
  const dir = slotDir(env);
  const slots = slotCount(env);
  let file = tryAcquire({ dir, slots });
  if (!file) log(`==> Waiting for a free build slot (${slots} at once, ${dir}) ...`);
  while (!file) {
    wait(POLL_MS);
    file = tryAcquire({ dir, slots });
  }
  let released = false;
  const release = () => {
    if (released) return;
    released = true;
    fs.rmSync(file, { force: true });
  };
  process.once("exit", release);
  return release;
}

/** Runs spawnSync inside a slot; CI runs alone on its runner and skips the slot. */
function runInSlot(cmd, args, options = {}, { env = process.env, spawn = spawnSync, acquireFn = acquire } = {}) {
  const isCi = Boolean(env.CI && env.CI !== "0" && env.CI !== "false");
  const release = isCi ? () => {} : acquireFn({ env });
  try {
    return spawn(cmd, args, options);
  } finally {
    release();
  }
}

function main(argv = process.argv.slice(2)) {
  if (argv[0] !== "gradle") {
    console.error("Usage: node scripts/build-slot.js gradle [gradle args...]");
    process.exit(2);
  }
  const isWin = process.platform === "win32";
  const cmd = path.join(ROOT, isWin ? "gradlew.bat" : "gradlew");
  const res = runInSlot(cmd, argv.slice(1), { cwd: ROOT, stdio: "inherit", shell: isWin });
  if (res.error) {
    console.error(`Failed to start "${cmd}": ${res.error.message}`);
    process.exit(1);
  }
  process.exit(res.status === null ? 1 : res.status);
}

module.exports = { slotCount, slotDir, isStale, tryAcquire, acquire, runInSlot, MAX_AGE_MS };

if (require.main === module) {
  main();
}
