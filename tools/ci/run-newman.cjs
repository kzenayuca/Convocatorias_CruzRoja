'use strict';

const fs = require('node:fs');
const path = require('node:path');
const newman = require('newman');
const root = path.resolve(__dirname, '../..');
const output = path.join(root, 'backend/target/postman');
const modules = ['Membresia', 'Administracion', 'Operaciones', 'Comunicaciones'];

function countRequests(items) {
  return items.reduce((n, item) => n + (item.item ? countRequests(item.item) : Number(Boolean(item.request))), 0);
}

function complete(summary, expected) {
  const executions = summary?.run?.executions ?? [];
  return expected > 0 && !summary?.run?.failures?.length &&
    executions.length === expected &&
    executions.every(e => e.response && e.assertions?.length &&
      e.assertions.every(a => !a.skipped && !a.error));
}

async function main() {
  const baseUrl = process.argv[2];
  // The Python helper additionally verifies the Docker database ownership.
  if (!/^http:\/\/127\.0\.0\.1:[1-9]\d{0,4}\/api\/v1$/.test(baseUrl)) {
    throw new Error('Newman solo acepta la API temporal de loopback del build.');
  }
  fs.mkdirSync(output, { recursive: true });
  const failures = [];
  for (const name of modules) {
    const collection = JSON.parse(fs.readFileSync(path.join(root, `docs/api/jwt/${name}.postman_collection.json`)));
    const report = path.join(output, `${name.toLowerCase()}.xml`);
    fs.rmSync(report, { force: true });
    const result = await new Promise(resolve => {
      newman.run({
        collection,
        environment: path.join(root, 'docs/api/jwt/Convocatorias_JWT_local.postman_environment.json'),
        envVar: [{ key: 'baseUrl', value: baseUrl }, { key: 'allowWrites', value: 'true' }],
        reporters: ['cli', 'junit'],
        reporter: { junit: { export: report } },
        timeout: 120000,
        timeoutRequest: 15000,
        timeoutScript: 30000
      }, (error, summary) => resolve({ error, summary }));
    });
    const invalid = result.error || !complete(result.summary, countRequests(collection.item)) ||
      !fs.existsSync(report) || fs.statSync(report).size === 0;
    if (invalid) failures.push(name);
  }
  if (failures.length) throw new Error(`Newman incompleto o fallido: ${failures.join(', ')}`);
  console.log('Newman: cuatro colecciones completas y reportes JUnit generados.');
}

module.exports = { countRequests, complete };
if (require.main === module) {
  main().catch(error => { console.error(error.message); process.exitCode = 1; });
}
