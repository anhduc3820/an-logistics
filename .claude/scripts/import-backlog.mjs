#!/usr/bin/env node
// Turns a Markdown backlog into draft engineering plans (used by /import-plan). No dependencies.
// Never changes the source documents, and never overwrites an existing plan.
//   inventory <dir>             compact list of all source tasks, graph problems, critical path
//   generate  <dir> <grouping>  writes plans, source-mapping.md and migration-report.md
//   validate  <dir>             compares source, plans and mapping; exit code 1 on a difference
// Expected task form: "### ABC-001 · Title", a table with the columns Status, Priority, Size, Gate, Findings,
// Depends on, and "- **Name:** text" fields. Another form: see step 2 of /import-plan.
import { existsSync, mkdirSync, readdirSync, readFileSync, writeFileSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { dirname, join, relative, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const OUT = process.env.ENGINEERING_DIR ?? join(ROOT, 'docs/engineering');
const PLANS = join(OUT, 'plans');
const MIGRATION = join(OUT, 'migration');
const EXPECTED = ['00-overview.md', '01-priority-matrix.md', '02-implementation-phases.md', '03-engineering-backlog.md',
  '04-testing-strategy.md', '05-acceptance-criteria.md', '06-dependency-map.md'];
const HEADING = /^### ([A-Z]+-\d+) · (.+)$/;
const LEVEL = { 'Unit tests': ['unit', 'here'], 'Integration tests': ['integration', 'CI'], 'End-to-end tests': ['e2e or manual', 'CI, staging or device'] };

const read = (p) => readFileSync(p, 'utf8').replace(/\r\n/g, '\n');
const cells = (l) => l.split(/(?<!\\)\|/).slice(1, -1).map((c) => c.trim());
const cell = (s) => s.replace(/(?<!\\)\|/g, '\\|');
const plain = (s) => s.replace(/\[([^\]]+)\]\([^)]*\)/g, '$1');
const none = (s) => !s || /^(None|No change|Not applicable)[^;:]{0,40}\.?$/.test(s);
const slug = (h) => h.trim().toLowerCase().replace(/[^\p{L}\p{N}_\- ]/gu, '').replace(/ /g, '-');
const table = (head, rows) => `| ${head.join(' | ')} |\n|${' --- |'.repeat(head.length)}\n${rows.map((r) => `| ${r.map(cell).join(' | ')} |\n`).join('')}`;

function source(dir) {
  const abs = resolve(dir);
  if (!existsSync(abs)) throw new Error(`Folder not found: ${dir}`);
  const files = readdirSync(abs).filter((f) => f.endsWith('.md')).sort();
  const tasks = [];
  const decisions = {};
  for (const file of files) {
    let task = null;
    let phase = '';
    let part = '';
    let name = null;
    for (const line of read(join(abs, file)).split('\n')) {
      const h = line.match(HEADING);
      if (h) {
        task = { id: h[1], title: h[2], file, phase, anchor: slug(line.slice(4)), f: {}, lists: {} };
        tasks.push(task);
        name = null;
      } else if (/^#{1,3} /.test(line)) {
        task = null;
        part = line;
        if (/^## Phase \d+/.test(line)) phase = line.match(/\d+/)[0];
      } else if (task) {
        const field = line.match(/^- \*\*(.+?):\*\* ?(.*)$/);
        const item = line.match(/^ {2}- (.+)$/);
        if (field) { [, name] = field; task.f[name] = field[2]; } else if (item && name) (task.lists[name] ??= []).push(item[1]);
        else if (line.startsWith('| ') && !task.status && !/^\| (Status|---)/.test(line)) {
          const [status, priority, size, gate, findings, dep] = cells(line);
          Object.assign(task, { status, priority, size, gate, findings, deps: [...dep.matchAll(/\[([A-Z]+-\d+)\]\(#/g)].map((m) => m[1]),
            decisions: [...dep.matchAll(/\[(DEC-\d+)\]/g)].map((m) => m[1]) });
        }
      } else if (/^\| DEC-\d+ \|/.test(line) && /^## Decisions taken|^## Open decisions/.test(part)) {
        const c = cells(line).map(plain);
        decisions[c[0]] = part.includes('taken') ? { taken: true, question: c[1], answer: c[2], state: c[3] } : { taken: false, who: c[1], question: c[2], fallback: c[3] };
      }
    }
  }
  return { dir: relative(ROOT, abs).replace(/\\/g, '/'), files, missing: EXPECTED.filter((f) => !files.includes(f)), tasks, decisions };
}

function graph(s) {
  const by = new Map(s.tasks.map((t) => [t.id, t]));
  const count = (f) => s.tasks.reduce((m, t) => m.set(f(t), (m.get(f(t)) ?? 0) + 1), new Map());
  const repeated = (f) => [...count(f)].filter(([, n]) => n > 1).map(([k]) => k);
  const unknown = s.tasks.flatMap((t) => (t.deps ?? []).filter((d) => !by.has(d)).map((d) => `${t.id} -> ${d}`));
  const state = {};
  const cycles = [];
  const chain = {};
  const visit = (id, path) => {
    if (state[id] === 2) return chain[id];
    if (state[id] === 1) { cycles.push([...path.slice(path.indexOf(id)), id].join(' -> ')); return []; }
    state[id] = 1;
    const best = (by.get(id)?.deps ?? []).filter((d) => by.has(d)).map((d) => visit(d, [...path, id])).reduce((a, b) => (b.length > a.length ? b : a), []);
    state[id] = 2;
    return (chain[id] = [...best, id]);
  };
  s.tasks.forEach((t) => visit(t.id, []));
  const before = (id, seen = new Set()) => { for (const d of by.get(id)?.deps ?? []) if (!seen.has(d)) { seen.add(d); before(d, seen); } return seen; };
  const after = (id) => s.tasks.filter((t) => before(t.id).has(id)).length;
  const mentions = s.tasks.flatMap((t) => {
    const known = before(t.id);
    const text = Object.entries(t.f).filter(([k]) => k !== 'Problem').map(([, v]) => v).join(' ');
    return [...new Set(text.match(/[A-Z]+-\d{3}\b/g) ?? [])].filter((x) => by.has(x) && x !== t.id && !known.has(x) && !before(x).has(t.id)).map((x) => [t.id, x]);
  });
  const required = ['Problem', 'Existing implementation', 'Expected implementation', 'Affected files'];
  return {
    by, unknown, cycles, mentions, before,
    repeatedIds: repeated((t) => t.id), repeatedTitles: repeated((t) => t.title.toLowerCase()),
    incomplete: s.tasks.filter((t) => !t.priority || required.some((r) => !t.f[r]) || !t.lists['Acceptance criteria']?.length).map((t) => t.id),
    blocked: s.tasks.filter((t) => /^BLOCKED/.test(t.status ?? '')),
    free: s.tasks.filter((t) => !t.deps?.length),
    shared: s.tasks.map((t) => [t.id, after(t.id)]).filter(([, n]) => n > 2).sort((a, b) => b[1] - a[1]),
    critical: Object.values(chain).reduce((a, b) => (b.length > a.length ? b : a), []),
    phase: s.tasks.flatMap((t) => (t.deps ?? []).filter((d) => Number(by.get(d)?.phase) > Number(t.phase)).map((d) => `${t.id} (phase ${t.phase}) needs ${d} (phase ${by.get(d).phase})`)),
    gate: s.tasks.flatMap((t) => (t.deps ?? []).filter((d) => by.get(d)?.gate > t.gate).map((d) => `${t.id} (${t.gate}) needs ${d} (${by.get(d).gate})`)),
  };
}

function inventory(s) {
  const g = graph(s);
  console.log(`Files: ${s.files.join(', ')}\nMissing: ${s.missing.join(', ') || 'none'}\nTasks: ${s.tasks.length}`);
  console.log('ID | phase | priority size gate | domain | title | after | decisions | status');
  for (const t of s.tasks) console.log([t.id, t.phase, `${t.priority} ${t.size} ${t.gate}`, t.f['Business domain'], t.title, t.deps?.join(' ') || '-', t.decisions?.join(' ') || '-', t.status].join(' | '));
  for (const k of ['repeatedIds', 'repeatedTitles', 'incomplete', 'unknown', 'cycles', 'phase', 'gate']) console.log(`${k}: ${g[k].join('; ') || 'none'}`);
  console.log(`mentioned, but not a declared dependency: ${g.mentions.map((m) => m.join(' mentions ')).join('; ') || 'none'}`);
  console.log(`critical path: ${g.critical.join(' -> ')}\nshared by most: ${g.shared.slice(0, 10).map(([i, n]) => `${i} (${n})`).join(', ')}`);
}

function planned() {
  if (!existsSync(PLANS)) return [];
  return readdirSync(PLANS).filter((f) => /^EP-\d+-.+\.md$/.test(f)).sort().flatMap((file) => {
    const text = read(join(PLANS, file));
    const plan = text.match(/^- ID: (\S+)/m)?.[1];
    return text.split(/^### (?=EP-)/m).slice(1).map((x) => x.split(/^## /m)[0]).map((b) => ({ file, plan, planTitle: text.match(/^# \S+ - (.+)$/m)?.[1], id: b.match(/^\S+/)[0], title: b.match(/· (.+)/)?.[1],
      source: b.match(/^- Source: \[?([A-Z]+-\d+)/m)?.[1], priority: b.match(/^- Priority: (\S+)/m)?.[1], criteria: (b.match(/^\s*- \[[ xX]\]/gm) ?? []).length,
      deps: b.match(/^- Depends on: (.*)$/m)?.[1].match(/EP-\d+-T\d+/g) ?? [] }));
  });
}

function generate(s, groupingFile) {
  const g = graph(s);
  const groups = JSON.parse(read(resolve(groupingFile)));
  if (g.repeatedIds.length || g.unknown.length || g.cycles.length) throw new Error('Repeated IDs, unknown dependencies or cycles: solve them with the user first.');
  const old = planned();
  const first = Math.max(0, ...old.map((o) => Number(o.plan.match(/\d+/)[0]))) + 1;
  const dest = new Map(old.filter((o) => o.source).map((o) => [o.source, o.id]));
  const problems = [];
  const ambiguous = new Map(Object.entries(groups.ambiguous ?? {}));
  groups.plans.forEach((p, i) => {
    p.id = `EP-${String(first + i).padStart(3, '0')}`;
    p.tasks.forEach((t, k) => {
      if (!g.by.has(t)) problems.push(`${t} is not in the source`);
      if (dest.has(t)) problems.push(`${t} is planned twice (${dest.get(t)})`);
      dest.set(t, `${p.id}-T${String(k + 1).padStart(2, '0')}`);
    });
  });
  for (const t of s.tasks) if (!dest.has(t.id)) problems.push(`${t.id} has no plan`);
  if (problems.length) throw new Error(problems.join('\n'));

  const back = `../../${relative(join(ROOT, 'docs'), resolve(s.dir)).replace(/\\/g, '/')}`;
  const moved = (x) => x.replace(/\]\(#/g, `](${back}/${s.tasks[0].file}#`).replace(/\]\((?!https?:|\.\.\/\.\.\/)([^)#]+\.md)/g, `](${back}/$1`);
  const link = (t) => `[${t.id}](${back}/${t.file}#${t.anchor})`;
  const today = process.env.IMPORT_DATE ?? new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' });
  const base = execFileSync('git', ['-C', ROOT, 'rev-parse', '--short', 'HEAD'], { encoding: 'utf8' }).trim();
  const planOf = (task) => dest.get(task).replace(/-T\d+$/, '');
  for (const p of groups.plans) for (const t of p.tasks) for (const d of g.by.get(t).deps) if (planOf(d) > p.id) problems.push(`${t} in ${p.id} needs ${d} in the later ${planOf(d)}`);
  if (problems.length) throw new Error(problems.join('\n'));

  mkdirSync(PLANS, { recursive: true });
  mkdirSync(MIGRATION, { recursive: true });
  for (const p of groups.plans) {
    const list = p.tasks.map((x) => g.by.get(x));
    const each = (name) => list.filter((t) => !none(t.f[name])).map((t) => `- **${dest.get(t.id)}:** ${moved(t.f[name])}`).join('\n') || 'None.';
    const needs = [...new Set(list.flatMap((t) => t.deps.map(planOf)))].filter((x) => x !== p.id).sort();
    const decided = [...new Set(list.flatMap((t) => t.decisions))].sort();
    const taken = decided.filter((x) => s.decisions[x]?.taken);
    const waiting = list.filter((t) => /^BLOCKED/.test(t.status));
    const refs = g.mentions.filter(([a]) => p.tasks.includes(a));
    const tests = list.flatMap((t) => Object.entries(LEVEL).flatMap(([name, [level, runs]]) => (t.lists[name] ?? []).map((x) => [moved(x), level, dest.get(t.id), runs])));
    const text = `# ${p.id} - ${p.title}

## Metadata

- ID: ${p.id}
- Status: DRAFT
- Created: ${today}
- Updated: ${today}
- Source: import of ${s.dir} (${p.tasks.join(', ')})
- Base commit: ${base}
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

${p.objective}

Out of scope: ${p.outOfScope}

## 2. Business Requirements

${table(['ID', 'Requirement', 'Source'], list.map((t, i) => [`BRQ${i + 1}`, t.title, `${link(t)}: ${t.findings}`]))}
## 3. Existing Implementation

Taken from the source, not checked again during the import.

${table(['Fact', 'Evidence', 'Label'], list.map((t) => [moved(t.f['Existing implementation']), t.id, 'OBSERVED']))}
## 4. Gap Analysis

${table(['Requirement', 'Problem today'], list.map((t, i) => [`BRQ${i + 1}`, moved(t.f.Problem)]))}
## 5. Proposed Solution

${p.solution}

- **Needs these plans first:** ${needs.map((x) => `${x} (${[...new Set(list.flatMap((t) => t.deps.filter((d) => planOf(d) === x).map((d) => dest.get(d))))].join(', ')})`).join('; ') || 'none'}
- **Why these tasks belong together:** ${p.why}
${taken.length ? `\nDecisions that apply:\n\n${table(['ID', 'Decision', 'State'], taken.map((x) => [x, s.decisions[x].answer, s.decisions[x].state]))}` : ''}${refs.length ? `\nTasks that the text mentions without a declared dependency:\n\n${table(['Task', 'Mentions', 'Planned as'], refs.map(([a, b]) => [dest.get(a), b, dest.get(b)]))}` : ''}
## 6. Technical Design

### Architecture

${each('Affected modules')}

### Database changes

${each('Database migration')}

### API changes

${each('API contract')}

### Compatibility

${each('Backward compatibility')}

### Transactions, concurrency and failure

${each('Failure scenarios')}

### Security

${each('Security')}

## 7. Implementation Tasks

${list.map((t) => `### ${dest.get(t.id)} · ${t.title}

- Status: ${/^BLOCKED/.test(t.status) ? 'BLOCKED' : 'PENDING'}
- Source: ${link(t)} · ${t.f['Business domain']} · size ${t.size} · gate ${t.gate}
- Priority: ${t.priority}
- Depends on: ${t.deps.map((d) => dest.get(d)).join(', ') || '-'}${/^BLOCKED/.test(t.status) ? `\n- Blocked by: ${t.status.match(/DEC-\d+/g).join(', ')}, see section 9` : ''}
- Files: ${t.f['Affected files']}
- Description: ${moved(t.f.Problem)}
- Implementation: ${moved(t.f['Expected implementation'])}
- Tests: ${tests.filter((x) => x[2] === dest.get(t.id)).map((x) => x[0].match(/`(TC-[^`]+)`/)?.[1]).join(', ') || 'None; review of the result'}${Object.keys(LEVEL).some((k) => t.lists[k]) ? ' (section 8)' : ''}
- Acceptance criteria:
${t.lists['Acceptance criteria'].map((a, i) => `  - [ ] ${dest.get(t.id)}-AC${i + 1}: ${moved(a.replace(/^`(AC-[^`]+)` /, ''))}`).join('\n')}
`).join('\n')}
## 8. Testing Strategy

General rules: ${s.files.includes('04-testing-strategy.md') ? `[04-testing-strategy.md](${back}/04-testing-strategy.md)` : 'the project standards'}. Test IDs come from the source.

${tests.length ? table(['Scenario', 'Level', 'Task', 'Runs'], tests) : 'No automated tests: the tasks change documents or need a drill. The review checks the result.\n'}
## 9. Risks & Assumptions

${table(['Item', 'Label', 'Effect if wrong', 'Answer needed from'], [
    ['The facts in section 3 are still true in the current code', 'NEEDS_VERIFICATION', 'The design may not fit', '`/verify-plan`'],
    ...(p.risks ?? []).map((r) => [r.item, r.label, r.effect, r.from]),
    ...list.filter((t) => ambiguous.has(t.id)).map((t) => [`${dest.get(t.id)}: ${ambiguous.get(t.id)}`, 'NEEDS_VERIFICATION', 'The task may not be needed, or needs a new design', 'See task']),
    ...waiting.map((t) => { const x = t.status.match(/DEC-\d+/)[0]; const q = s.decisions[x]; return [`${dest.get(t.id)} waits for ${x}: ${q?.question ?? ''}`, 'NEEDS_VERIFICATION', q?.taken ? `Decided for now: ${q.answer}` : `Task stays BLOCKED. Proposed default: ${q?.fallback ?? '-'}`, q?.who ?? q?.state ?? '-']; }),
  ])}
## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: ${waiting.map((t) => `${dest.get(t.id)} (${t.status.match(/DEC-\d+/)[0]})`).join(', ') || '-'}
- Next action: Run \`/verify-plan ${p.id}\`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and \`api/openapi.yaml\` match the code
- Accepted by: -
`;
    p.file = `${p.id}-${p.slug}.md`;
    writeFileSync(join(PLANS, p.file), text, { encoding: 'utf8', flag: 'wx' });
  }

  const all = planned();
  const src = (t) => `[${t.id}](../${back.slice(3)}/${t.file}#${t.anchor})`;
  const fileOf = Object.fromEntries(all.map((x) => [x.plan, x.file]));
  const planLink = (id) => `[${id}](../plans/${fileOf[id]})`;
  writeFileSync(join(MIGRATION, 'source-mapping.md'), `# Source mapping

Original task → execution plan → implementation task. Written by \`/import-plan\` on ${today} from \`${s.dir}\`.

Progress is recorded only in the plan. The columns priority, gate and status show the source at the time of the import.

${table(['Original task', 'Title', 'Priority', 'Gate', 'Source status', 'Plan', 'Implementation task'], s.tasks.map((t) => [src(t), t.title, t.priority, t.gate, t.status, planLink(planOf(t.id)), dest.get(t.id)]))}`);

  const lines = (list, empty = 'None.') => (list.length ? list.map((x) => `- ${x}`).join('\n') : empty);
  const needsOf = (p) => [...new Set(p.tasks.flatMap((t) => g.by.get(t).deps.map(planOf)))].filter((x) => x !== p.id).sort();
  const blockedOpen = g.blocked.map((t) => t.id);
  writeFileSync(join(MIGRATION, 'migration-report.md'), `# Migration report

Import of \`${s.dir}\` on ${today}, commit \`${base}\`. All plans are \`DRAFT\` and \`NOT_VERIFIED\`. No task was implemented, and no source document was changed.

## Numbers

| | |
| --- | --- |
| Source documents read | ${s.files.length} |
| Expected documents missing | ${s.missing.join(', ') || 'none'} |
| Tasks discovered | ${s.tasks.length} |
| Tasks imported | ${s.tasks.filter((t) => dest.has(t.id)).length} |
| Duplicated tasks | ${g.repeatedIds.length + g.repeatedTitles.length} |
| Incomplete tasks | ${g.incomplete.length} |
| Ambiguous tasks | ${ambiguous.size} |
| Blocked tasks | ${blockedOpen.length} |
| Generated plans | ${groups.plans.length} |

Documents: ${s.files.map((f) => `\`${f}\``).join(', ')}.

## Generated plans, in the recommended order

${table(['Plan', 'Title', 'Tasks', 'Gates', 'Blocked', 'After'], groups.plans.map((p) => [planLink(p.id), p.title, p.tasks.join(', '), [...new Set(p.tasks.map((t) => g.by.get(t).gate))].sort().join(', '), p.tasks.filter((t) => blockedOpen.includes(t)).join(', ') || '–', needsOf(p).join(', ') || '–']))}
"After" names plans that hold a needed task. Usually single tasks are needed, not the whole plan; the plan names them.

${groups.orderNotes}

## Dependencies

- **Circular dependencies:** ${g.cycles.join('; ') || 'none'}
- **Unknown dependencies:** ${g.unknown.join('; ') || 'none'}
- **Tasks without a dependency:** ${g.free.length}
- **Tasks with a dependency:** ${s.tasks.length - g.free.length}
- **Critical path:** ${g.critical.map((x) => `${x} (${dest.get(x)})`).join(' → ')}
- **Needed by most tasks:** ${g.shared.slice(0, 8).map(([x, n]) => `${x} (${n})`).join(', ')}

**Phase order corrected.** These tasks need a task of a later source phase. The plan order follows the dependency:

${lines(g.phase)}

**Gate conflicts.** A task needs a task with a later gate:

${lines(g.gate)}

**Possible missing dependencies.** The text mentions another task, but declares no dependency. The import added none; \`/verify-plan\` has to decide:

${lines(g.mentions.map(([a, b]) => `${a} (${dest.get(a)}) mentions ${b} (${dest.get(b)})`))}

## Duplicated, conflicting and ambiguous tasks

${lines([...g.repeatedIds.map((x) => `ID used twice: ${x}`), ...g.repeatedTitles.map((x) => `Title used twice: ${x}`)], 'No ID or title is used twice.')}

${groups.overlapNotes}

${table(['Ambiguous task', 'Reason'], [...ambiguous].map(([k, v]) => [`${k} (${dest.get(k)})`, v]))}
## Blocked tasks

${table(['Decision', 'Waiting for', 'Tasks'], [...new Set(g.blocked.flatMap((t) => t.status.match(/DEC-\d+/g)))].sort().map((x) => [`${x}: ${s.decisions[x]?.question ?? ''}`, s.decisions[x]?.who ?? s.decisions[x]?.state ?? '-', g.blocked.filter((t) => t.status.includes(x)).map((t) => `${t.id} (${dest.get(t.id)})`).join(', ')]))}
## Unresolved assumptions

${lines(groups.assumptions)}

## Next step

Review the plans, then verify them one by one, starting with \`/verify-plan ${groups.plans[0].id}\`. The source keeps the original description; the plan holds progress.
`);
  console.log(`${groups.plans.length} plans, ${s.tasks.length} tasks. Now run: validate ${s.dir}`);
}

function validate(s) {
  const g = graph(s);
  const all = planned();
  const e = [];
  const mapping = existsSync(join(MIGRATION, 'source-mapping.md')) ? read(join(MIGRATION, 'source-mapping.md')) : '';
  const dest = new Map();
  for (const x of all.filter((y) => y.source)) {
    if (dest.has(x.source)) e.push(`${x.source} is in ${dest.get(x.source).id} and ${x.id}`);
    dest.set(x.source, x);
  }
  for (const t of s.tasks) {
    const x = dest.get(t.id);
    if (!x) { e.push(`${t.id} has no plan`); continue; }
    if (x.title !== t.title) e.push(`${t.id}: title differs in ${x.id}`);
    if (x.priority !== t.priority) e.push(`${t.id}: priority ${t.priority} became ${x.priority}`);
    if (x.criteria !== t.lists['Acceptance criteria']?.length) e.push(`${t.id}: number of criteria differs`);
    const want = t.deps.map((d) => dest.get(d)?.id).sort().join();
    if (want !== [...x.deps].sort().join()) e.push(`${t.id}: dependencies differ in ${x.id}`);
    if (!mapping.split('\n').some((l) => l.startsWith(`| [${t.id}]`) && l.includes(x.id))) e.push(`${t.id}: wrong or missing in source-mapping.md`);
  }
  for (const x of dest.keys()) if (!g.by.has(x)) e.push(`${x} is in a plan, but not in the source`);
  const files = [...new Set(all.map((x) => x.file))];
  if (new Set(all.map((x) => x.plan)).size !== files.length) e.push('A plan ID is used twice');
  for (const f of files) {
    try { execFileSync(process.execPath, [join(ROOT, '.claude/scripts/engineering-plan.mjs'), 'check', join(PLANS, f)], { encoding: 'utf8' }); } catch (x) { e.push(`${f}: ${(x.stdout || x.message).trim().replace(/\n/g, ' ')}`); }
  }
  console.log(`${e.length ? 'NOT OK' : 'OK'}: ${s.tasks.length} source tasks, ${dest.size} mapped, ${files.length} plans`);
  e.forEach((x) => console.log(`- ${x}`));
  process.exitCode = e.length ? 1 : 0;
}

try {
  const [command, dir, grouping] = process.argv.slice(2);
  if (!['inventory', 'generate', 'validate'].includes(command) || !dir) throw new Error('Commands: inventory <dir> | generate <dir> <grouping.json> | validate <dir>');
  const s = source(dir);
  if (!s.tasks.length) throw new Error(`No task of the form "### ABC-001 · Title" in ${s.dir}. Files: ${s.files.join(', ') || 'none'}`);
  if (command === 'inventory') inventory(s);
  else if (command === 'generate') generate(s, grouping ?? join(MIGRATION, 'grouping.json'));
  else validate(s);
} catch (error) {
  console.error(error.message);
  process.exitCode = 2;
}
