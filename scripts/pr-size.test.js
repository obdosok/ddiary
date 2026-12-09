"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const {
  DEFAULT_BASE_REF,
  SIZE_WARNING_THRESHOLD,
  EXCLUDED_FILES,
  parseNumstat,
  formatReport,
  resolveBaseRef,
} = require("./pr-size");

const PR_SIZE_SCRIPT = path.join(__dirname, "pr-size.js");

describe("pr-size defaults", () => {
  it("uses origin/main, 400-line warning threshold, and excludes gradle/verification-metadata.xml", () => {
    assert.equal(DEFAULT_BASE_REF, "origin/main");
    assert.equal(SIZE_WARNING_THRESHOLD, 400);
    assert.ok(EXCLUDED_FILES.includes("gradle/verification-metadata.xml"));
  });
});

describe("parseNumstat", () => {
  it("sums added and deleted lines across normal files and ignores excluded and binary files", () => {
    const sample = [
      "12\t3\tscripts/check.js",
      "500\t120\tgradle/verification-metadata.xml",
      "-\t-\tassets/logo.png",
      "8\t2\tAGENTS.md",
    ].join("\n");

    const result = parseNumstat(sample);
    assert.equal(result.added, 20);
    assert.equal(result.deleted, 5);
    assert.equal(result.total, 25);
    assert.deepEqual(result.excludedFiles, ["gradle/verification-metadata.xml"]);
  });

  it("handles empty diff output", () => {
    const result = parseNumstat("");
    assert.equal(result.added, 0);
    assert.equal(result.deleted, 0);
    assert.equal(result.total, 0);
    assert.deepEqual(result.excludedFiles, []);
  });
});

describe("formatReport", () => {
  it("does not warn at or below the 400-line threshold", () => {
    const report = formatReport({
      baseRef: "origin/main",
      added: 300,
      deleted: 100,
      total: 400,
      excludedFiles: [],
    });
    assert.equal(report.isOverLimit, false);
    assert.doesNotMatch(report.message, /WARN/i);
  });

  it("warns above the 400-line threshold", () => {
    const report = formatReport({
      baseRef: "origin/main",
      added: 301,
      deleted: 100,
      total: 401,
      excludedFiles: ["gradle/verification-metadata.xml"],
    });
    assert.equal(report.isOverLimit, true);
    assert.match(report.message, /WARN/i);
    assert.match(report.message, /401/);
  });
});

describe("resolveBaseRef", () => {
  it("defaults to origin/main", () => {
    assert.equal(resolveBaseRef([], {}), "origin/main");
  });

  it("accepts --base <ref>, --base=<ref>, positional arg, and PR_BASE_REF env var", () => {
    assert.equal(resolveBaseRef(["--base", "main"], {}), "main");
    assert.equal(resolveBaseRef(["--base=abc123"], {}), "abc123");
    assert.equal(resolveBaseRef(["origin/release"], {}), "origin/release");
    assert.equal(resolveBaseRef([], { PR_BASE_REF: "deadbeef" }), "deadbeef");
  });
});

describe("pr-size CLI", () => {
  it("exits 0 against HEAD", () => {
    const res = spawnSync(process.execPath, [PR_SIZE_SCRIPT, "--base", "HEAD"], {
      encoding: "utf8",
    });
    assert.equal(res.status, 0);
    assert.match(res.stdout, /PR size vs HEAD:/);
  });

  it("never fails even if base ref does not exist", () => {
    const res = spawnSync(process.execPath, [PR_SIZE_SCRIPT, "--base", "refs/heads/nonexistent-ref-xyz"], {
      encoding: "utf8",
    });
    assert.equal(res.status, 0);
    assert.match(res.stderr, /WARN:/);
  });
});
