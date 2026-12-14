import { act, renderHook, waitFor } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { createQueryCache } from './queryCache';

it('al cambiar de identidad borra datos privados sin relanzar consultas', async () => {
  const fetcher = vi.fn(async () => ({ email: 'privado@demo.pe' }));
  const cache = createQueryCache(fetcher);
  const { result } = renderHook(() => cache.useQuery('/profile'));
  await waitFor(() => expect(result.current.hasData).toBe(true));
  act(() => cache.reset());
  expect(result.current.data).toBeUndefined();
  expect(result.current.hasData).toBe(false);
  expect(fetcher).toHaveBeenCalledOnce();
});

it('descarta la respuesta en vuelo de la identidad anterior', async () => {
  let release!: (data: unknown) => void;
  const cache = createQueryCache(() => new Promise(resolve => { release = resolve; }));
  const { result } = renderHook(() => cache.useQuery('/profile'));
  act(() => cache.reset());
  await act(async () => { release({ email: 'anterior@demo.pe' }); });
  expect(result.current.data).toBeUndefined();
  expect(result.current.hasData).toBe(false);
});
