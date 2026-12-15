'use strict';
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { complete, countRequests } = require('./run-newman.cjs');

test('counts nested requests, not folders', () => {
  assert.equal(countRequests([{ request: {} }, { item: [{ request: {} }] }, {}]), 2);
});

test('rejects absent, empty, partial, skipped and failing evidence', () => {
  const good = { response: { code: 200 }, assertions: [{ assertion: 'status' }] };
  for (const run of [
    undefined, { executions: [] }, { executions: [good] },
    { executions: [good, { ...good, assertions: [] }] },
    { executions: [good, { ...good, assertions: [{ skipped: true }] }] },
    { executions: [good, { ...good, assertions: [{ error: {} }] }] },
    { executions: [good, { assertions: good.assertions }] },
    { executions: [good, good], failures: [{}] }
  ]) assert.equal(complete({ run }, 2), false);
  assert.equal(complete({ run: { executions: [good, good], failures: [] } }, 2), true);
  assert.equal(complete({ run: { executions: [] } }, 0), false);
});
