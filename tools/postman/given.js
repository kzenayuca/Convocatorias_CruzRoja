// GIVEN: preparar un escenario independiente y no continuar si falta una precondición.
(async () => {
    pm.variables.set('_bddReady', 'false');
    roles.forEach(role => pm.variables.unset('_bddAccount_' + role));
    ['accessToken', 'requestBody', 'calloutId', 'enrollmentId', 'justificationId', 'notificationId',
        'volunteerId', 'chiefId', 'bddContext'].forEach(key => pm.variables.unset(key));
    try {
        ensure(/^https?:\/\/[^/]+(?:\/[^?#]*)?\/api\/v1$/.test(base),
            'Seleccione el entorno JWT con baseUrl terminada en /api/v1 (sin slash final).');
        if (scenario.writes || journal().length) {
            ensure(String(pm.variables.get('allowWrites')) === 'true',
                'Escrituras bloqueadas: use una base desechable y establezca allowWrites=true.');
        }
        if (journal().length) await cleanup();
        context.marker = 'BDD-' + scenario.id + '-' + pm.variables.replaceIn('{{$guid}}');
        pm.variables.set('marker', context.marker);
        pm.variables.set('missingId', pm.variables.replaceIn('{{$guid}}'));
        pm.variables.set('testMonth', limaDate(new Date()).slice(0, 7));
        pm.variables.set('baseUrl', base);
        if (roles.includes(scenario.role)) {
            const current = await account(scenario.role);
            context.user = current.user;
            pm.variables.set('accessToken', current.accessToken);
        } else if (scenario.role === 'invalid') {
            pm.variables.set('accessToken', 'deliberadamente-no-es-un-jwt');
        }
        if (scenario.identifyChief) pm.variables.set('chiefId', (await account('chief')).user.id);
        if (scenario.fixture || JSON.stringify(scenario.body || {}).includes('{{volunteerId}}')) {
            pm.variables.set('volunteerId', (await account('volunteer')).user.id);
        }
        if (scenario.snapshot === 'phone') {
            const profile = (await authorized('volunteer', 'GET', '/profile')).json();
            ensure(typeof profile.phone === 'string' && profile.phone.length > 0,
                'La cuenta demo debe tener teléfono original restaurable.');
            context.phone = profile.phone;
            remember({ kind: 'phone', id: profile.id, phone: profile.phone });
        }
        if (scenario.snapshot === 'targets') {
            context.targets = (await authorized('chief', 'GET', '/administration')).json();
            ensure(restorableTarget(context.targets.training_hours)
                && restorableTarget(context.targets.graduate_hours),
                'Se requieren metas positivas restaurables en la base desechable; no se modificaran valores nulos.');
            remember({ kind: 'targets', id: 'institution', trainingHours: context.targets.training_hours,
                graduateHours: context.targets.graduate_hours });
        }
        if (scenario.annualYear) {
            context.annualBefore = (await authorized(scenario.role, 'GET', '/profile/annual-enrollments')).json();
            ensure(Number.isInteger(context.annualBefore.current_year), 'Falta current_year del servidor.');
            context.testYear = context.annualBefore.current_year - (scenario.annualYear === 'previous' ? 1 : 0);
        }
        if (scenario.fixture) await createFixture();
        if (scenario.notice) await prepareNotice();
        let body = resolve(scenario.body);
        if (scenario.bodyKind === 'callout') body = { ...calloutBody(), ...body };
        if (scenario.bodyKind === 'annual') body = { year: context.testYear };
        context.body = body;
        if (body !== undefined) pm.variables.set('requestBody', JSON.stringify(body));
        pm.variables.set('bddContext', JSON.stringify(context));
        pm.variables.set('_bddReady', 'true');
        assertThat('GIVEN · ' + scenario.given, () => pm.expect(true).to.eql(true));
    } catch (error) {
        assertThat('GIVEN · precondiciones completas', () => { throw error; });
        try { if (journal().length && String(pm.variables.get('allowWrites')) === 'true') await cleanup(); }
        catch (cleanupError) { assertThat('CLEANUP · recuperar la preparación fallida', () => { throw cleanupError; }); }
        pm.execution.skipRequest();
    }
})();
