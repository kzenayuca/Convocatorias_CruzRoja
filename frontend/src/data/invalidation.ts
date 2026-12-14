import type { QueryMatcher } from './queryCache';

/**
 * Recursos de lectura. Un patrón sin `?` cubre la ruta y todas sus subrutas
 * (`/attendance` incluye `/attendance/hours?month=…`). Un patrón terminado en `?` cubre solo esa
 * ruta, con cualquier filtro (`/callouts?` es el listado, no el detalle). `*` es un segmento.
 */
const NOTIFICATIONS = '/notifications';
const SCHEDULE = '/schedule';
const MY_ENROLLMENTS = '/enrollments';
const ATTENDANCE = '/attendance';
const REPORTS = '/reports';
const JUSTIFICATIONS = '/justifications';
const CALLOUT_LIST = '/callouts?';
const ANY_CALLOUT = '/callouts';
const USERS = '/users';
const PROFILE = '/profile?';
const PROFILE_REQUESTS = '/profile-requests';
const callout = (id: string) => `/callouts/${id}`;

type Rule = { method: string; route: string; affects: (id: string) => string[] | 'ALL' };
const rule = (method: string, route: string, affects: Rule['affects']): Rule => ({ method, route, affects });

/** Qué lecturas cambia cada escritura del backend (controladores de `/api/v1`). */
export const MUTATION_RULES: readonly Rule[] = [
  rule('POST', '/auth/login', () => 'ALL'),
  rule('POST', '/auth/logout', () => 'ALL'),
  rule('POST', '/auth/register', () => []),

  rule('PUT', '/profile/phone', () => [PROFILE]),
  rule('POST', '/profile/changes', () => [PROFILE, '/profile/changes']),
  rule('POST', '/profile/annual-enrollments', () => [PROFILE, '/profile/annual-enrollments', ATTENDANCE, ANY_CALLOUT, NOTIFICATIONS]),
  rule('POST', '/users/:id/annual-enrollments', () => [USERS, REPORTS]),
  rule('POST', '/users/:id/changes', () => [USERS, PROFILE_REQUESTS]),
  rule('PUT', '/users/:id', () => [USERS, PROFILE_REQUESTS, REPORTS]),
  rule('PUT', '/administration', () => ['/administration', REPORTS, ATTENDANCE, USERS]),

  rule('POST', '/notifications/:id/read', () => [NOTIFICATIONS]),
  rule('POST', '/announcements', () => [NOTIFICATIONS]),

  rule('POST', '/callouts', () => [CALLOUT_LIST, SCHEDULE, '/service-codes', NOTIFICATIONS]),
  rule('PUT', '/callouts/:id', id => [callout(id), CALLOUT_LIST, SCHEDULE, '/service-codes', NOTIFICATIONS]),
  rule('POST', '/callouts/:id/status', id => [callout(id), CALLOUT_LIST, SCHEDULE, MY_ENROLLMENTS, NOTIFICATIONS]),
  rule('PUT', '/callouts/:id/responsible', id => [callout(id), CALLOUT_LIST, SCHEDULE, NOTIFICATIONS]),
  rule('POST', '/callouts/:id/responsible/change', id => [callout(id), CALLOUT_LIST, SCHEDULE, NOTIFICATIONS]),
  rule('POST', '/callouts/:id/enrollments', id => [callout(id), CALLOUT_LIST, SCHEDULE, MY_ENROLLMENTS, NOTIFICATIONS]),
  rule('POST', '/callouts/:id/assignments', id => [callout(id), CALLOUT_LIST, SCHEDULE, NOTIFICATIONS]),
  rule('POST', '/callouts/:id/operation', id => [callout(id), CALLOUT_LIST, SCHEDULE, MY_ENROLLMENTS, ATTENDANCE, REPORTS, NOTIFICATIONS]),
  rule('POST', '/callouts/:id/photo', id => [callout(id), CALLOUT_LIST, '/profile/photos']),
  rule('POST', '/callouts/:id/materials', id => [`${callout(id)}/materials`]),
  rule('POST', '/materials/:id/handover', () => ['/callouts/*/materials']),

  rule('POST', '/enrollments/:id/review', () => [ANY_CALLOUT, SCHEDULE, MY_ENROLLMENTS, NOTIFICATIONS]),
  rule('POST', '/enrollments/:id/cancel-request', () => [ANY_CALLOUT, SCHEDULE, MY_ENROLLMENTS, JUSTIFICATIONS, NOTIFICATIONS]),
  rule('POST', '/enrollments/:id/mark', () => [MY_ENROLLMENTS, ANY_CALLOUT, ATTENDANCE]),
  rule('POST', '/enrollments/:id/correction', () => [MY_ENROLLMENTS, '/attendance-reviews', ANY_CALLOUT]),
  rule('POST', '/attendance/:id/confirm', () => [ANY_CALLOUT, ATTENDANCE, MY_ENROLLMENTS, REPORTS, NOTIFICATIONS]),
  rule('POST', '/attendance/:id/justifications', () => [JUSTIFICATIONS, MY_ENROLLMENTS, ATTENDANCE, NOTIFICATIONS]),
  rule('POST', '/attendance-reviews/:id/resolve', id => [`/attendance-reviews/${id}`, ANY_CALLOUT, ATTENDANCE, MY_ENROLLMENTS, REPORTS, NOTIFICATIONS]),
  rule('POST', '/justifications/:id/resolve', () => [JUSTIFICATIONS, ATTENDANCE, MY_ENROLLMENTS, REPORTS, NOTIFICATIONS]),
  rule('POST', '/justifications/:id/replacement-resolution', () => [JUSTIFICATIONS, ANY_CALLOUT, SCHEDULE, MY_ENROLLMENTS, ATTENDANCE, REPORTS, NOTIFICATIONS]),
  rule('POST', '/reports/approve', () => [REPORTS, ATTENDANCE, MY_ENROLLMENTS]),
];

const segments = (path: string) => path.split('?')[0].split('/').filter(Boolean);

/** Convierte un patrón de recurso en una función que reconoce las rutas de lectura afectadas. */
export function resource(pattern: string): QueryMatcher {
  const listOnly = pattern.endsWith('?');
  const expected = segments(pattern);
  return path => {
    const actual = segments(path);
    if (listOnly ? actual.length !== expected.length : actual.length < expected.length) return false;
    return expected.every((segment, i) => segment === '*' || segment === actual[i]);
  };
}

function matchRoute(route: string, path: string): string | undefined {
  const expected = segments(route);
  const actual = segments(path);
  if (expected.length !== actual.length) return undefined;
  let id = '';
  for (let i = 0; i < expected.length; i++) {
    if (expected[i] === ':id') id = actual[i];
    else if (expected[i] !== actual[i]) return undefined;
  }
  return id;
}

export const EVERYTHING: QueryMatcher = () => true;
const NOTHING: QueryMatcher = () => false;

export function findRule(method: string, path: string): { rule: Rule; id: string } | undefined {
  for (const candidate of MUTATION_RULES) {
    if (candidate.method !== method.toUpperCase()) continue;
    const id = matchRoute(candidate.route, path);
    if (id !== undefined) return { rule: candidate, id };
  }
  return undefined;
}

/**
 * Lecturas que una escritura deja desactualizadas. Una escritura sin regla invalida todas las
 * consultas para evitar datos obsoletos; las pruebas exigen una regla por escritura conocida.
 */
export function affectedBy(method: string, path: string): QueryMatcher {
  if (method.toUpperCase() === 'GET') return NOTHING;
  const found = findRule(method, path);
  if (!found) return EVERYTHING;
  const affects = found.rule.affects(found.id);
  if (affects === 'ALL') return EVERYTHING;
  const matchers = affects.map(resource);
  return query => matchers.some(matches => matches(query));
}
