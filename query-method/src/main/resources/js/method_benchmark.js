/**
 * Benchmark: GET vs POST vs QUERY on /api/v1/products/search
 *
 * Fairness rules built into this script
 *  - Same service, same filter, same paging for every method (setup() verifies identical response bodies).
 *  - Methods run one after another, never at the same time, so they do not compete for CPU.
 *  - A warm-up phase exercises every method and workload first and is excluded from the results.
 *  - Two measured rounds: GET,POST,QUERY then QUERY,POST,GET, to cancel order and drift bias.
 *  - Request bodies and URLs are built once, so the load generator does almost no work per iteration.
 *
 * Run (closed loop, finds capacity):
 *   k6 run k6-method-benchmark.js
 * Run (open loop, fixed rate, compares latency without queueing; pick RATE below ~50% of capacity):
 *   k6 run -e MODE=open -e RATE=400 k6-method-benchmark.js
 *
 * Environment variables (all optional):
 *   BASE_URL  http://localhost:8080     MODE     closed | open
 *   VUS       16                        RATE     requests/second per scenario (open mode)
 *   DURATION  15   seconds per method per workload per round
 *   WARMUP    45   seconds of warm-up
 *   DEEP_PAGE 200  page index used by the deep-paging workload (needs a large dataset)
 *
 * Total run time = WARMUP + 30 x (DURATION + 5) + 5 seconds, about 11 minutes with the defaults.
 */
import http from 'k6/http';
import {check, fail} from 'k6';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const PATH = '/api/v1/products/search';
const MODE = (__ENV.MODE || 'closed').toLowerCase();
const VUS = parseInt(__ENV.VUS || '16', 10);
const RATE = parseInt(__ENV.RATE || '400', 10);
const DURATION_S = parseInt(__ENV.DURATION || '15', 10);
const WARMUP_S = parseInt(__ENV.WARMUP || '45', 10);
const DEEP_PAGE = parseInt(__ENV.DEEP_PAGE || '200', 10);
const GAP_S = 5;

const METHODS = ['GET', 'POST', 'QUERY'];
const ROUNDS = [['GET', 'POST', 'QUERY'], ['QUERY', 'POST', 'GET']];

/* ---------- workloads: identical input for every method ---------- */

const ALL_TAGS = ['new', 'sale', 'popular', 'premium', 'eco', 'limited'];
const MANY_TAGS = ALL_TAGS.concat(Array.from({length: 14}, (_, i) => `tag${i}`)); // 20 = validation limit

const WORKLOADS = {
    w1_small: {filter: {category: 'books'}, page: 0, size: 10},
    w2_medium: {
        filter: {category: 'toys', minPrice: 20, maxPrice: 300, inStock: true, tags: ['sale', 'new']},
        page: 0,
        size: 20
    },
    w3_heavy: {filter: {keyword: 'item', minPrice: 5, maxPrice: 500, tags: MANY_TAGS}, page: 0, size: 50},
    w4_deep: {filter: {category: 'electronics'}, page: DEEP_PAGE, size: 20},
    w5_fullscan: {filter: {}, page: 0, size: 50},
};

function toQuery(filter, page, size) {
    const parts = [];
    for (const [k, v] of Object.entries(filter)) {
        if (Array.isArray(v)) v.forEach((x) => parts.push(`${k}=${encodeURIComponent(x)}`));
        else parts.push(`${k}=${encodeURIComponent(v)}`);
    }
    parts.push(`page=${page}`, `size=${size}`);
    return parts.join('&');
}

const PREBUILT = {};
for (const [name, w] of Object.entries(WORKLOADS)) {
    const body = JSON.stringify(w.filter);
    const paging = `${BASE}${PATH}?page=${w.page}&size=${w.size}`;
    PREBUILT[name] = {
        GET: {url: `${BASE}${PATH}?${toQuery(w.filter, w.page, w.size)}`, body: null},
        POST: {url: paging, body},
        QUERY: {url: paging, body},
    };
}

const GET_HEADERS = {Accept: 'application/json'};
const JSON_HEADERS = {'Content-Type': 'application/json', Accept: 'application/json'};

function call(method, workload, tags) {
    const r = PREBUILT[workload][method];
    return http.request(method, r.url, r.body, {
        headers: method === 'GET' ? GET_HEADERS : JSON_HEADERS,
        tags,
    });
}

/* ---------- scenarios ---------- */

function scenario(exec, env, startS, durationS, tags, forceClosed) {
    const base = {exec, env, tags, startTime: `${startS}s`, gracefulStop: '5s'};
    if (MODE === 'open' && !forceClosed) {
        return {
            ...base, executor: 'constant-arrival-rate', rate: RATE, timeUnit: '1s',
            duration: `${durationS}s`, preAllocatedVUs: VUS, maxVUs: VUS * 4,
        };
    }
    return {...base, executor: 'constant-vus', vus: VUS, duration: `${durationS}s`};
}

const scenarios = {warmup: scenario('warmup', {}, 0, WARMUP_S, {phase: 'warmup'}, true)};
let t = WARMUP_S + GAP_S;
ROUNDS.forEach((order, ri) => {
    Object.keys(WORKLOADS).forEach((w) => {
        order.forEach((m) => {
            scenarios[`r${ri + 1}_${w}_${m}`] = scenario(
                'measured', {METHOD: m, WORKLOAD: w}, t, DURATION_S,
                {phase: 'measured', workload: w, round: `r${ri + 1}`}, false);
            t += DURATION_S + GAP_S;
        });
    });
});

// Declaring a threshold on a tagged metric is what makes k6 keep a sub-metric for it.
const thresholds = {
    checks: ['rate>0.999'],
    'http_req_failed{phase:measured}': ['rate<0.01'],
};
for (const w of Object.keys(WORKLOADS)) {
    for (const m of METHODS) {
        thresholds[`http_req_duration{method:${m},workload:${w},phase:measured}`] = ['max>=0'];
        thresholds[`http_reqs{method:${m},workload:${w},phase:measured}`] = ['count>=0'];
        thresholds[`http_req_failed{method:${m},workload:${w},phase:measured}`] = ['rate>=0'];
        ROUNDS.forEach((_, ri) => {
            thresholds[`http_req_duration{method:${m},workload:${w},round:r${ri + 1}}`] = ['max>=0'];
        });
    }
}

export const options = {
    scenarios,
    thresholds,
    summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
    discardResponseBodies: true,
    noConnectionReuse: false,
};

/* ---------- test code ---------- */

export function setup() {
    // setup() needs the bodies, so ask for them explicitly
    for (const w of Object.keys(WORKLOADS)) {
        const bodies = METHODS.map((m) => {
            const r = PREBUILT[w][m];
            const res = http.request(m, r.url, r.body, {
                headers: m === 'GET' ? GET_HEADERS : JSON_HEADERS,
                tags: {phase: 'setup'},
                responseType: 'text',
            });
            if (res.status !== 200) fail(`${m} ${w} returned ${res.status}: ${String(res.body).slice(0, 200)}`);
            return res.body;
        });
        if (bodies[0] !== bodies[1] || bodies[1] !== bodies[2]) {
            fail(`Responses differ between methods for ${w}; the comparison would not be like for like.`);
        }
    }
}

export function warmup() {
    const names = Object.keys(WORKLOADS);
    const w = names[Math.floor(Math.random() * names.length)];
    const m = METHODS[Math.floor(Math.random() * METHODS.length)];
    call(m, w, {phase: 'warmup'});
}

export function measured() {
    const res = call(__ENV.METHOD, __ENV.WORKLOAD, {});
    check(res, {'status is 200': (r) => r.status === 200});
}

/* ---------- reporting ---------- */

function parseKey(key) {
    const i = key.indexOf('{');
    if (i < 0) return null;
    const tags = {};
    key.slice(i + 1, -1).split(',').forEach((p) => {
        const [k, ...v] = p.split(':');
        tags[k] = v.join(':');
    });
    return {name: key.slice(0, i), tags};
}

function find(metrics, name, want) {
    const wantKeys = Object.keys(want);
    for (const key of Object.keys(metrics)) {
        const p = parseKey(key);
        if (!p || p.name !== name) continue;
        if (Object.keys(p.tags).length !== wantKeys.length) continue;
        if (wantKeys.every((k) => p.tags[k] === want[k])) return metrics[key];
    }
    return undefined;
}

function table(rows) {
    const widths = rows[0].map((_, i) => Math.max(...rows.map((r) => String(r[i]).length)));
    return rows.map((r) => r.map((c, i) => String(c).padEnd(widths[i])).join('  ')).join('\n');
}

const num = (v, d = 2) => (typeof v === 'number' && !Number.isNaN(v) ? v.toFixed(d) : '-');
const pct = (a, b) => (typeof a === 'number' && typeof b === 'number' && b !== 0
    ? `${(((a - b) / b) * 100).toFixed(1)}%` : '-');

export function handleSummary(data) {
    const M = data.metrics;
    const measuredSeconds = DURATION_S * ROUNDS.length;
    const rows = [['workload', 'method', 'req/s', 'avg ms', 'p50', 'p95', 'p99', 'max', 'err %', 'p50 r1', 'p50 r2']];
    const stats = {};

    for (const w of Object.keys(WORKLOADS)) {
        for (const m of METHODS) {
            const base = {method: m, workload: w};
            const dur = find(M, 'http_req_duration', {...base, phase: 'measured'});
            const reqs = find(M, 'http_reqs', {...base, phase: 'measured'});
            const failed = find(M, 'http_req_failed', {...base, phase: 'measured'});
            const r1 = find(M, 'http_req_duration', {...base, round: 'r1'});
            const r2 = find(M, 'http_req_duration', {...base, round: 'r2'});
            if (!dur || !reqs) continue;

            const s = {
                rps: reqs.values.count / measuredSeconds,
                avg: dur.values.avg, p50: dur.values.med, p95: dur.values['p(95)'],
                p99: dur.values['p(99)'], max: dur.values.max,
                err: failed ? failed.values.rate * 100 : NaN,
                r1: r1 ? r1.values.med : NaN, r2: r2 ? r2.values.med : NaN,
            };
            stats[`${w}|${m}`] = s;
            rows.push([w, m, num(s.rps, 0), num(s.avg), num(s.p50), num(s.p95), num(s.p99), num(s.max),
                num(s.err, 2), num(s.r1), num(s.r2)]);
        }
    }

    const rel = [['workload', 'QUERY vs POST p50', 'QUERY vs POST req/s', 'GET vs POST p50', 'GET vs POST req/s']];
    for (const w of Object.keys(WORKLOADS)) {
        const g = stats[`${w}|GET`];
        const p = stats[`${w}|POST`];
        const q = stats[`${w}|QUERY`];
        if (!g || !p || !q) continue;
        rel.push([w, pct(q.p50, p.p50), pct(q.rps, p.rps), pct(g.p50, p.p50), pct(g.rps, p.rps)]);
    }

    const header = MODE === 'open'
        ? `open loop, ${RATE} req/s per scenario, ${DURATION_S}s x ${ROUNDS.length} rounds`
        : `closed loop, ${VUS} VUs, ${DURATION_S}s x ${ROUNDS.length} rounds`;

    const text = [
        '', `Benchmark results (${header})`, '',
        table(rows), '',
        'Relative to POST (negative latency % = faster, positive req/s % = faster)', '',
        table(rel), '',
        'Reading guide: a difference counts only if it points the same way in p50 r1 and p50 r2',
        'and is larger than the spread between those two rounds. Smaller gaps are noise.', '',
    ].join('\n');

    return {
        stdout: text,
        'results.csv': rows.map((r) => r.join(',')).join('\n'),
        'summary.json': JSON.stringify(data, null, 2),
    };
}