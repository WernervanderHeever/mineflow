import { ApiError, api, session } from './client';

const jsonResponse = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

describe('api client', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    session.clear();
  });

  it('turns RFC 9457 problems into ApiError with field errors', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(jsonResponse(400, {
      type: 'https://api.mineflow.example/problems/validation-error',
      detail: 'The request contains invalid fields.',
      errors: [{ field: 'items[0].quantity', message: 'must be greater than 0' }],
    }));
    const error = (await api("/purchase-orders").catch((e: unknown) => e)) as ApiError;
    expect(error).toBeInstanceOf(ApiError);
    expect(error.code).toBe('validation-error');
    expect(error.fieldErrors).toHaveLength(1);
  });

  it('refreshes an expired access token once and retries the request', async () => {
    session.set({ accessToken: 'old', refreshToken: 'r1', tokenType: 'Bearer', expiresIn: 900, tenantId: 't', roles: [] });
    const fetchMock = vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response(null, { status: 401 }))
      .mockResolvedValueOnce(jsonResponse(200, { accessToken: 'new', refreshToken: 'r2', tokenType: 'Bearer', expiresIn: 900, tenantId: 't', roles: [] }))
      .mockResolvedValueOnce(jsonResponse(200, { ok: true }));

    await expect(api('/auth/me')).resolves.toEqual({ ok: true });
    const retried = fetchMock.mock.calls[2][1] as RequestInit;
    expect((retried.headers as Record<string, string>).Authorization).toBe('Bearer new');
    expect(session.refreshToken()).toBe('r2');
  });

  it('sends the idempotency key header', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(jsonResponse(201, { id: '1' }));
    await api('/purchase-orders', { body: {}, idempotencyKey: 'k-1' });
    expect((fetchMock.mock.calls[0][1]!.headers as Record<string, string>)['Idempotency-Key']).toBe('k-1');
  });
});
