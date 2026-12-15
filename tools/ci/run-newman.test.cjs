'use strict';
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { complete, countRequests } = require('./run-newman.cjs');
const http = require('node:http');
const newman = require('newman');

test('counts nested requests, not folders', () => {
  assert.equal(countRequests([{ request: {} }, { item: [{ request: {} }] }, {}]), 2);
});

test('real Newman: helper requests are not additional scenarios', async () => {
  const server = http.createServer((request, response) => {
    response.writeHead(200, { 'Content-Type': 'application/json' });
    response.end('{"ok":true}');
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  try {
    const url = `http://127.0.0.1:${server.address().port}`;
    const collection = {
      info: { name: 'Runner regression', schema: 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json' },
      item: [{
        id: 'scenario-one', name: 'One scenario, three HTTP requests',
        request: { method: 'GET', url },
        event: [
          { listen: 'prerequest', script: { exec: [`pm.sendRequest('${url}/prepare', () => {});`] } },
          { listen: 'test', script: { exec: [
            "pm.test('main response', () => pm.response.to.have.status(200));",
            `pm.sendRequest('${url}/cleanup', (err, res) => pm.test('cleanup', () => pm.expect(res.code).to.eql(200)));`
          ] } }
        ]
      }]
    };
    const summary = await new Promise((resolve, reject) => newman.run(
      { collection, reporters: [], timeout: 10000 },
      (error, result) => error ? reject(error) : resolve(result)));
    assert.equal(summary.run.failures.length, 0);
    assert.equal(summary.run.stats.requests.total, 3);
    assert.equal(complete(summary, 1), true);
  } finally {
    await new Promise(resolve => server.close(resolve));
  }
});

test('rejects absent, empty, partial, skipped and failing evidence', () => {
  const good = { cursor: { ref: 'one' }, item: { id: 'one' },
    response: { code: 200 }, assertions: [{ assertion: 'status' }] };
  const other = { ...good, cursor: { ref: 'two' }, item: { id: 'two' } };
  const stats = { testScripts: { total: 2, pending: 0, failed: 0 } };
  for (const run of [
    undefined, { executions: [] }, { executions: [good] },
    { executions: [good, { ...good, assertions: [] }] },
    { executions: [good, { ...good, assertions: [{ skipped: true }] }] },
    { executions: [good, { ...good, assertions: [{ error: {} }] }] },
    { executions: [good, { assertions: good.assertions }] },
    { executions: [good, good], failures: [{}] },
    { executions: [good, good] },
    { executions: [good, other], stats: { testScripts: { total: 1 } } },
    { executions: [good, { ...other, requestError: {} }] },
    { executions: [good, { ...other, assertions: [{ skipped: true }] }] },
    { executions: [good, { ...other, assertions: [{ error: {} }] }] }
  ]) assert.equal(complete({ run: { stats, ...run } }, 2), false);
  assert.equal(complete({ run: { stats, executions: [good, other], failures: [] } }, 2), true);
  assert.equal(complete({ run: { stats, executions: [good, other] } }, 2, ['one', 'missing']), false);
  assert.equal(complete({ run: { stats, executions: [good, { ...other, item: good.item }] } }, 2), false);
  assert.equal(complete({ run: { executions: [] } }, 0), false);
});
