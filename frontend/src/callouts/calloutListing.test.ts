import { describe, expect, it } from 'vitest';
import { calloutListPath, statusesMatching } from './calloutListing';

describe('calloutListPath', () => {
  it('pide la página y el tamaño sin búsqueda vacía', () => {
    expect(calloutListPath(true, '   ', 2)).toBe('/callouts?history=true&page=2&size=20');
  });

  it('envía el texto y los estados cuya etiqueta coincide', () => {
    expect(calloutListPath(false, ' Comp ', 0, 10)).toBe('/callouts?history=false&page=0&size=10&q=Comp&statuses=CERRADA');
  });

  it('codifica caracteres especiales de la búsqueda', () => {
    expect(calloutListPath(false, '100% & salud', 0)).toBe('/callouts?history=false&page=0&size=20&q=100%25+%26+salud');
  });
});

describe('statusesMatching', () => {
  it('compara con las etiquetas visibles sin distinguir mayúsculas', () => {
    expect(statusesMatching('ADA')).toEqual(['CANCELADA', 'FINALIZADA', 'PUBLICADA', 'CONFIRMADA']);
    expect(statusesMatching('histórico')).toEqual(['PUBLICADA', 'CONFIRMADA']);
    expect(statusesMatching('')).toEqual([]);
  });
});
