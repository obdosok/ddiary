#!/usr/bin/env node
"use strict";

/**
 * Fresh-context adversarial pre-review of a branch before the lead review (T02.41, D113).
 * Runs a cheap model headless with the read-only `plan` agent in a throwaway local clone
 * detached at --head, so the reviewed branch cannot touch the source repository, and writes
 * the model's final message to a findings file outside the repository. It never edits,
 * pushes or approves.
 *
 * Usage:
 *   node scripts/pre-review.js --repo <checkout> --cli <opencode-cli> --base <ref> --head <ref>
 *     --out <findings-file> [--task <task file or id>] [--model deepseek/deepseek-flash] [--timeout-min 20]
 * Environment fallbacks: AGENT_CLI, PRE_REVIEW_OUT.
 * Exit codes: 0 findings written, 1 bad arguments, 5 run failed or no findings, 6 timeout.
 */

const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { spawnSync } = require("node:child_process");
const { cleanGitEnv } = require("./pre-push");
const { EXIT, isInside, makeGit, startAttempt } = require("./agent-run");

const ROOT = path.resolve(__dirname, "..");
const TEMPLATE = path.join(ROOT, ".claude", "skills", "agent-loop", "pre-review-prompt.md");
const MINUTE = 60 * 1000;

function parseArgs(argv, env = process.env) {
  const flags = {};
  for (let i = 0; i < argv.length; i += 2) {
    if (!argv[i].startsWith("--")) throw new Error(`unexpected argument: ${argv[i]}`);
    flags[argv[i].slice(2)] = argv[i + 1];
  }
  const options = {
    repo: flags.repo,
    cli: flags.cli || env.AGENT_CLI,
    base: flags.base,
    head: flags.head,
    out: flags.out || env.PRE_REVIEW_OUT,
    task: flags.task || "not given; infer it from the commit messages",
    model: flags.model || "deepseek/deepseek-flash",
    timeoutMs: Number(flags["timeout-min"] || 20) * MINUTE,
  };
  const missing = ["repo", "cli", "base", "head", "out"].filter((key) => !options[key]);
  if (missing.length > 0) throw new Error(`missing required options: ${missing.join(", ")}`);
  if ([ROOT, options.repo].some((dir) => isInside(options.out, dir))) {
    throw new Error("the findings file must live outside the repository");
  }
  return options;
}

function renderPrompt(template, { base, head, task }) {
  const text = template.replace(/\r\n/g, "\n");
  const body = text.slice(text.indexOf("\n---\n") + "\n---\n".length);
  return body.replaceAll("{{BASE}}", base).replaceAll("{{HEAD}}", head).replaceAll("{{TASK}}", task).trim();
}

/** A local clone has its own .git/config, unlike a worktree, so the source repository stays untouched. */
function makeReviewClone(repo, head, { tmpRoot = os.tmpdir(), run = spawnSync } = {}) {
  const dir = fs.mkdtempSync(path.join(tmpRoot, "pre-review-"));
  const git = (args, cwd) => run("git", args, { cwd, env: cleanGitEnv(process.env), encoding: "utf8" });
  for (const [args, cwd] of [
    [["clone", "--quiet", "--no-checkout", repo, dir], undefined],
    [["checkout", "--quiet", "--detach", head], dir],
  ]) {
    const res = git(args, cwd);
    if (res.status !== 0) throw new Error(`git ${args[0]} failed: ${(res.stderr || "").trim()}`);
  }
  return dir;
}

async function main(argv = process.argv.slice(2)) {
  let options;
  try {
    options = parseArgs(argv);
  } catch (error) {
    console.error(`pre-review: ${error.message}`);
    return EXIT.usage;
  }
  const sourceGit = makeGit(options.repo);
  const base = sourceGit(["rev-parse", "--verify", `${options.base}^{commit}`]);
  const head = sourceGit(["rev-parse", "--verify", `${options.head}^{commit}`]);
  if (!base || !head) {
    console.error("pre-review: cannot resolve --base or --head in --repo");
    return EXIT.usage;
  }
  const prompt = renderPrompt(fs.readFileSync(TEMPLATE, "utf8"), { base, head, task: options.task });
  const clone = makeReviewClone(options.repo, head);
  try {
    const attempt = await startAttempt({
      options: { ...options, clone, agent: "plan", title: `pre-review ${head.slice(0, 7)}`, firstChangeMs: 6 * MINUTE, idleMs: 10 * MINUTE },
      model: options.model,
      session: null,
      prompt,
      git: makeGit(clone),
    });
    const { handoff, cost } = attempt.usage;
    console.log(`pre-review: ${attempt.outcome} after ${attempt.minutes.toFixed(1)} min, $${cost.toFixed(4)}`);
    if (attempt.outcome !== "done") {
      console.error(attempt.output.split(/\r?\n/).slice(-15).join("\n"));
      return attempt.outcome === "timeout" ? EXIT.timeout : EXIT.failed;
    }
    fs.writeFileSync(path.resolve(options.out), `${handoff.trim()}\n`);
    console.log(`pre-review: findings in ${options.out}`);
    return EXIT.handoff;
  } finally {
    fs.rmSync(clone, { recursive: true, force: true, maxRetries: 3, retryDelay: 200 });
  }
}

module.exports = { parseArgs, renderPrompt, makeReviewClone };

if (require.main === module) {
  main().then((code) => process.exit(code));
}
