"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");

const { parseArgs, renderPrompt, makeReviewClone } = require("./pre-review");

const REQUIRED = ["--repo", "/dev/clone", "--cli", "cli", "--base", "origin/main", "--head", "feature/x"];
const OUTSIDE = path.join(__dirname, "..", "..", "findings.md");

describe("parseArgs", () => {
  it("defaults to the cheap model and takes the findings path from env", () => {
    const options = parseArgs(REQUIRED, { PRE_REVIEW_OUT: OUTSIDE });
    assert.equal(options.model, "deepseek/deepseek-flash");
    assert.equal(options.out, OUTSIDE);
    assert.equal(options.timeoutMs, 20 * 60 * 1000);
  });

  it("rejects missing options and a findings file inside the repository or the reviewed checkout", () => {
    assert.throws(() => parseArgs(REQUIRED, {}), /out/);
    assert.throws(() => parseArgs([...REQUIRED, "--out", path.join(__dirname, "f.md")], {}), /outside/);
    assert.throws(() => parseArgs([...REQUIRED, "--out", "/dev/clone/f.md"], {}), /outside/);
  });
});

describe("renderPrompt", () => {
  it("sends only the text below the separator with every placeholder filled", () => {
    const template = "# Title\r\n\r\nNotes {{BASE}}\r\n\r\n---\r\n\r\nReview {{BASE}}..{{HEAD}} for {{TASK}}; diff {{BASE}}.\r\n";
    assert.equal(renderPrompt(template, { base: "b1", head: "h2", task: "T1" }), "Review b1..h2 for T1; diff b1.");
  });

  it("fills every placeholder of the real template", () => {
    const template = fs.readFileSync(path.join(__dirname, "..", ".claude", "skills", "agent-loop", "pre-review-prompt.md"), "utf8");
    const prompt = renderPrompt(template, { base: "b1", head: "h2", task: "T1" });
    assert.doesNotMatch(prompt, /\{\{|# Pre-review prompt/);
    assert.match(prompt, /git diff b1\.\.h2/);
  });
});

describe("makeReviewClone", () => {
  it("clones without checkout and detaches at the head in a fresh temp directory", () => {
    const calls = [];
    const dir = makeReviewClone("/dev/clone", "abc123", {
      run: (cmd, args, opts) => {
        calls.push([cmd, ...args, opts.cwd || ""]);
        return { status: 0 };
      },
    });
    try {
      assert.ok(path.basename(dir).startsWith("pre-review-"));
      assert.equal(path.dirname(dir), os.tmpdir());
      assert.deepEqual(calls, [
        ["git", "clone", "--quiet", "--no-checkout", "/dev/clone", dir, ""],
        ["git", "checkout", "--quiet", "--detach", "abc123", dir],
      ]);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true, maxRetries: 10, retryDelay: 100 });
    }
  });

  it("fails loudly when git fails", () => {
    const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), "pre-review-test-"));
    try {
      assert.throws(
        () => makeReviewClone("/dev/clone", "abc", { tmpRoot, run: () => ({ status: 128, stderr: "fatal: no repo" }) }),
        /git clone failed: fatal: no repo/,
      );
    } finally {
      fs.rmSync(tmpRoot, { recursive: true, force: true, maxRetries: 10, retryDelay: 100 });
    }
  });
});
