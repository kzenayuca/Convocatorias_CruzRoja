'use strict';
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = name => fs.readFileSync(path.join(__dirname, '../postman', name), 'utf8');

async function prepare(targets) {
  const values = new Map([['baseUrl', 'http://127.0.0.1:8080/api/v1'], ['allowWrites', 'true']]);
  const recovery = new Map();
  const failures = [];
  const variables = map => ({
    get: key => map.get(key), set: (key, value) => map.set(key, value),
    unset: key => map.delete(key), replaceIn: value => value
  });
  let writes = 0;
  const sandbox = {
    scenario: { id: 'regression', role: 'none', snapshot: 'targets', writes: true, given: 'snapshot' },
    pm: {
      variables: variables(values), collectionVariables: variables(recovery),
      execution: { skipRequest() {} },
      test(name, assertion) { try { assertion(); } catch (error) { failures.push(error.message); } },
      expect: value => ({ to: { eql: expected => assert.equal(value, expected) } })
    },
    console: { info() {} }
  };
  vm.createContext(sandbox);
  vm.runInContext(source('common.js'), sandbox);
  sandbox.readTargets = () => targets;
  sandbox.countWrite = () => { writes++; };
  vm.runInContext(`authorized = async (role, method) => {
    if (method !== 'GET') countWrite();
    return { json: () => readTargets() };
  };`, sandbox);
  await vm.runInContext(source('given.js'), sandbox);
  return { ready: values.get('_bddReady'), journal: JSON.parse(recovery.get('bddRecovery') || '[]'), failures, writes };
}

test('null or invalid targets are rejected BEFORE snapshot, writes and cleanup', async () => {
  for (const value of [null, 0, '', false, -1, 100001, 2.345]) {
    const result = await prepare({ training_hours: 200, graduate_hours: value });
    assert.equal(result.ready, 'false', `accepted invalid target: ${value}`);
    assert.equal(result.journal.length, 0);
    assert.equal(result.writes, 0);
    assert.equal(result.failures.length, 1);
  }
});

test('valid decimal targets retain their exact numeric snapshot', async () => {
  const result = await prepare({ training_hours: 200.25, graduate_hours: 100.5 });
  assert.equal(result.ready, 'true');
  assert.equal(result.failures.length, 0);
  assert.deepEqual(result.journal, [{
    kind: 'targets', id: 'institution', trainingHours: 200.25, graduateHours: 100.5
  }]);
});
