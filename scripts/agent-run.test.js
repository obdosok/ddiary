"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");
const { EventEmitter } = require("node:events");

const {
  EXIT,
  DEFAULT_LADDER,
  DEFAULT_LADDERS,
  parseArgs,
  buildCliArgs,
  CLAUDE_DENY,
  watchdogDecision,
  parseEvents,
  classifyAttempt,
  runWithLadder,
  killTree,
  checkIntegrity,
  startProblem,
  ownRemoteRefs,
  formatMetricsRow,
  startAttempt,
  usageLimitHit,
} = require("./agent-run");

const REQUIRED = ["--clone", "/dev/clone", "--cli", "cli", "--prompt-file", "p.md", "--title", "T1"];
const IDENTITY = { "--user-name": "Owner", "--user-email": "owner@example.com" };
const withIdentity = (extra = []) => [...REQUIRED, ...Object.entries(IDENTITY).flat(), ...extra];

function event(type, part, sessionID = "ses_1") {
  return JSON.stringify({ type, sessionID, part });
}

describe("parseArgs", () => {
  it("starts on the first rung of the default ladder", () => {
    const options = parseArgs(withIdentity(), {});
    assert.deepEqual(options.ladder, DEFAULT_LADDER);
    assert.equal(options.firstChangeMs, 6 * 60 * 1000);
    assert.equal(options.idleMs, 10 * 60 * 1000);
  });

  it("starts the ladder at the given model and falls back to env for the identity", () => {
    const options = parseArgs([...REQUIRED, "--model", DEFAULT_LADDER[1]], {
      AGENT_USER_NAME: "Owner",
      AGENT_USER_EMAIL: "owner@example.com",
    });
    assert.deepEqual(options.ladder, DEFAULT_LADDER.slice(1));
    assert.equal(options.userName, "Owner");
  });

  it("rejects missing options and a metrics file inside the repository or the clone", () => {
    assert.throws(() => parseArgs(REQUIRED, {}), /userName, userEmail/);
    assert.throws(() => parseArgs(withIdentity(["--metrics-file", path.join(__dirname, "m.md")]), {}), /outside/);
    assert.throws(() => parseArgs(withIdentity(["--metrics-file", "/dev/clone/m.md"]), {}), /outside/);
    assert.doesNotThrow(() => parseArgs(withIdentity(["--metrics-file", path.join(__dirname, "..", "..", "m.md")]), {}));
  });
});

describe("buildCliArgs", () => {
  it("runs standalone with auto approvals, JSON events, and the session only when resuming", () => {
    assert.deepEqual(buildCliArgs({ title: "T", model: "m", session: null, prompt: "do it" }), [
      "run", "--standalone", "--auto", "--format", "json", "--title", "T", "-m", "m", "do it",
    ]);
    assert.deepEqual(buildCliArgs({ title: "T", model: "m", session: "ses_9", prompt: "p" }).slice(-3), ["-s", "ses_9", "p"]);
    assert.deepEqual(buildCliArgs({ title: "T", model: "m", agent: "plan", prompt: "p" }).slice(-3), ["--agent", "plan", "p"]);
  });
});

describe("watchdogDecision", () => {
  const limits = { firstChangeMs: 6, idleMs: 10 };
  it("stalls when nothing changed within the first-change window", () => {
    assert.equal(watchdogDecision({ startedAt: 0, lastProgressAt: null, now: 5, ...limits }), "ok");
    assert.equal(watchdogDecision({ startedAt: 0, lastProgressAt: null, now: 6, ...limits }), "stall");
  });
  it("stalls when progress stopped for the idle window", () => {
    assert.equal(watchdogDecision({ startedAt: 0, lastProgressAt: 5, now: 14, ...limits }), "ok");
    assert.equal(watchdogDecision({ startedAt: 0, lastProgressAt: 5, now: 15, ...limits }), "stall");
  });
});

describe("parseEvents and classifyAttempt", () => {
  const output = [
    "warning: not json",
    event("text", { messageID: "m1", text: "working" }),
    event("step_finish", { tokens: { input: 100, output: 10, reasoning: 5, cache: { read: 1000 } }, cost: 0.5 }),
    event("text", { messageID: "m2", text: "Hand-off:" }),
    event("text", { messageID: "m2", text: "- commit abc" }),
    event("step_finish", { tokens: { input: 50, output: 5, reasoning: 0, cache: { read: 0 } }, cost: 0.25 }),
  ].join("\n");

  it("takes the last message as the hand-off and sums usage", () => {
    const parsed = parseEvents(output);
    assert.equal(parsed.sessionId, "ses_1");
    assert.equal(parsed.handoff, "Hand-off:\n- commit abc");
    assert.deepEqual(parsed.tokens, { input: 150, output: 15, reasoning: 5, cacheRead: 1000 });
    assert.equal(parsed.cost, 0.75);
  });

  it("classifies the attempt", () => {
    assert.equal(classifyAttempt({ exitCode: 0, output, stalled: false, timedOut: false }), "done");
    assert.equal(classifyAttempt({ exitCode: 1, output: "Error: Free usage limit reached", stalled: false }), "usage-limit");
    const errorEvent = JSON.stringify({ type: "error", error: { message: "Free usage limit reached" } });
    assert.equal(classifyAttempt({ exitCode: 1, output: errorEvent, stalled: false }), "usage-limit");
    const noBalance = JSON.stringify({ type: "error", error: { message: "402 Insufficient Balance" } });
    assert.equal(classifyAttempt({ exitCode: 1, output: noBalance, stalled: false }), "usage-limit");
    const quoted = JSON.stringify({ type: "tool_use", part: { state: { output: 'const USAGE_LIMIT = /free usage limit reached/i;' } } });
    assert.equal(classifyAttempt({ exitCode: 0, output: `${quoted}\n${output}`, stalled: false }), "done");
    assert.equal(classifyAttempt({ exitCode: 1, output: quoted, stalled: false }), "failed");
    assert.equal(classifyAttempt({ exitCode: null, output: "", stalled: true }), "stall");
    assert.equal(classifyAttempt({ exitCode: null, output, stalled: false, timedOut: true }), "timeout");
    assert.equal(classifyAttempt({ exitCode: 0, output: "", stalled: false }), "failed");
  });
});

describe("runWithLadder", () => {
  function scripted(outcomes) {
    const calls = [];
    return {
      calls,
      runAttempt: async (args) => {
        calls.push(args);
        return { outcome: outcomes.shift() };
      },
    };
  }

  it("climbs the ladder on a usage limit and keeps the session", async () => {
    const fake = scripted(["usage-limit", "done"]);
    const result = await runWithLadder({ ladder: ["a", "b", "c"], session: "ses_1", runAttempt: fake.runAttempt });
    assert.equal(result.exit, EXIT.handoff);
    assert.deepEqual(fake.calls, [{ model: "a", session: "ses_1" }, { model: "b", session: "ses_1" }]);
  });

  it("reruns a stall once as a fresh session on the same model, then reports stalled twice", async () => {
    const fake = scripted(["stall", "stall"]);
    const result = await runWithLadder({ ladder: ["a", "b"], session: "ses_1", runAttempt: fake.runAttempt });
    assert.equal(result.exit, EXIT.stalled);
    assert.deepEqual(fake.calls, [{ model: "a", session: "ses_1" }, { model: "a", session: null }]);
  });

  it("reports an exhausted ladder, a failed run and a timeout", async () => {
    assert.equal((await runWithLadder({ ladder: ["a"], runAttempt: scripted(["usage-limit"]).runAttempt })).exit, EXIT.ladder);
    assert.equal((await runWithLadder({ ladder: ["a"], runAttempt: scripted(["failed"]).runAttempt })).exit, EXIT.failed);
    assert.equal((await runWithLadder({ ladder: ["a"], runAttempt: scripted(["timeout"]).runAttempt })).exit, EXIT.timeout);
  });
});

describe("killTree", () => {
  it("uses taskkill on the whole tree on Windows and the process group elsewhere", () => {
    const runs = [];
    killTree(42, { platform: "win32", run: (cmd, args) => runs.push([cmd, ...args]) });
    assert.deepEqual(runs, [["taskkill", "/T", "/F", "/PID", "42"]]);
    const kills = [];
    killTree(42, { platform: "linux", kill: (pid, signal) => kills.push([pid, signal]) });
    assert.deepEqual(kills, [[-42, "SIGKILL"]]);
  });
});

describe("checkIntegrity", () => {
  const expected = { userName: "Owner", userEmail: "owner@example.com" };
  const clean = {
    bare: "false",
    userName: "Owner",
    userEmail: "owner@example.com",
    branch: "feature/x",
    remoteRefs: "refs/remotes/origin/main abc",
    authors: ["Owner <owner@example.com>"],
  };

  it("passes a clean clone", () => {
    assert.deepEqual(checkIntegrity(clean, clean, expected), []);
  });

  it("reports a bare clone, a changed identity, a switched branch, a push, and foreign commits", () => {
    const after = {
      bare: "true",
      userName: "Test",
      userEmail: "test@example.com",
      branch: "main",
      remoteRefs: "refs/remotes/origin/main abc\nrefs/remotes/origin/feature/x def",
      authors: ["Test <test@example.com>"],
    };
    const problems = checkIntegrity(clean, after, expected);
    assert.equal(problems.length, 5);
    assert.match(problems.join("\n"), /core.bare[\s\S]*Test <test@example.com>[\s\S]*branch changed[\s\S]*remote-tracking[\s\S]*other authors/);
  });

  it("reports a detached HEAD after the run even when it was detached before", () => {
    const detached = { ...clean, branch: "" };
    assert.deepEqual(checkIntegrity(detached, detached, expected), ["HEAD is detached: the run's commits are on no branch"]);
  });
});

describe("startProblem", () => {
  it("refuses a clone with a detached HEAD and accepts one on a branch", () => {
    assert.match(startProblem({ branch: "" }), /detached HEAD/);
    assert.equal(startProblem({ branch: "feature/x" }), null);
  });
});

describe("ownRemoteRefs", () => {
  const refs = [
    "refs/remotes/origin/HEAD aaa",
    "refs/remotes/origin/main bbb",
    "refs/remotes/origin/feature/x ccc",
    "refs/remotes/origin/other/feature/x ddd",
    "refs/remotes/fork/feature/x eee",
  ].join("\n");

  it("keeps only the run branch's ref on every remote", () => {
    assert.equal(ownRemoteRefs(refs, "feature/x"), "refs/remotes/origin/feature/x ccc\nrefs/remotes/fork/feature/x eee");
  });

  it("ignores a lead's push of another branch from the same clone", () => {
    const leadPushed = `${refs}\nrefs/remotes/origin/feature/y fff`;
    assert.equal(ownRemoteRefs(leadPushed, "feature/x"), ownRemoteRefs(refs, "feature/x"));
  });

  it("sees a push of the run branch", () => {
    assert.notEqual(ownRemoteRefs(`${refs}\nrefs/remotes/up/feature/x ggg`, "feature/x"), ownRemoteRefs(refs, "feature/x"));
  });

  it("returns an empty string for no refs or a detached HEAD", () => {
    assert.equal(ownRemoteRefs(null, "feature/x"), "");
    assert.equal(ownRemoteRefs(refs, ""), "");
  });
});

describe("formatMetricsRow", () => {
  it("writes one table row with models, minutes, tokens and cost", () => {
    const usage = (input, cost) => ({ tokens: { input, output: 0, reasoning: 0, cacheRead: 2_000_000 }, cost });
    const row = formatMetricsRow({
      date: "2026-12-14",
      title: "T02.39",
      attempts: [{ model: "a", usage: usage(1_000_000, 0) }, { model: "b", usage: usage(500_000, 0.0123) }],
      minutes: 12.34,
      exitName: "handoff",
    });
    assert.equal(row, "| 2026-12-14 | T02.39 | a → b | - | 12.3 | 1.5M | $0.0123 | - | agent-run: handoff, 2 attempt(s), cache read 4.0M |");
  });
});

describe("startAttempt", () => {
  function fakeChild() {
    const child = new EventEmitter();
    child.pid = 4242;
    child.stdout = new EventEmitter();
    child.stderr = new EventEmitter();
    return child;
  }
  const options = { cli: "cli", clone: "/dev/clone", title: "T", timeoutMs: 10_000, firstChangeMs: 30, idleMs: 30 };

  it("resolves with the hand-off when the run exits", async () => {
    const child = fakeChild();
    const pending = startAttempt({ options, model: "m", prompt: "p", git: () => "same", spawnFn: () => child, pollMs: 5 });
    child.stdout.emit("data", `${event("text", { messageID: "m1", text: "done" })}\n`);
    child.emit("close", 0);
    const attempt = await pending;
    assert.equal(attempt.outcome, "done");
    assert.equal(attempt.usage.handoff, "done");
  });

  it("kills its own child and reports a stall when the clone never changes", async () => {
    const child = fakeChild();
    const killed = [];
    const attempt = await startAttempt({
      options,
      model: "m",
      prompt: "p",
      git: () => "same",
      spawnFn: () => child,
      killFn: (pid) => {
        killed.push(pid);
        setImmediate(() => child.emit("close", null));
      },
      pollMs: 5,
    });
    assert.equal(attempt.outcome, "stall");
    assert.deepEqual(killed, [4242]);
  });

  it("counts a working-tree change as progress", async () => {
    const child = fakeChild();
    let tree = 0;
    const pending = startAttempt({ options, model: "m", prompt: "p", git: () => String(tree), spawnFn: () => child, pollMs: 5 });
    const ticker = setInterval(() => {
      tree += 1;
    }, 5);
    await new Promise((resolve) => setTimeout(resolve, 80));
    clearInterval(ticker);
    child.stdout.emit("data", `${event("text", { messageID: "m1", text: "ok" })}\n`);
    child.emit("close", 0);
    assert.equal((await pending).outcome, "done");
  });
});

describe("claude runner", () => {
  const sample = [
    JSON.stringify({ type: "system", subtype: "init", session_id: "cl_1" }),
    "warning: not json",
    JSON.stringify({ type: "assistant", session_id: "cl_1", message: { content: [] } }),
    JSON.stringify({
      type: "result",
      subtype: "success",
      is_error: false,
      session_id: "cl_2",
      result: "Hand-off: commit abc",
      total_cost_usd: 0.42,
      usage: { input_tokens: 100, output_tokens: 20, cache_read_input_tokens: 5000, output_tokens_details: { thinking_tokens: 7 } },
    }),
  ].join("\n");

  it("defaults the runner to opencode and picks the ladder per runner", () => {
    assert.equal(parseArgs(withIdentity(), {}).runner, "opencode");
    assert.deepEqual(parseArgs(withIdentity(), {}).ladder, DEFAULT_LADDERS.opencode);
    const options = parseArgs(withIdentity(["--runner", "claude"]), {});
    assert.equal(options.runner, "claude");
    assert.deepEqual(options.ladder, ["claude-haiku-5-5", "claude-sonnet-5-5"]);
    assert.deepEqual(parseArgs(withIdentity(["--runner", "claude", "--model", "claude-sonnet-5-5"]), {}).ladder, ["claude-sonnet-5-5"]);
    assert.throws(() => parseArgs(withIdentity(["--runner", "x"]), {}), /unknown runner/);
  });

  it("builds fresh and resumed args without the prompt", () => {
    const base = [
      "-p", "--model", "m", "--permission-mode", "acceptEdits", "--allowedTools", "Bash Read Edit Write Glob Grep",
      "--settings", JSON.stringify({ includeCoAuthoredBy: false, permissions: { deny: CLAUDE_DENY } }),
      "--output-format", "stream-json", "--verbose",
    ];
    assert.deepEqual(buildCliArgs({ title: "T", model: "m", session: null, prompt: "do it", runner: "claude" }), [...base, "--no-session-persistence"]);
    assert.deepEqual(buildCliArgs({ title: "T", model: "m", session: "cl_9", prompt: "do it", runner: "claude" }), [...base, "--resume", "cl_9"]);
  });

  it("denies what opencode.json denies", () => {
    for (const rule of ["Bash(*git push*)", "Bash(gh:*)", "Bash(rtk gh:*)", "Bash(*curl *)", "Bash(*git switch*)", "Bash(*--no-verify*)",
      "Read(**/local.properties)", "Edit(.githooks/**)", "Edit(.github/**)", "Edit(config/detekt/**)", "Edit(opencode.json)"]) {
      assert.ok(CLAUDE_DENY.includes(rule), rule);
    }
  });

  it("parses the result line", () => {
    const parsed = parseEvents(sample, "claude");
    assert.equal(parsed.sessionId, "cl_2");
    assert.equal(parsed.handoff, "Hand-off: commit abc");
    assert.equal(parsed.cost, 0.42);
    assert.deepEqual(parsed.tokens, { input: 100, output: 20, reasoning: 7, cacheRead: 5000 });
    assert.equal(parseEvents("", "claude").handoff, "");
  });

  it("detects limit messages but not a healthy hand-off that mentions one", () => {
    const failed = JSON.stringify({ type: "result", is_error: true, result: "Claude AI usage limit reached|1760000000" });
    assert.equal(classifyAttempt({ exitCode: 1, output: failed, stalled: false, runner: "claude" }), "usage-limit");
    assert.equal(classifyAttempt({ exitCode: 1, output: "You are out of extra usage", stalled: false, runner: "claude" }), "usage-limit");
    assert.equal(usageLimitHit("API Error: Rate limit exceeded", "claude"), true);
    const healthy = JSON.stringify({ type: "result", is_error: false, result: "I added the usage limit check", usage: {} });
    assert.equal(classifyAttempt({ exitCode: 0, output: healthy, stalled: false, runner: "claude" }), "done");
    assert.equal(classifyAttempt({ exitCode: 1, output: healthy, stalled: false, runner: "claude" }), "failed");
    const quoted = JSON.stringify({ type: "user", message: { content: "rate limit" } });
    assert.equal(usageLimitHit(quoted, "claude"), false);
    assert.equal(usageLimitHit("Rate limit exceeded", "opencode"), false);
  });

  it("writes the prompt to stdin and parses the result", async () => {
    const child = new EventEmitter();
    child.pid = 1;
    child.stdout = new EventEmitter();
    child.stderr = new EventEmitter();
    const written = [];
    child.stdin = Object.assign(new EventEmitter(), { end: (text) => written.push(text) });
    const spawned = [];
    const options = { cli: "claude", runner: "claude", clone: "/dev/clone", title: "T", timeoutMs: 10_000, firstChangeMs: 30, idleMs: 30 };
    const pending = startAttempt({
      options, model: "m", prompt: "the prompt", git: () => "same", pollMs: 5,
      spawnFn: (cli, args, opts) => {
        spawned.push({ args, stdio: opts.stdio });
        return child;
      },
    });
    child.stdout.emit("data", `${sample}\n`);
    child.emit("close", 0);
    const attempt = await pending;
    assert.deepEqual(written, ["the prompt"]);
    assert.equal(spawned[0].stdio[0], "pipe");
    assert.ok(!spawned[0].args.includes("the prompt"));
    assert.equal(attempt.outcome, "done");
    assert.equal(attempt.usage.handoff, "Hand-off: commit abc");
  });
});
