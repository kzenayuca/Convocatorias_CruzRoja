import { describe, expect, it } from 'vitest';
import { affectedBy, findRule, resource } from './invalidation';

/** Escrituras expuestas por los controladores del backend (`/api/v1`). */
const BACKEND_MUTATIONS: [string, string][] = [
  ['POST', '/auth/login'], ['POST', '/auth/logout'], ['POST', '/auth/register'],
  ['PUT', '/administration'],
  ['POST', '/notifications/n1/read'], ['POST', '/announcements'],
  ['PUT', '/profile/phone'], ['POST', '/profile/changes'], ['POST', '/users/u1/changes'], ['PUT', '/users/u1'],
  ['POST', '/profile/annual-enrollments'], ['POST', '/users/u1/annual-enrollments'],
  ['POST', '/enrollments/e1/mark'], ['POST', '/attendance/a1/confirm'], ['POST', '/enrollments/e1/correction'],
  ['POST', '/attendance-reviews/r1/resolve'], ['POST', '/justifications/j1/resolve'], ['POST', '/reports/approve?month=2026-12'],
  ['POST', '/enrollments/e1/cancel-request'], ['POST', '/attendance/a1/justifications'],
  ['POST', '/callouts/c1/enrollments'], ['POST', '/callouts/c1/assignments'],
  ['POST', '/justifications/j1/replacement-resolution'],
  ['POST', '/callouts/c1/materials'], ['POST', '/materials/m1/handover'],
  ['POST', '/callouts'], ['PUT', '/callouts/c1'], ['POST', '/callouts/c1/status'], ['POST', '/enrollments/e1/review'],
  ['POST', '/callouts/c1/operation'], ['POST', '/callouts/c1/photo'],
  ['PUT', '/callouts/c1/responsible'], ['POST', '/callouts/c1/responsible/change'],
];

const affects = (method: string, path: string) => (query: string) => affectedBy(method, path)(query);

describe('mapa de invalidación', () => {
  it.each(BACKEND_MUTATIONS)('%s %s tiene una regla explícita', (method, path) => {
    expect(findRule(method, path)).toBeDefined();
  });

  /** Escrituras cuya misma ruta (o su listado) también se lee con GET en la interfaz. */
  const SAME_RESOURCE: [string, string, string][] = [
    ['POST', '/profile/changes', '/profile/changes'],
    ['POST', '/profile/annual-enrollments', '/profile/annual-enrollments'],
    ['POST', '/users/u1/annual-enrollments', '/users/u1/annual-enrollments'],
    ['POST', '/users/u1/changes', '/users/changes'],
    ['PUT', '/users/u1', '/users'],
    ['PUT', '/administration', '/administration'],
    ['POST', '/callouts', '/callouts?history=false&page=0&size=20'],
    ['PUT', '/callouts/c1', '/callouts/c1'],
    ['POST', '/callouts/c1/enrollments', '/callouts/c1/enrollments'],
    ['POST', '/callouts/c1/materials', '/callouts/c1/materials'],
    ['POST', '/callouts/c1/photo', '/callouts/c1/photo'],
    ['POST', '/callouts/c1/photo', '/profile/photos'],
    ['PUT', '/callouts/c1/responsible', '/callouts/c1/responsible/history'],
    ['POST', '/attendance/a1/justifications', '/justifications'],
    ['POST', '/attendance/a1/justifications', '/attendance'],
    ['POST', '/attendance-reviews/r1/resolve', '/attendance-reviews/r1'],
    ['POST', '/justifications/j1/resolve', '/justifications/j1'],
    ['POST', '/reports/approve?month=2026-12', '/reports/status?month=2026-12'],
    ['POST', '/notifications/n1/read', '/notifications'],
  ];

  it.each(SAME_RESOURCE)('%s %s relee %s', (method, path, read) => {
    expect(affects(method, path)(read)).toBe(true);
  });

  it('las lecturas nunca invalidan', () => {
    expect(affects('GET', '/notifications')('/notifications')).toBe(false);
  });

  it('una escritura desconocida invalida todo para no mostrar datos viejos', () => {
    expect(affects('POST', '/desconocido')('/reports?month=2026-12')).toBe(true);
  });

  it('marcar un aviso solo afecta a las notificaciones', () => {
    const changed = affects('POST', '/notifications/n1/read');
    expect(changed('/notifications')).toBe(true);
    for (const other of ['/reports?month=2026-12', '/callouts?history=false', '/enrollments', '/profile', '/attendance/hours'])
      expect(changed(other)).toBe(false);
  });

  it('editar una convocatoria afecta su detalle y el listado, no otra convocatoria', () => {
    const changed = affects('PUT', '/callouts/c1');
    expect(changed('/callouts/c1')).toBe(true);
    expect(changed('/callouts/c1/enrollments')).toBe(true);
    expect(changed('/callouts?history=false')).toBe(true);
    expect(changed('/schedule?date=2026-12-07')).toBe(true);
    expect(changed('/callouts/c2')).toBe(false);
    expect(changed('/reports?month=2026-12')).toBe(false);
  });

  it('registrar materiales solo afecta los materiales de esa convocatoria', () => {
    const changed = affects('POST', '/callouts/c1/materials');
    expect(changed('/callouts/c1/materials')).toBe(true);
    expect(changed('/callouts/c1')).toBe(false);
    expect(changed('/callouts/c2/materials')).toBe(false);
  });

  it('cambiar el teléfono afecta el perfil, no sus solicitudes ni fotos', () => {
    const changed = affects('PUT', '/profile/phone');
    expect(changed('/profile')).toBe(true);
    expect(changed('/profile/changes')).toBe(false);
    expect(changed('/profile/photos')).toBe(false);
  });

  it('iniciar o cerrar sesión limpia todas las lecturas', () => {
    expect(affects('POST', '/auth/logout')('/cualquier/ruta')).toBe(true);
    expect(affects('POST', '/auth/register')('/notifications')).toBe(false);
  });
});

describe('patrones de recurso', () => {
  it('una familia incluye subrutas y filtros, pero no rutas con prefijo parecido', () => {
    const attendance = resource('/attendance');
    expect(attendance('/attendance')).toBe(true);
    expect(attendance('/attendance/hours?month=2026-12')).toBe(true);
    expect(attendance('/attendance-reviews/r1')).toBe(false);
  });

  it('un patrón con ? cubre solo el listado', () => {
    const list = resource('/callouts?');
    expect(list('/callouts')).toBe(true);
    expect(list('/callouts?history=true')).toBe(true);
    expect(list('/callouts/c1')).toBe(false);
  });

  it('* coincide con un segmento', () => {
    const materials = resource('/callouts/*/materials');
    expect(materials('/callouts/c9/materials')).toBe(true);
    expect(materials('/callouts/c9')).toBe(false);
  });
});
