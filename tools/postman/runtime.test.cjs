/**
 * Pruebas de compatibilidad del sandbox Newman con un DOBLE HTTP en memoria.
 * No levantan Spring ni PostgreSQL y no acreditan aceptación del backend real.
 * POSTMAN_TOOLS_DIR debe apuntar a una instalación externa de newman y chai.
 */
const { test } = require('node:test');
const assert = require('node:assert/strict');
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const { createRequire } = require('node:module');

const external = process.env.POSTMAN_TOOLS_DIR;
assert.ok(external, 'Configure POSTMAN_TOOLS_DIR; no se instalan dependencias en el repositorio.');
const dependency = createRequire(path.join(path.resolve(external), 'package.json'));
const newman = dependency('newman');
const root = path.resolve(__dirname, '../..');
const output = path.join(root, 'docs/api/jwt');
const load = name => JSON.parse(fs.readFileSync(path.join(output, name), 'utf8'));
const clone = value => JSON.parse(JSON.stringify(value));
const authFeature = 'Feature: Autenticación (AuthController)';
const accountsFeature = 'Feature: Gestión de cuentas y perfil (AccountsController)';
const settingsFeature = 'Feature: Configuración institucional (AdministrationController)';

async function mockApi() {
    const state = {
        phone: '900000001', settings: { training_hours: 50, graduate_hours: 100, updated_at: 'original' },
        requests: [], mutations: 0, failRestorationOnce: false,
    };
    const users = {
        chief: { id: '00000000-0000-0000-0000-000000000003', name: 'Jefatura', email: 'jefatura@demo.pe', role: 'JEFATURA', graduated: false },
        volunteer: { id: '00000000-0000-0000-0000-000000000001', name: 'Voluntario', email: 'voluntario@demo.pe', role: 'VOLUNTARIO', graduated: false },
    };
    const server = http.createServer(async (request, response) => {
        try {
            let raw = '';
            for await (const chunk of request) raw += chunk;
            let body;
            try { body = raw ? JSON.parse(raw) : undefined; } catch (_) { body = undefined; }
            const route = request.url.replace('/api/v1', '').split('?')[0];
            const role = Object.keys(users).find(key => request.headers.authorization === 'Bearer mock.jwt.' + key);
            state.requests.push({ method: request.method, route });
            const reply = (code, value, headers = {}) => {
                response.writeHead(code, { 'Content-Type': 'application/json; charset=utf-8', ...headers });
                response.end(value === undefined ? '' : JSON.stringify(value));
            };
            if (route === '/auth/login') {
                const account = Object.entries(users).find(([, user]) => user.email === body?.email);
                if (!account || body.password !== 'convocatorias')
                    return reply(401, { mensaje: 'Credenciales incorrectas o cuenta no activa.' });
                return reply(200, { accessToken: 'mock.jwt.' + account[0], tokenType: 'Bearer', expiresIn: 900, user: account[1] },
                    { 'Cache-Control': 'no-store' });
            }
            if (!role) return reply(401, { mensaje: 'Inicie sesión para continuar.' });
            if (route === '/auth/me') return reply(200, users[role]);
            if (route === '/auth/logout') return reply(200, { mensaje: 'El token emitido vence al expirar.' });
            if (route === '/users') {
                return role === 'chief' ? reply(200, Object.values(users))
                    : reply(403, { mensaje: 'Solo jefatura puede consultar los datos personales de las cuentas.' });
            }
            if (route === '/profile') return reply(200, { ...users[role], phone: state.phone });
            if (route === '/profile/phone') {
                if (!body?.phone) return reply(400, { mensaje: 'Teléfono requerido.' });
                state.phone = body.phone;
                state.mutations++;
                return reply(200);
            }
            if (route === '/administration') {
                if (role !== 'chief') return reply(403, { mensaje: 'Solo jefatura configura las metas de horas.' });
                if (request.method === 'GET') return reply(200, state.settings);
                const values = [body?.trainingHours, body?.graduateHours];
                if (values.some(value => typeof value !== 'number' || value <= 0 || value > 100000
                    || (String(value).split('.')[1] || '').length > 2)) {
                    return reply(400, { mensaje: 'Meta de horas no válida.' });
                }
                if (state.failRestorationOnce && body.trainingHours === 50 && state.settings.training_hours === 60) {
                    state.failRestorationOnce = false;
                    return reply(500, { mensaje: 'Fallo de restauración simulado.' });
                }
                state.mutations++;
                state.settings = { training_hours: body.trainingHours, graduate_hours: body.graduateHours,
                    updated_at: 'mock-' + state.mutations };
                return reply(200);
            }
            return reply(404, { mensaje: 'Ruta no implementada por el doble HTTP.' });
        } catch (error) {
            response.writeHead(500);
            response.end(JSON.stringify({ mensaje: error.message }));
        }
    });
    await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
    return { state, base: 'http://127.0.0.1:' + server.address().port + '/api/v1',
        close: () => new Promise(resolve => server.close(resolve)) };
}

function run(collection, base, folder, allowWrites = true) {
    const environment = load('Convocatorias_JWT_local.postman_environment.json');
    environment.values.find(item => item.key === 'baseUrl').value = base;
    environment.values.find(item => item.key === 'allowWrites').value = String(allowWrites);
    return new Promise((resolve, reject) => {
        let completedItems = 0;
        const execution = newman.run({ collection: clone(collection), environment, folder, reporters: [],
            timeoutRequest: 5000, timeoutScript: 15000 }, (error, summary) => {
            if (error) reject(error);
            else { summary.completedItems = completedItems; resolve(summary); }
        });
        execution.on('item', () => { completedItems++; });
    });
}

test('los 120 scripts exportados tienen sintaxis JavaScript válida', () => {
    let count = 0;
    for (const filename of fs.readdirSync(output).filter(name => name.endsWith('.postman_collection.json'))) {
        for (const folder of load(filename).item) {
            for (const item of folder.item) {
                for (const event of item.event) {
                    new vm.Script(event.script.exec.join('\n'), { filename: item.name + '-' + event.listen });
                    count++;
                }
            }
        }
    }
    assert.equal(count, 120);
});

test('Newman ejecuta autenticación, perfil y administración y restaura datos del doble', async () => {
    const api = await mockApi();
    try {
        const membership = await run(load('Membresia.postman_collection.json'), api.base, [authFeature, accountsFeature]);
        assert.equal(membership.run.failures.length, 0, JSON.stringify(membership.run.failures.map(item => item.error.message)));
        assert.equal(membership.completedItems, 10);
        const administration = await run(load('Administracion.postman_collection.json'), api.base, [settingsFeature]);
        assert.equal(administration.run.failures.length, 0, JSON.stringify(administration.run.failures.map(item => item.error.message)));
        assert.equal(administration.completedItems, 9);
        assert.equal(api.state.phone, '900000001');
        assert.equal(api.state.settings.training_hours, 50);
        assert.equal(api.state.settings.graduate_hours, 100);
        console.log('DOBLE HTTP: 19 escenarios ejecutados; no es evidencia del backend real.');
    } finally { await api.close(); }
});

test('sin allowWrites se registra un fallo de GIVEN y no se envía la modificación', async () => {
    const api = await mockApi();
    try {
        const collection = load('Administracion.postman_collection.json');
        collection.item[0].item = collection.item[0].item.filter(item => item.name === 'Jefatura actualiza las metas de horas');
        const summary = await run(collection, api.base, [settingsFeature], false);
        assert.ok(summary.run.failures.some(item => item.error.test?.includes('GIVEN')));
        assert.equal(api.state.mutations, 0);
        assert.equal(api.state.requests.filter(item => item.method === 'PUT').length, 0);
    } finally { await api.close(); }
});

test('un fallo de preparación no deja ejecutar la inscripción principal', async () => {
    const api = await mockApi();
    try {
        const collection = load('Operaciones.postman_collection.json');
        collection.item = collection.item.filter(item => item.name.includes('Inscripción y asignación'));
        collection.item[0].item = collection.item[0].item.filter(item => item.name === 'Inscribirse con requisitos aceptados y cupo');
        const summary = await run(collection, api.base, undefined);
        assert.ok(summary.run.failures.length > 0);
        assert.equal(api.state.requests.filter(item => item.route.endsWith('/enrollments')).length, 0);
    } finally { await api.close(); }
});

test('un fallo de cleanup se reporta y el siguiente escenario reintenta restaurar', async () => {
    const api = await mockApi();
    api.state.failRestorationOnce = true;
    try {
        const collection = load('Administracion.postman_collection.json');
        const items = collection.item[0].item;
        collection.item[0].item = [
            items.find(item => item.name === 'Jefatura actualiza las metas de horas'),
            items.find(item => item.name === 'Jefatura consulta las metas de horas'),
        ];
        const summary = await run(collection, api.base, [settingsFeature]);
        assert.ok(summary.run.failures.some(item => item.error.test?.includes('CLEANUP')));
        assert.equal(api.state.settings.training_hours, 50);
        assert.equal(api.state.settings.graduate_hours, 100);
    } finally { await api.close(); }
});
