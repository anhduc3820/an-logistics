#!/usr/bin/env node
// Read-only helper for the engineering workflow (.claude/rules/engineering-workflow.md). No dependencies.
//   status                                   short overview of all plans
//   next-id                                  next free plan ID
//   hash  <plan>                             hash of the approved design
//   check <plan> [--for impl|review|accept]  structure, plus the gate; exit code 1 when something is wrong
import { createHash } from 'node:crypto';
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { basename, dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const DIR = process.env.ENGINEERING_PLANS_DIR ?? join(ROOT, 'docs/engineering/plans');

const PLAN = ['DRAFT', 'VERIFIED', 'IN_PROGRESS', 'IMPLEMENTED', 'REVIEWED', 'ACCEPTED', 'NEEDS_REVISION', 'BLOCKED', 'REJECTED'];
const TASK = ['PENDING', 'READY', 'IN_PROGRESS', 'BLOCKED', 'IMPLEMENTED', 'TESTING', 'FAILED', 'REVIEW_REQUIRED', 'ACCEPTED'];
const VERIFY = ['NOT_VERIFIED', 'APPROVED', 'APPROVED_WITH_CONDITIONS', 'NEEDS_REVISION', 'REJECTED'];
const REVIEW = ['NOT_REVIEWED', 'APPROVED', 'APPROVED_WITH_CONDITIONS', 'CHANGES_REQUIRED', 'REJECTED'];
const IMPL = ['NOT_STARTED', 'IN_PROGRESS', 'DONE'];
const SEVERITY = ['BLOCKER', 'CRITICAL', 'MAJOR', 'MINOR', 'INFO'];
const FINDING = ['OPEN', 'FIXED', 'CLOSED', 'ACCEPTED_RISK'];
const RESULT = ['PASS', 'FAIL', 'CI_PENDING'];
const SECTIONS = ['Objective', 'Business Requirements', 'Existing Implementation', 'Gap Analysis', 'Proposed Solution', 'Technical Design',
  'Implementation Tasks', 'Testing Strategy', 'Risks & Assumptions', 'Implementation Progress', 'Test Evidence', 'Review Findings', 'Final Acceptance'];
const TASK_FIELDS = ['Priority', 'Depends on', 'Files', 'Description', 'Implementation', 'Tests'];
const FINISHED = ['REVIEW_REQUIRED', 'ACCEPTED'];

const planFiles = () => (existsSync(DIR) ? readdirSync(DIR).filter((f) => /^EP-\d{3,}-.+\.md$/.test(f)).sort() : []);
const field = (text, name) => text.match(new RegExp(`^- ${name}:[ \\t]*(.*)$`, 'm'))?.[1].trim();
const rows = (text) =>
  text.split('\n').filter((l) => l.startsWith('|')).slice(2)
    .map((l) => l.split(/(?<!\\)\|/).slice(1, -1).map((c) => c.trim())).filter((r) => r.some(Boolean));

function find(arg) {
  if (!arg) throw new Error('Plan missing. Give a path, a file name or EP-NNN.');
  for (const p of [resolve(arg), join(ROOT, arg), join(DIR, basename(arg))]) if (p.endsWith('.md') && existsSync(p)) return p;
  const hits = /^EP-\d+$/i.test(arg) ? planFiles().filter((f) => f.startsWith(`${arg.toUpperCase()}-`)) : [];
  if (hits.length === 1) return join(DIR, hits[0]);
  throw new Error(`${hits.length ? 'Several plans match' : 'No plan matches'} "${arg}". Plans: ${planFiles().join(', ') || 'none'}`);
}

function load(path) {
  const text = readFileSync(path, 'utf8').replace(/\r\n/g, '\n');
  const sec = {};
  for (const part of text.split(/^## /m).slice(1)) {
    const end = part.indexOf('\n');
    sec[part.slice(0, end).replace(/^\d+\.\s*/, '').trim()] = part.slice(end + 1);
  }
  const tasks = (sec['Implementation Tasks'] ?? '').split(/^### /m).slice(1).map((t) => ({
    id: t.match(/^\S+/)?.[0] ?? '?', body: t, status: field(t, 'Status'), dropped: field(t, 'Dropped'),
    deps: (field(t, 'Depends on') ?? '').match(/EP-\d+-T\d+/g) ?? [],
    criteria: [...t.matchAll(/^\s*- \[([ xX])\] (\S+?):/gm)].map((m) => ({ done: m[1] !== ' ', id: m[2] })),
  }));
  const last = new Map();
  for (const [date, task, command, result] of rows(sec['Test Evidence'] ?? '')) last.set(`${task}|${command}`, { date, task, command, result });
  const findings = rows(sec['Review Findings'] ?? '').map(([id, severity, state, summary]) => ({ id, severity, state, summary }));
  const meta = Object.fromEntries(['ID', 'Status', 'Created', 'Updated', 'Base commit', 'Verification', 'Verified design', 'Implementation', 'Review']
    .map((k) => [k, field(sec.Metadata ?? '', k)]));
  return { path, name: basename(path), sec, tasks, live: tasks.filter((t) => !t.dropped), tests: [...last.values()], findings, meta,
    next: field(sec['Implementation Progress'] ?? '', 'Next action') };
}

function hash(p) {
  const design = ['Objective', 'Business Requirements', 'Existing Implementation', 'Gap Analysis', 'Proposed Solution', 'Technical Design', 'Testing Strategy'];
  const tasks = (p.sec['Implementation Tasks'] ?? '').split('\n').filter((l) => !/^- (Status|Dropped):/.test(l)).join('\n').replace(/- \[[xX]\]/g, '- [ ]');
  const text = [...design.map((s) => p.sec[s] ?? ''), tasks].join('\n').replace(/[ \t]+$/gm, '').trim();
  return createHash('sha256').update(text).digest('hex').slice(0, 12);
}

const open = (p, severities, states = ['OPEN']) => p.findings.filter((f) => severities.includes(f.severity) && states.includes(f.state));
// a dependency may be a task of another plan
const taskOf = (p, id) => p.tasks.find((t) => t.id === id)
  ?? planFiles().filter((f) => f.startsWith(`${id.replace(/-T\d+$/, '')}-`) && f !== p.name).flatMap((f) => (cache[f] ??= load(join(DIR, f))).tasks).find((t) => t.id === id);
const cache = {};
const ready = (p) => p.live.filter((t) => ['PENDING', 'READY'].includes(t.status)
  && t.deps.every((d) => { const x = taskOf(p, d); return x && (x.dropped || FINISHED.includes(x.status)); }));

function check(p, gate) {
  const e = [];
  const need = (ok, message) => { if (!ok) e.push(message); };
  const { meta: m } = p;
  const id = m.ID ?? '';
  need(/^EP-\d{3,}$/.test(id) && p.name.startsWith(`${id}-`), `ID "${id}" does not fit the file name`);
  for (const [k, list] of [['Status', PLAN], ['Verification', VERIFY], ['Review', REVIEW], ['Implementation', IMPL]])
    need(list.includes(m[k]), `${k} "${m[k]}" is not one of ${list.join(', ')}`);
  for (const s of SECTIONS) need(p.sec[s]?.trim(), `Section "${s}" is missing or empty`);
  for (const s of ['Metadata', ...SECTIONS.slice(0, 9)])
    need(!/(^|: )<[^>\n]+>$/m.test(p.sec[s] ?? ''), `Section "${s}" still has a <placeholder> of the template`);
  need(p.next, 'Section 10 has no "Next action"');
  need(p.tasks.length, 'No tasks');
  const ids = p.tasks.map((t) => t.id);
  for (const t of p.tasks) {
    need(new RegExp(`^${id}-T\\d{2,}$`).test(t.id), `Task ID ${t.id} is not ${id}-Tnn`);
    need(ids.indexOf(t.id) === ids.lastIndexOf(t.id), `Task ID ${t.id} is used twice`);
    need(TASK.includes(t.status), `${t.id}: status "${t.status}" is unknown`);
    for (const f of TASK_FIELDS) need(field(t.body, f), `${t.id}: "${f}" is missing`);
    need(t.criteria.length, `${t.id}: no acceptance criteria`);
    for (const c of t.criteria) need(c.id.startsWith(`${t.id}-AC`), `${t.id}: criterion ID ${c.id} is wrong`);
    for (const d of t.deps) need(taskOf(p, d), `${t.id}: depends on unknown ${d}`);
    if (t.status === 'ACCEPTED') need(t.criteria.every((c) => c.done), `${t.id}: ACCEPTED, but a criterion is not ticked`);
    if (t.status === 'ACCEPTED') need(p.tests.some((x) => x.task === t.id && x.result === 'PASS'), `${t.id}: ACCEPTED without a PASS row`);
    if (FINISHED.includes(t.status)) need(p.tests.some((x) => x.task === t.id), `${t.id}: ${t.status} without test evidence`);
    if (FINISHED.includes(t.status)) need(!p.tests.some((x) => x.task === t.id && x.result === 'FAIL'), `${t.id}: ${t.status}, but its last test result is FAIL`);
  }
  const seen = {};
  const cyclic = (x) => seen[x] === 1 || (!seen[x] && (seen[x] = 1, p.tasks.find((t) => t.id === x)?.deps.some(cyclic) || (seen[x] = 2, false)));
  need(!ids.some(cyclic), 'Task dependencies form a cycle');
  for (const f of p.findings) need(SEVERITY.includes(f.severity) && FINDING.includes(f.state), `Finding ${f.id}: unknown severity or state`);
  for (const t of p.tests) need(RESULT.includes(t.result), `Test evidence for ${t.task}: unknown result "${t.result}"`);

  const approved = ['APPROVED', 'APPROVED_WITH_CONDITIONS'].includes(m.Verification);
  const past = ['VERIFIED', 'IN_PROGRESS', 'IMPLEMENTED', 'REVIEWED', 'ACCEPTED'].includes(m.Status);
  if (past || gate) {
    need(approved, `Verification is ${m.Verification}`);
    need(m['Verified design'] === hash(p), 'The design changed after verification: set NEEDS_REVISION and run /verify-plan');
  }
  if (m.Status === 'DRAFT') need(p.live.every((t) => ['PENDING', 'READY', 'BLOCKED'].includes(t.status)), 'DRAFT, but tasks have started');
  if (['IMPLEMENTED', 'REVIEWED', 'ACCEPTED'].includes(m.Status)) need(p.live.every((t) => FINISHED.includes(t.status)), `${m.Status}, but tasks are unfinished`);
  if (['REVIEWED', 'ACCEPTED'].includes(m.Status)) need(['APPROVED', 'APPROVED_WITH_CONDITIONS'].includes(m.Review), `${m.Status}, but the review is ${m.Review}`);

  if (gate === 'impl') {
    need(['VERIFIED', 'IN_PROGRESS', 'REVIEWED'].includes(m.Status), `Status ${m.Status} cannot be implemented`);
    for (const f of open(p, ['BLOCKER', 'CRITICAL'])) {
      // review findings are what the next implementation round has to correct
      if (/-V\d+$/.test(f.id)) e.push(`${f.severity} ${f.id} is open: ${f.summary}`);
    }
  }
  if (gate === 'review') need(['IMPLEMENTED', 'REVIEWED'].includes(m.Status), `Status ${m.Status} cannot be reviewed yet`);
  if (gate === 'accept' || m.Status === 'ACCEPTED') {
    need(['REVIEWED', 'ACCEPTED'].includes(m.Status), `Status ${m.Status} cannot be accepted`);
    need(p.live.every((t) => t.status === 'ACCEPTED'), 'Not every task is ACCEPTED');
    for (const t of p.tests.filter((x) => x.result !== 'PASS')) e.push(`${t.task}: "${t.command}" is ${t.result}`);
    for (const f of open(p, ['BLOCKER', 'CRITICAL', 'MAJOR'], ['OPEN', 'FIXED'])) e.push(`${f.severity} ${f.id} is ${f.state}: ${f.summary}`);
    need(!/^- \[ \]/m.test(p.sec['Final Acceptance'] ?? ''), 'Section 13 has unticked lines');
  }
  return e;
}

function status() {
  const plans = planFiles().map((f) => load(join(DIR, f)));
  if (!plans.length) return console.log('No plans yet. Start with /init-plan <description>.');
  const count = (list) => Object.entries(list.reduce((a, x) => ({ ...a, [x]: (a[x] ?? 0) + 1 }), {})).map(([k, n]) => `${k} ${n}`).join(', ');
  const all = plans.flatMap((p) => p.live);
  const n = (...s) => all.filter((t) => s.includes(t.status)).length;
  console.log(`Plans: ${plans.length} (${count(plans.map((p) => p.meta.Status))})`);
  console.log(`Tasks: ${all.length} | accepted ${n('ACCEPTED')} | awaiting review ${n('REVIEW_REQUIRED')} | in progress ${n('IN_PROGRESS', 'IMPLEMENTED', 'TESTING')} | blocked ${n('BLOCKED')} | failed ${n('FAILED')}`);
  const closed = ['ACCEPTED', 'REJECTED'];
  const drafts = plans.filter((p) => p.meta.Status === 'DRAFT');
  if (drafts.length) console.log(`Drafts, not verified: ${drafts.length > 6 ? `${drafts.length}, ${drafts[0].meta.ID} to ${drafts.at(-1).meta.ID}` : drafts.map((p) => p.meta.ID).join(', ')}`);
  const wrongDrafts = drafts.filter((p) => check(p).length);
  if (wrongDrafts.length) console.log(`Inconsistent drafts: ${wrongDrafts.map((p) => p.meta.ID).join(', ')}`);
  for (const p of plans.filter((x) => ![...closed, 'DRAFT'].includes(x.meta.Status))) {
    console.log(`\n${p.name} | ${p.meta.Status} | ${p.live.filter((t) => FINISHED.includes(t.status)).length}/${p.live.length} tasks done | updated ${p.meta.Updated}`);
    for (const t of p.live.filter((x) => ['IN_PROGRESS', 'IMPLEMENTED', 'TESTING', 'BLOCKED', 'FAILED'].includes(x.status))) console.log(`  ${t.status}: ${t.id}`);
    for (const t of p.tests.filter((x) => x.result === 'FAIL')) console.log(`  FAILED TEST: ${t.task} ${t.command}`);
    const ci = p.tests.filter((x) => x.result === 'CI_PENDING').length;
    if (ci) console.log(`  Waiting for CI: ${ci}`);
    for (const f of open(p, ['BLOCKER', 'CRITICAL'], ['OPEN', 'FIXED'])) console.log(`  ${f.severity} ${f.state}: ${f.id} ${f.summary}`);
    const wrong = check(p).length;
    if (wrong) console.log(`  Inconsistent: ${wrong} problem(s), run check ${p.meta.ID}`);
    console.log(`  Next: ${p.next}`);
  }
  const order = ['IN_PROGRESS', 'IMPLEMENTED', 'REVIEWED', 'VERIFIED', 'NEEDS_REVISION', 'BLOCKED', 'DRAFT'];
  const active = plans.filter((p) => order.includes(p.meta.Status))
    .sort((a, b) => order.indexOf(a.meta.Status) - order.indexOf(b.meta.Status) || (b.meta.Updated ?? '').localeCompare(a.meta.Updated ?? ''))[0];
  console.log(`\nActive plan: ${active ? `${active.meta.ID} -> ${active.next}` : 'none'}`);
}

try {
  const [command, arg, flag, gate] = process.argv.slice(2);
  if (command === 'status') status();
  else if (command === 'next-id') {
    console.log(`EP-${String(Math.max(0, ...planFiles().map((f) => Number(f.match(/\d+/)[0]))) + 1).padStart(3, '0')}`);
  } else if (command === 'hash') console.log(hash(load(find(arg))));
  else if (command === 'check') {
    if (flag && (flag !== '--for' || !['impl', 'review', 'accept'].includes(gate))) throw new Error('Use --for impl, review or accept.');
    const p = load(find(arg));
    const errors = check(p, gate);
    console.log(`${p.name}: ${errors.length ? 'NOT OK' : 'OK'}${gate ? ` for ${gate}` : ''} | ${p.meta.Status} | base ${p.meta['Base commit']}`);
    for (const x of errors) console.log(`- ${x}`);
    if (!errors.length) console.log(`Ready tasks: ${ready(p).map((t) => t.id).join(', ') || 'none'}\nNext: ${p.next}`);
    process.exitCode = errors.length ? 1 : 0;
  } else throw new Error('Commands: status | next-id | hash <plan> | check <plan> [--for impl|review|accept]');
} catch (error) {
  console.error(error.message);
  process.exitCode = 2;
}
