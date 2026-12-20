#!/usr/bin/env node
"use strict";

/**
 * Runs the developer agent headless in its own clone (T02.39, D108, D109).
 * Watchdog: no progress (working tree / HEAD change or a new CLI event) within --first-change-min
 * of start, or for --idle-min later, kills only this run's process tree and reruns once as a
 * fresh session; a usage-limit error moves to the next rung of the model ladder ("Free usage limit
 * reached" / "Insufficient Balance" (HTTP 402) for OpenCode; usage, rate or extra-usage limit messages
 * for Claude Code).
 * Afterwards it checks the clone's integrity, prints the hand-off and appends a metrics row to
 * a file outside the repository.
 *
 * Usage:
 *   node scripts/agent-run.js --clone <dir> --cli <opencode-or-claude-cli> --prompt-file <file> --title <t>
 *     [--runner opencode|claude] [--model <rung>] [--ladder a,b,c] [--session <id>] [--base origin/main]
 *     [--user-name <n>] [--user-email <e>] [--metrics-file <file>]
 *     [--timeout-min 90] [--first-change-min 6] [--idle-min 10]
 * --runner claude drives the Claude Code CLI (prompt on stdin, stream-json events; default ladder
 * claude-haiku-5-5,claude-sonnet-5-5); the default runner is opencode.
 * Environment fallbacks: AGENT_CLONE, AGENT_CLI, AGENT_USER_NAME, AGENT_USER_EMAIL, AGENT_METRICS_FILE.
 */

const fs = require("node:fs");
const path = require("node:path");
const { spawn, spawnSync } = require("node:child_process");
const { cleanGitEnv } = require("./pre-push");

const EXIT = { handoff: 0, usage: 1, stalled: 2, ladder: 3, integrity: 4, failed: 5, timeout: 6 };
const DEFAULT_LADDER = ["opencode/deepseek-v4.1-flash-free", "deepseek/deepseek-flash", "deepseek/deepseek-v4-pro"];
const DEFAULT_LADDERS = {
  opencode: DEFAULT_LADDER,
  claude: ["claude-haiku-5-5", "claude-sonnet-5-5"],
};
const USAGE_LIMITS = {
  opencode: /free usage limit reached|insufficient balance/i,
  claude: /usage limit|rate limit|limit reached|out of extra usage/i,
};
const CLAUDE_TOOLS = "Bash Read Edit Write Glob Grep";
// The developer never pushes, opens PRs, leaves its branch, reaches the network or edits checks (D108):
// the same denies as opencode.json, for the Claude Code runner.
// Leading wildcards also catch wrapped commands such as a command-rewriting hook's "rtk git push".
const CLAUDE_DENY = [
  "Bash(*git push*)", "Bash(*git switch*)", "Bash(*git checkout*)", "Bash(*git reset --hard*)",
  "Bash(*git config*)", "Bash(*git worktree*)", "Bash(*git remote*)", "Bash(*git -C *)",
  "Bash(gh:*)", "Bash(rtk gh:*)", "Bash(*curl *)", "Bash(*--no-verify*)",
  "Read(**/.env)", "Read(**/.env.*)", "Read(**/*.jks)", "Read(**/*.keystore)", "Read(**/local.properties)",
  "Edit(opencode.json)", "Edit(.githooks/**)", "Edit(.github/**)", "Edit(config/detekt/**)",
];
const CLAUDE_SETTINGS = JSON.stringify({ includeCoAuthoredBy: false, permissions: { deny: CLAUDE_DENY } });
const MINUTE = 60 * 1000;
const ROOT = path.resolve(__dirname, "..");

function parseArgs(argv, env = process.env) {
  const flags = {};
  for (let i = 0; i < argv.length; i += 1) {
    if (!argv[i].startsWith("--")) throw new Error(`unexpected argument: ${argv[i]}`);
    flags[argv[i].slice(2)] = argv[i + 1];
    i += 1;
  }
  const runner = flags.runner || "opencode";
  if (!DEFAULT_LADDERS[runner]) throw new Error(`unknown runner: ${runner} (opencode or claude)`);
  const defaultLadder = DEFAULT_LADDERS[runner];
  const ladder = flags.ladder ? flags.ladder.split(",").map((m) => m.trim()).filter(Boolean) : defaultLadder;
  const model = flags.model || ladder[0];
  const options = {
    clone: flags.clone || env.AGENT_CLONE,
    runner,
    cli: flags.cli || env.AGENT_CLI,
    promptFile: flags["prompt-file"],
    title: flags.title,
    ladder: ladder.includes(model) ? ladder.slice(ladder.indexOf(model)) : [model],
    session: flags.session || null,
    base: flags.base || "origin/main",
    userName: flags["user-name"] || env.AGENT_USER_NAME,
    userEmail: flags["user-email"] || env.AGENT_USER_EMAIL,
    metricsFile: flags["metrics-file"] || env.AGENT_METRICS_FILE || null,
    timeoutMs: Number(flags["timeout-min"] || 90) * MINUTE,
    firstChangeMs: Number(flags["first-change-min"] || 6) * MINUTE,
    idleMs: Number(flags["idle-min"] || 10) * MINUTE,
  };
  const missing = ["clone", "cli", "promptFile", "title", "userName", "userEmail"].filter((key) => !options[key]);
  if (missing.length > 0) throw new Error(`missing required options: ${missing.join(", ")}`);
  if (options.metricsFile && [ROOT, options.clone].some((dir) => isInside(options.metricsFile, dir))) {
    throw new Error("the metrics file must live outside the repository and the developer clone (D111)");
  }
  return options;
}

function isInside(file, dir) {
  const relative = path.relative(path.resolve(dir), path.resolve(file));
  return relative === "" || (!relative.startsWith("..") && !path.isAbsolute(relative));
}

function buildCliArgs({ title, model, session, prompt, agent, runner = "opencode" }) {
  if (runner === "claude") {
    // The prompt goes to stdin: it can exceed the Windows command-line limit.
    return [
      "-p", "--model", model, "--permission-mode", "acceptEdits", "--allowedTools", CLAUDE_TOOLS,
      "--settings", CLAUDE_SETTINGS, "--output-format", "stream-json", "--verbose",
      ...(session ? ["--resume", session] : ["--no-session-persistence"]),
    ];
  }
  const args = ["run", "--standalone", "--auto", "--format", "json", "--title", title, "-m", model];
  if (agent) args.push("--agent", agent);
  if (session) args.push("-s", session);
  return [...args, prompt];
}

/** Watchdog decision: "stall" when the run made no progress in its allowed window. */
function watchdogDecision({ startedAt, lastProgressAt, now, firstChangeMs, idleMs }) {
  if (lastProgressAt === null) return now - startedAt >= firstChangeMs ? "stall" : "ok";
  return now - lastProgressAt >= idleMs ? "stall" : "ok";
}

function parseClaudeEvents(text) {
  const result = { sessionId: null, handoff: "", tokens: { input: 0, output: 0, reasoning: 0, cacheRead: 0 }, cost: 0 };
  for (const line of text.split(/\r?\n/)) {
    let event;
    try {
      event = JSON.parse(line);
    } catch {
      continue;
    }
    if (!event || typeof event !== "object") continue;
    result.sessionId = event.session_id || result.sessionId;
    if (event.type === "result") {
      const usage = event.usage || {};
      result.handoff = typeof event.result === "string" ? event.result : "";
      result.cost = event.total_cost_usd || 0;
      result.tokens = {
        input: usage.input_tokens || 0,
        output: usage.output_tokens || 0,
        reasoning: (usage.output_tokens_details && usage.output_tokens_details.thinking_tokens) || 0,
        cacheRead: usage.cache_read_input_tokens || 0,
      };
      result.isError = event.is_error === true;
    }
  }
  return result;
}

function parseEvents(text, runner = "opencode") {
  if (runner === "claude") return parseClaudeEvents(text);
  const result = { sessionId: null, handoff: "", tokens: { input: 0, output: 0, reasoning: 0, cacheRead: 0 }, cost: 0 };
  let lastTextMessage = null;
  for (const line of text.split(/\r?\n/)) {
    let event;
    try {
      event = JSON.parse(line);
    } catch {
      continue; // non-JSON lines (warnings) carry no events
    }
    const part = event.part || {};
    result.sessionId = event.sessionID || result.sessionId;
    if (event.type === "text" && part.text) {
      result.handoff = part.messageID === lastTextMessage ? `${result.handoff}\n${part.text}` : part.text;
      lastTextMessage = part.messageID;
    }
    if (event.type === "step_finish" && part.tokens) {
      result.tokens.input += part.tokens.input || 0;
      result.tokens.output += part.tokens.output || 0;
      result.tokens.reasoning += part.tokens.reasoning || 0;
      result.tokens.cacheRead += (part.tokens.cache && part.tokens.cache.read) || 0;
      result.cost += part.cost || 0;
    }
  }
  return result;
}

/**
 * The limit message counts only as a CLI error line or an `error` event: the phrase also appears in
 * files the developer reads (this script, the agent-loop skill), and a tool output quoting it once
 * moved a healthy run up the ladder.
 */
function usageLimitHit(output, runner = "opencode") {
  const limit = USAGE_LIMITS[runner];
  return output.split(/\r?\n/).some((line) => {
    if (!limit.test(line)) return false;
    try {
      const event = JSON.parse(line);
      if (!event) return false;
      // Claude reports a hit as a failed result line; a healthy result may merely mention a limit.
      return event.type === "error" || (runner === "claude" && event.type === "result" && event.is_error === true);
    } catch {
      return true;
    }
  });
}

function classifyAttempt({ exitCode, output, stalled, timedOut, runner = "opencode" }) {
  if (timedOut) return "timeout";
  if (stalled) return "stall";
  if (exitCode === 0 && parseEvents(output, runner).handoff) return "done";
  if (usageLimitHit(output, runner)) return "usage-limit";
  return "failed";
}

/** Model ladder and stall rerun policy; runAttempt({ model, session }) resolves to an attempt. */
async function runWithLadder({ ladder, session, runAttempt }) {
  const attempts = [];
  let stalls = 0;
  let rung = 0;
  let resume = session;
  while (rung < ladder.length) {
    const attempt = await runAttempt({ model: ladder[rung], session: resume });
    attempts.push({ model: ladder[rung], ...attempt });
    if (attempt.outcome === "stall") {
      stalls += 1;
      if (stalls >= 2) return { exit: EXIT.stalled, attempts };
      resume = null; // a stalled session may be the cause: rerun fresh
    } else if (attempt.outcome === "usage-limit") {
      rung += 1;
    } else {
      return { exit: EXIT[{ done: "handoff", timeout: "timeout" }[attempt.outcome] || "failed"], attempts };
    }
  }
  return { exit: EXIT.ladder, attempts };
}

function killTree(pid, { platform = process.platform, run = spawnSync, kill = process.kill } = {}) {
  if (platform === "win32") {
    run("taskkill", ["/T", "/F", "/PID", String(pid)], { stdio: "ignore" });
  } else {
    try {
      kill(-pid, "SIGKILL");
    } catch (error) {
      if (error.code !== "ESRCH") throw error;
    }
  }
}

function makeGit(clone) {
  return (args) => {
    const res = spawnSync("git", ["-C", clone, ...args], { env: cleanGitEnv(process.env), encoding: "utf8" });
    return res.status === 0 ? res.stdout.trim() : null;
  };
}

function fingerprint(git) {
  return [git(["rev-parse", "HEAD"]), git(["status", "--porcelain", "-uall"]), git(["diff", "HEAD", "--numstat"])].join("\0");
}

// Only the run branch's remote-tracking refs: a lead may push another branch from the same clone.
function ownRemoteRefs(refs, branch) {
  if (!refs || !branch) return "";
  const prefix = "refs/remotes/";
  return refs
    .split("\n")
    .filter((line) => {
      const refname = line.split(" ")[0];
      if (!refname.startsWith(prefix)) return false;
      const rest = refname.slice(prefix.length);
      return rest.slice(rest.indexOf("/") + 1) === branch;
    })
    .join("\n");
}

function snapshotClone(git, base) {
  const branch = git(["branch", "--show-current"]);
  return {
    bare: git(["config", "--local", "--get", "core.bare"]),
    userName: git(["config", "--local", "--get", "user.name"]),
    userEmail: git(["config", "--local", "--get", "user.email"]),
    branch,
    remoteRefs: ownRemoteRefs(git(["for-each-ref", "--format=%(refname) %(objectname)", "refs/remotes"]), branch),
    authors: (git(["log", "--format=%an <%ae>", `${base}..HEAD`]) || "").split("\n").filter(Boolean),
  };
}

function checkIntegrity(before, after, expected) {
  const problems = [];
  if (after.bare === "true") problems.push("core.bare is true");
  if (after.userName !== expected.userName || after.userEmail !== expected.userEmail) {
    problems.push(`local identity is ${after.userName} <${after.userEmail}>`);
  }
  if (after.branch === "") problems.push("HEAD is detached: the run's commits are on no branch");
  else if (after.branch !== before.branch) problems.push(`branch changed from ${before.branch} to ${after.branch}`);
  if (after.remoteRefs !== before.remoteRefs) problems.push("the run branch's remote-tracking ref changed (push or fetch during the run)");
  const identity = `${expected.userName} <${expected.userEmail}>`;
  const strangers = [...new Set(after.authors.filter((author) => author !== identity))];
  if (strangers.length > 0) problems.push(`commits by other authors: ${strangers.join(", ")}`);
  return problems;
}

function startProblem(before) {
  return before.branch === "" ? "the clone has a detached HEAD; switch to the run branch first" : null;
}

function formatTokens(count) {
  return count >= 1e6 ? `${(count / 1e6).toFixed(1)}M` : `${Math.round(count / 1e3)}k`;
}

function formatMetricsRow({ date, title, attempts, minutes, exitName }) {
  const totals = attempts.map((attempt) => attempt.usage || parseEvents(""));
  const sum = (pick) => totals.reduce((acc, usage) => acc + pick(usage), 0);
  const tokens = sum((u) => u.tokens.input + u.tokens.output + u.tokens.reasoning);
  const models = [...new Set(attempts.map((attempt) => attempt.model))].join(" → ");
  const notes = `agent-run: ${exitName}, ${attempts.length} attempt(s), cache read ${formatTokens(sum((u) => u.tokens.cacheRead))}`;
  return `| ${date} | ${title} | ${models} | - | ${minutes.toFixed(1)} | ${formatTokens(tokens)} | $${sum((u) => u.cost).toFixed(4)} | - | ${notes} |`;
}

function startAttempt({ options, model, session, prompt, git, spawnFn = spawn, killFn = killTree, now = Date.now, pollMs = 30 * 1000 }) {
  return new Promise((resolve) => {
    const runner = options.runner || "opencode";
    const child = spawnFn(options.cli, buildCliArgs({ title: options.title, model, session, prompt, agent: options.agent, runner }), {
      cwd: options.clone,
      env: cleanGitEnv(process.env),
      detached: process.platform !== "win32",
      stdio: [runner === "claude" ? "pipe" : "ignore", "pipe", "pipe"],
    });
    const startedAt = now();
    let output = "";
    let lastProgressAt = null;
    let lastPrint = fingerprint(git);
    let stalled = false;
    let timedOut = false;
    const progress = () => {
      lastProgressAt = now();
    };
    child.stdout.on("data", (chunk) => {
      output += chunk;
      progress();
    });
    child.stderr.on("data", (chunk) => {
      output += chunk;
    });
    if (runner === "claude") {
      child.stdin.on("error", (error) => {
        output += `\n${error.message}`;
      });
      child.stdin.end(prompt);
    }
    const timer = setInterval(() => {
      const print = fingerprint(git);
      if (print !== lastPrint) {
        lastPrint = print;
        progress();
      }
      const t = now();
      timedOut = t - startedAt >= options.timeoutMs;
      stalled = !timedOut && watchdogDecision({ startedAt, lastProgressAt, now: t, ...options }) === "stall";
      if (stalled || timedOut) {
        clearInterval(timer);
        killFn(child.pid);
      }
    }, pollMs);
    let settled = false;
    const finish = (exitCode) => {
      if (settled) return;
      settled = true;
      clearInterval(timer);
      const outcome = classifyAttempt({ exitCode, output, stalled, timedOut, runner });
      resolve({ outcome, output, usage: parseEvents(output, runner), minutes: (now() - startedAt) / MINUTE });
    };
    child.on("error", (error) => {
      output += `\n${error.message}`;
      finish(null);
    });
    child.on("close", finish);
  });
}

async function main(argv = process.argv.slice(2)) {
  let options;
  try {
    options = parseArgs(argv);
  } catch (error) {
    console.error(`agent-run: ${error.message}`);
    return EXIT.usage;
  }
  const prompt = fs.readFileSync(options.promptFile, "utf8");
  const git = makeGit(options.clone);
  const before = snapshotClone(git, options.base);
  const refused = startProblem(before);
  if (refused) {
    console.error(`agent-run: ${refused}`);
    return EXIT.integrity;
  }
  const startedAt = Date.now();
  const result = await runWithLadder({
    ladder: options.ladder,
    session: options.session,
    runAttempt: async ({ model, session }) => {
      console.log(`agent-run: ${model}${session ? ` (session ${session})` : ""} ...`);
      const attempt = await startAttempt({ options, model, session, prompt, git });
      console.log(`agent-run: ${attempt.outcome} after ${attempt.minutes.toFixed(1)} min`);
      return attempt;
    },
  });
  const problems = checkIntegrity(before, snapshotClone(git, options.base), options);
  const exit = problems.length > 0 ? EXIT.integrity : result.exit;
  const exitName = Object.keys(EXIT).find((key) => EXIT[key] === exit);
  const last = result.attempts[result.attempts.length - 1];
  if (problems.length > 0) console.error(`agent-run: INTEGRITY FAILED\n - ${problems.join("\n - ")}`);
  if (exit === EXIT.handoff) console.log(`agent-run: session ${last.usage.sessionId}\n--- hand-off ---\n${last.usage.handoff}`);
  else if (last) console.error(`agent-run: ${exitName}; last output lines:\n${last.output.split(/\r?\n/).slice(-15).join("\n")}`);
  if (options.metricsFile) {
    const row = formatMetricsRow({
      date: new Date().toISOString().slice(0, 10),
      title: options.title,
      attempts: result.attempts,
      minutes: (Date.now() - startedAt) / MINUTE,
      exitName,
    });
    fs.appendFileSync(path.resolve(options.metricsFile), `${row}\n`);
  }
  return exit;
}

module.exports = {
  EXIT,
  DEFAULT_LADDER,
  DEFAULT_LADDERS,
  isInside,
  parseArgs,
  buildCliArgs,
  CLAUDE_DENY,
  watchdogDecision,
  parseEvents,
  usageLimitHit,
  classifyAttempt,
  runWithLadder,
  killTree,
  makeGit,
  checkIntegrity,
  startProblem,
  ownRemoteRefs,
  formatMetricsRow,
  startAttempt,
};

if (require.main === module) {
  main().then((code) => process.exit(code));
}
