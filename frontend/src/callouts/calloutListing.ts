import type { CalloutSummary } from './calloutTypes';
import { calloutStatusNames } from './calloutLabels';

export const CALLOUT_PAGE_SIZE = 20;

/** Respuesta paginada de GET /callouts. */
export type CalloutPage = { items: CalloutSummary[]; page: number; size: number; totalItems: number; totalPages: number };

export const EMPTY_CALLOUT_PAGE: CalloutPage = { items: [], page: 0, size: CALLOUT_PAGE_SIZE, totalItems: 0, totalPages: 0 };

/** Estados cuya etiqueta visible contiene el texto buscado; el servidor no conoce las etiquetas. */
export function statusesMatching(query: string): string[] {
  const text = query.trim().toLowerCase();
  if (!text) return [];
  return Object.entries(calloutStatusNames)
    .filter(([, label]) => label.toLowerCase().includes(text))
    .map(([status]) => status);
}

export function calloutListPath(history: boolean, query: string, page: number, size = CALLOUT_PAGE_SIZE): string {
  const params = new URLSearchParams({ history: String(history), page: String(page), size: String(size) });
  const text = query.trim();
  if (text) {
    params.set('q', text);
    for (const status of statusesMatching(text)) params.append('statuses', status);
  }
  return `/callouts?${params}`;
}
