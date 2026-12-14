// THEN: aserciones semánticas; las solicitudes auxiliares también verifican su HTTP.
(async () => {
    context = JSON.parse(pm.variables.get('bddContext') || '{}');
    try {
        ensure(pm.variables.get('_bddReady') === 'true', 'No se completó el GIVEN.');
        let result;
        try { result = pm.response.json(); } catch (_) { result = undefined; }
        // Registrar incluso una creación inesperada para limpiar un fallo de autorización.
        if (scenario.method === 'POST' && scenario.path === '/callouts' && result && result.id) {
            remember({ kind: 'callout', id: result.id, title: context.body.title });
            context.calloutId = result.id;
        }
        assertThat('THEN · HTTP ' + scenario.status, () => pm.response.to.have.status(scenario.status));
        if (scenario.status >= 400) {
            assertThat('THEN · explica el rechazo en mensaje', () => {
                pm.expect(result).to.have.property('mensaje').that.is.a('string').and.not.empty;
                if (scenario.message) pm.expect(result.mensaje).to.include(scenario.message);
            });
        }
        if (scenario.method !== 'GET' && scenario.status === 200
            && !['/auth/login', '/auth/logout', '/callouts'].includes(scenario.path)
            && !scenario.path.endsWith('/cancel-request')) {
            assertThat('THEN · respuesta void sin JSON inventado', () => pm.expect(pm.response.text()).to.eql(''));
        }
        for (const check of scenario.checks || []) {
            switch (check) {
            case 'login': {
                assertThat('THEN · emite Bearer y datos de cuenta sin contraseña', () => {
                    pm.expect(result).to.have.all.keys('accessToken', 'tokenType', 'expiresIn', 'user');
                    pm.expect(result.accessToken.split('.')).to.have.length(3);
                    pm.expect(result.tokenType).to.eql('Bearer');
                    pm.expect(result.expiresIn).to.be.above(0);
                    pm.expect(result.user).to.have.all.keys('id', 'name', 'email', 'role', 'graduated');
                    pm.expect(result.user.email).to.eql(pm.variables.get('chiefEmail'));
                    pm.expect(result.user.role).to.eql('JEFATURA');
                    pm.expect(pm.response.headers.get('Cache-Control')).to.include('no-store');
                    pm.expect(pm.response.headers.has('Set-Cookie')).to.eql(false);
                });
                const me = (await checked('GET', '/auth/me', undefined, result.accessToken)).json();
                assertThat('THEN · /auth/me identifica el Bearer emitido', () => pm.expect(me.id).to.eql(result.user.id));
                break;
            }
            case 'loginRejected':
                assertThat('THEN · no emite token con credenciales incorrectas', () => {
                    pm.expect(result).not.to.have.property('accessToken');
                    pm.expect(result.mensaje).to.eql('Credenciales incorrectas o cuenta no activa.');
                });
                await checked('GET', '/auth/me', undefined, undefined, 401);
                break;
            case 'me':
                assertThat('THEN · devuelve mi cuenta sin contraseña', () => {
                    pm.expect(result).to.have.all.keys('id', 'name', 'email', 'role', 'graduated');
                    pm.expect(result.id).to.eql(context.user.id);
                });
                break;
            case 'logout':
                await checked('GET', '/auth/me', undefined, (await account('volunteer')).accessToken);
                await checked('GET', '/auth/me', undefined, undefined, 401);
                assertThat('THEN · documenta que la copia del JWT no fue revocada', () => pm.expect(result.mensaje).to.include('expirar'));
                break;
            case 'privateUsers':
                assertThat('THEN · no expone correos ni datos personales', () => {
                    pm.expect(result.mensaje).to.eql('Solo jefatura puede consultar los datos personales de las cuentas.');
                    pm.expect(pm.response.text()).not.to.include('@');
                });
                break;
            case 'users':
                assertThat('THEN · listado de cuentas sin credenciales', () => {
                    pm.expect(result).to.be.an('array').and.not.empty;
                    result.forEach(user => {
                        pm.expect(user).to.have.property('id');
                        pm.expect(user).not.to.have.property('password');
                        pm.expect(user).not.to.have.property('password_hash');
                    });
                });
                break;
            case 'phone':
            case 'phoneUnchanged': {
                const profile = (await authorized('volunteer', 'GET', '/profile')).json();
                assertThat('THEN · teléfono persistido según el comportamiento esperado', () =>
                    pm.expect(profile.phone).to.eql(check === 'phone' ? context.body.phone : context.phone));
                break;
            }
            case 'targets':
                assertThat('THEN · devuelve las metas y fecha de actualización', () => {
                    ['training_hours', 'graduate_hours', 'updated_at'].forEach(key => pm.expect(result).to.have.property(key));
                    pm.expect(Number(result.training_hours)).to.be.above(0);
                    pm.expect(Number(result.graduate_hours)).to.be.above(0);
                });
                break;
            case 'targetsChanged':
            case 'targetsUnchanged': {
                const targets = (await authorized('chief', 'GET', '/administration')).json();
                assertThat('THEN · ambas metas coinciden con el resultado esperado', () => {
                    const before = check === 'targetsUnchanged';
                    pm.expect(Number(targets.training_hours)).to.eql(Number(before ? context.targets.training_hours : context.body.trainingHours));
                    pm.expect(Number(targets.graduate_hours)).to.eql(Number(before ? context.targets.graduate_hours : context.body.graduateHours));
                    if (before) pm.expect(targets.updated_at).to.eql(context.targets.updated_at);
                });
                break;
            }
            case 'annual':
                assertThat('THEN · describe el ciclo de una graduada', () => {
                    pm.expect(result.applicable).to.eql(true);
                    pm.expect(result.current_year).to.be.a('number');
                    pm.expect(result.enrollments).to.be.an('array');
                });
                break;
            case 'annualRegistered': {
                let cycles = (await authorized('graduate', 'GET', '/profile/annual-enrollments')).json();
                assertThat('THEN · el ciclo se registra una sola vez', () =>
                    pm.expect(cycles.enrollments.filter(item => item.year === context.testYear)).to.have.length(1));
                await authorized('graduate', 'POST', '/profile/annual-enrollments', { year: context.testYear });
                cycles = (await authorized('graduate', 'GET', '/profile/annual-enrollments')).json();
                assertThat('THEN · repetir el registro es idempotente', () =>
                    pm.expect(cycles.enrollments.filter(item => item.year === context.testYear)).to.have.length(1));
                break;
            }
            case 'annualUnchanged': {
                const cycles = (await authorized(scenario.role, 'GET', '/profile/annual-enrollments')).json();
                assertThat('THEN · no añade un ciclo rechazado', () => pm.expect(cycles).to.deep.eql(context.annualBefore));
                break;
            }
            case 'array':
                assertThat('THEN · devuelve un listado JSON', () => pm.expect(result).to.be.an('array'));
                break;
            case 'page':
                assertThat('THEN · devuelve paginación coherente', () => {
                    pm.expect(result).to.have.all.keys('items', 'page', 'size', 'totalItems', 'totalPages');
                    pm.expect(result.items).to.be.an('array');
                    pm.expect(result.page).to.eql(0);
                    pm.expect(result.size).to.eql(Number(pm.variables.get('pageSize')));
                    pm.expect(result.items.length).to.be.at.most(result.size);
                    pm.expect(result.totalPages).to.eql(Math.ceil(result.totalItems / result.size));
                });
                break;
            case 'createdCallout': {
                const detail = (await authorized('chief', 'GET', '/callouts/' + context.calloutId)).json();
                assertThat('THEN · persiste un borrador con código generado', () => {
                    pm.expect(detail.title).to.eql(context.body.title);
                    pm.expect(detail.status).to.eql('BORRADOR');
                    pm.expect(detail.service_code).to.be.a('string').and.not.empty;
                    pm.expect(detail.total_volunteers).to.eql(context.body.totalVolunteers);
                });
                break;
            }
            case 'published': {
                const detail = (await authorized('chief', 'GET', '/callouts/' + context.calloutId)).json();
                assertThat('THEN · publica la convocatoria preparada', () => pm.expect(detail.status).to.eql('ABIERTA'));
                break;
            }
            case 'enrolled':
            case 'teamUnchanged': {
                const team = (await authorized('chief', 'GET', '/callouts/' + context.calloutId + '/enrollments')).json();
                assertThat('THEN · conserva la integridad del equipo', () => {
                    if (check === 'teamUnchanged') pm.expect(team).to.deep.eql(context.teamBefore);
                    else {
                        const user = pm.variables.get('volunteerId');
                        const rows = team.filter(row => row.volunteer_id === user);
                        pm.expect(rows).to.have.length(1);
                        pm.expect(rows[0].status).to.eql('CONFIRMADA');
                    }
                });
                break;
            }
            case 'hours':
                assertThat('THEN · devuelve saldo y componentes numéricos del mes', () => {
                    pm.expect(result.month).to.eql(pm.variables.get('testMonth'));
                    ['earned', 'deductions', 'hours', 'pending'].forEach(key => pm.expect(result[key]).to.be.a('number'));
                });
                break;
            case 'pdf':
                assertThat('THEN · devuelve un PDF privado real', () => {
                    pm.expect(pm.response.headers.get('Content-Type')).to.include('application/pdf');
                    pm.expect(pm.response.text().slice(0, 5)).to.eql('%PDF-');
                });
                break;
            case 'noEarlyAttendance': {
                const rows = (await authorized('volunteer', 'GET', '/attendance')).json();
                assertThat('THEN · no registra entrada antes de abrir el servicio', () =>
                    pm.expect(rows.filter(row => row.callout_id === context.calloutId && row.check_in)).to.have.length(0));
                break;
            }
            case 'replacementCreated':
                ensure(result && result.id, 'Falta ID de justificación.');
                context.justificationId = result.id;
                // Comparte las verificaciones de solicitud pendiente.
            case 'replacementPending':
            case 'replacementRejected': {
                const detail = (await authorized('chief', 'GET', '/justifications/' + context.justificationId)).json();
                const team = (await authorized('chief', 'GET', '/callouts/' + context.calloutId + '/enrollments')).json();
                assertThat('THEN · la solicitud y la plaza conservan el estado esperado', () => {
                    pm.expect(detail.kind).to.eql('REEMPLAZO');
                    pm.expect(detail.status).to.eql(check === 'replacementRejected' ? 'RECHAZADA' : 'PENDIENTE');
                    const enrollment = team.find(row => row.id === context.enrollmentId);
                    pm.expect(enrollment.status).to.eql('CONFIRMADA');
                });
                break;
            }
            case 'noReplacement': {
                const rows = (await authorized('volunteer', 'GET', '/justifications')).json();
                assertThat('THEN · no crea solicitudes sin motivo', () =>
                    pm.expect(rows.filter(row => row.enrollment_id === context.enrollmentId)).to.have.length(0));
                break;
            }
            case 'materialCreated':
            case 'noMaterials': {
                const rows = (await authorized('chief', 'GET', '/callouts/' + context.calloutId + '/materials')).json();
                assertThat('THEN · registra solo materiales válidos', () => {
                    if (check === 'noMaterials') pm.expect(rows).to.have.length(0);
                    else {
                        const matching = rows.filter(row => row.name === context.marker);
                        pm.expect(matching).to.have.length(1);
                        pm.expect(matching[0].quantity).to.eql(2);
                    }
                });
                break;
            }
            case 'noticePrivacy':
                assertThat('THEN · no devuelve notificaciones de otra cuenta', () => {
                    pm.expect(result).to.be.an('array');
                    result.forEach(row => pm.expect(row.recipient_id).to.eql(context.user.id));
                });
                break;
            case 'noticeDelivered':
            case 'noticeNotDelivered': {
                const volunteer = (await authorized('volunteer', 'GET', '/notifications')).json();
                const chief = (await authorized('chief', 'GET', '/notifications')).json();
                assertThat('THEN · entrega únicamente a la audiencia autorizada', () => {
                    pm.expect(volunteer.some(row => row.message.includes(context.marker))).to.eql(check === 'noticeDelivered');
                    pm.expect(chief.some(row => row.message.includes(context.marker))).to.eql(false);
                });
                break;
            }
            case 'noticeRead':
            case 'noticeForeign': {
                const rows = (await authorized('volunteer', 'GET', '/notifications')).json();
                const notice = rows.find(row => row.id === context.notificationId);
                assertThat('THEN · protege el estado de lectura según el destinatario', () => {
                    pm.expect(notice.is_read).to.eql(check === 'noticeRead');
                    if (check === 'noticeRead') pm.expect(notice.read_at).to.be.a('string').and.not.empty;
                    else pm.expect(notice.read_at).to.eql(null);
                });
                if (check === 'noticeRead') {
                    await authorized('volunteer', 'POST', '/notifications/' + notice.id + '/read');
                    const again = (await authorized('volunteer', 'GET', '/notifications')).json().find(row => row.id === notice.id);
                    assertThat('THEN · repetir lectura conserva la primera fecha', () => pm.expect(again.read_at).to.eql(notice.read_at));
                }
                break;
            }
            default:
                throw new Error('Aserción BDD desconocida: ' + check);
            }
        }
    } catch (error) {
        assertThat('THEN · verificaciones auxiliares completas', () => { throw error; });
    } finally {
        try {
            await cleanup();
            assertThat('CLEANUP · valores restaurados y fixtures cancelados', () => pm.expect(journal()).to.deep.eql([]));
        } catch (error) {
            assertThat('CLEANUP · recuperación completa', () => { throw error; });
        }
        roles.forEach(role => pm.variables.unset('_bddAccount_' + role));
        pm.variables.unset('accessToken');
        pm.variables.unset('bddContext');
    }
})();
