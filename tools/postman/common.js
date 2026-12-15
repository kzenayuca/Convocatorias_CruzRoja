// Helpers BDD. Se incluyen en cada request para que también funcione con Send.
const base = String(pm.variables.get('baseUrl') || '').replace(/\/$/, '');
let context = {};
const roles = ['chief', 'volunteer', 'graduate', 'other'];
const recoveryKey = 'bddRecovery';

function ensure(condition, message) {
    if (!condition) throw new Error(message);
}

function restorableTarget(value) {
    // Do not turn null/empty/boolean into zero: the write API cannot restore them.
    return typeof value === 'number' && Number.isFinite(value) && value > 0
        && value <= 100000 && Math.abs(value * 100 - Math.round(value * 100)) < 1e-7;
}

function assertThat(name, assertion) {
    pm.test(name, assertion);
}

function resolve(value) {
    if (typeof value === 'string') return pm.variables.replaceIn(value);
    if (Array.isArray(value)) return value.map(resolve);
    if (value && typeof value === 'object') return Object.fromEntries(
        Object.entries(value).map(([key, item]) => [key, resolve(item)]));
    return value;
}

function send(method, path, body, token) {
    const header = [{ key: 'Accept', value: 'application/json' }];
    if (token) header.push({ key: 'Authorization', value: 'Bearer ' + token });
    const request = { method, url: base + path, header };
    if (body !== undefined) {
        header.push({ key: 'Content-Type', value: 'application/json' });
        request.body = { mode: 'raw', raw: JSON.stringify(body) };
    }
    return new Promise((accept, reject) => pm.sendRequest(request, (error, response) => {
        if (error) reject(error);
        else if (!response) reject(new Error('No hubo respuesta para ' + method + ' ' + path));
        else accept(response);
    }));
}

async function checked(method, path, body, token, expected = 200) {
    const response = await send(method, path, body, token);
    ensure(response.code === expected, method + ' ' + path + ': HTTP ' + response.code + ', esperado ' + expected);
    return response;
}

async function account(role) {
    ensure(roles.includes(role), 'Rol de preparación desconocido: ' + role);
    const cached = pm.variables.get('_bddAccount_' + role);
    if (cached) return JSON.parse(cached);
    const email = pm.variables.get(role + 'Email');
    const password = pm.variables.get('password');
    ensure(email && password, 'Faltan credenciales demo del rol ' + role);
    const response = await checked('POST', '/auth/login', { email, password });
    const value = response.json();
    ensure(value.accessToken && value.accessToken.split('.').length === 3
        && value.tokenType === 'Bearer' && value.expiresIn > 0 && value.user,
    'El login no devuelve el contrato JWT esperado.');
    ensure(value.user.email.toLowerCase() === String(email).toLowerCase(), 'El login devolvió otra cuenta.');
    ensure(value.user.role === (role === 'chief' ? 'JEFATURA' : 'VOLUNTARIO'), 'Rol demo no válido.');
    if (role === 'graduate') ensure(value.user.graduated === true, 'La cuenta graduateEmail debe ser graduada.');
    if (role === 'volunteer' || role === 'other') ensure(value.user.graduated === false, 'Use cuentas no graduadas en volunteerEmail y otherEmail.');
    pm.variables.set('_bddAccount_' + role, JSON.stringify(value));
    return value;
}

async function authorized(role, method, path, body, expected = 200) {
    return checked(method, path, body, (await account(role)).accessToken, expected);
}

function journal() {
    return JSON.parse(pm.collectionVariables.get(recoveryKey) || '[]');
}

function remember(entry) {
    const pending = journal();
    if (!pending.some(item => item.kind === entry.kind && item.id === entry.id)) {
        pending.push(entry);
        pm.collectionVariables.set(recoveryKey, JSON.stringify(pending));
        // Solo IDs/valores demo para recuperación; nunca imprimir tokens o contraseñas.
        console.info('BDD_RECOVERY', JSON.stringify(entry));
    }
}

async function cleanup() {
    const failures = [];
    for (const entry of journal()) {
        try {
            if (entry.kind === 'callout') {
                const detail = (await authorized('chief', 'GET', '/callouts/' + entry.id)).json();
                ensure(detail.title === entry.title, 'No se cancela un recurso que no coincide con el fixture BDD.');
                if (detail.status !== 'CANCELADA') {
                    await authorized('chief', 'POST', '/callouts/' + entry.id + '/status', { status: 'CANCELADA' });
                }
                const restored = (await authorized('chief', 'GET', '/callouts/' + entry.id)).json();
                ensure(restored.status === 'CANCELADA', 'No se pudo cancelar el fixture.');
            } else if (entry.kind === 'phone') {
                const current = (await authorized('volunteer', 'GET', '/profile')).json();
                ensure(current.id === entry.id, 'Cambió la cuenta de recuperación de teléfono.');
                if (current.phone !== entry.phone) {
                    await authorized('volunteer', 'PUT', '/profile/phone', { phone: entry.phone });
                }
                const restored = (await authorized('volunteer', 'GET', '/profile')).json();
                ensure(restored.phone === entry.phone, 'No se restauró el teléfono.');
            } else if (entry.kind === 'targets') {
                ensure(restorableTarget(entry.trainingHours) && restorableTarget(entry.graduateHours),
                    'Snapshot de metas no restaurable; no se enviara PUT. Revise bddRecovery.');
                let current = (await authorized('chief', 'GET', '/administration')).json();
                if (Number(current.training_hours) !== entry.trainingHours || Number(current.graduate_hours) !== entry.graduateHours) {
                    await authorized('chief', 'PUT', '/administration', {
                        trainingHours: entry.trainingHours, graduateHours: entry.graduateHours,
                    });
                }
                current = (await authorized('chief', 'GET', '/administration')).json();
                ensure(Number(current.training_hours) === entry.trainingHours
                    && Number(current.graduate_hours) === entry.graduateHours, 'No se restauraron las metas.');
            } else {
                throw new Error('Tipo de recuperación desconocido: ' + entry.kind);
            }
            pm.collectionVariables.set(recoveryKey, JSON.stringify(journal().filter(
                item => !(item.kind === entry.kind && item.id === entry.id))));
        } catch (error) {
            failures.push(entry.kind + ': ' + error.message);
        }
    }
    ensure(failures.length === 0, 'Recuperación pendiente: ' + failures.join('; '));
}

function limaDate(date) {
    // Perú usa UTC-05 sin horario de verano. El sandbox Newman no expone Intl.
    return new Date(date.getTime() - 5 * 3600000).toISOString().slice(0, 19);
}

function calloutBody() {
    // Fuera de los compromisos demo iniciales y siempre con más de 48 h para reemplazos.
    const start = new Date(Date.now() + (30 + Math.floor(Math.random() * 30)) * 86400000);
    return {
        title: context.marker, description: 'Fixture ficticio BDD; se cancela al terminar.',
        start: limaDate(start), end: limaDate(new Date(start.getTime() + 3 * 3600000)),
        deadline: limaDate(new Date(start.getTime() - 72 * 3600000)),
        location: 'Entorno de pruebas BDD', requirements: 'Requisitos ficticios verificados.',
        totalVolunteers: scenario.capacity || 2, graduateSlots: 0, radioSlots: 0, pilotSlots: 0,
        kind: 'SERVICIO', area: 'Salud', serviceType: 'Guardia BDD', category: 'I',
    };
}

async function createFixture() {
    const payload = calloutBody();
    const result = (await authorized('chief', 'POST', '/callouts', payload)).json();
    ensure(result.id, 'No se devolvió el ID del fixture.');
    context.calloutId = result.id;
    remember({ kind: 'callout', id: result.id, title: payload.title });
    pm.variables.set('calloutId', result.id);
    if (scenario.fixture !== 'draft') {
        await authorized('chief', 'POST', '/callouts/' + result.id + '/status', { status: 'ABIERTA' });
    }
    if (['enrolled', 'replacement'].includes(scenario.fixture)) {
        await authorized('volunteer', 'POST', '/callouts/' + result.id + '/enrollments',
            { requirementsAccepted: true, position: 'SOCORRISTA' });
        const team = (await authorized('chief', 'GET', '/callouts/' + result.id + '/enrollments')).json();
        const volunteer = (await account('volunteer')).user.id;
        const enrollment = team.find(row => row.volunteer_id === volunteer && row.status === 'CONFIRMADA');
        ensure(enrollment, 'No se encontró la inscripción preparada.');
        context.enrollmentId = enrollment.id;
        pm.variables.set('enrollmentId', enrollment.id);
    }
    if (scenario.fixture === 'replacement') {
        const request = (await authorized('volunteer', 'POST', '/enrollments/' + context.enrollmentId + '/cancel-request',
            { reason: 'Motivo ficticio ' + context.marker })).json();
        ensure(request.id, 'No se devolvió el ID de la justificación.');
        context.justificationId = request.id;
        pm.variables.set('justificationId', request.id);
    }
    context.teamBefore = (await authorized('chief', 'GET', '/callouts/' + result.id + '/enrollments')).json();
}

async function prepareNotice() {
    await authorized('chief', 'POST', '/announcements', {
        title: context.marker, body: 'Comunicado ficticio BDD.', audience: 'VOLUNTARIO',
    });
    const rows = (await authorized('volunteer', 'GET', '/notifications')).json();
    const notice = rows.find(row => row.message.includes(context.marker));
    ensure(notice && !notice.is_read, 'No se encontró la notificación nueva sin leer.');
    context.notificationId = notice.id;
    pm.variables.set('notificationId', notice.id);
}
