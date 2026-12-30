import { describe, expect, it, vi } from 'vitest'
import { api, ApiError } from './http'

function mockFetch(status: number, statusText: string, body: string) {
  const fetchMock = vi.fn().mockResolvedValue({
    ok: status >= 200 && status < 300,
    status,
    statusText,
    text: () => Promise.resolve(body),
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

describe('api.http', () => {
  it('parses a successful JSON response', async () => {
    mockFetch(200, 'OK', JSON.stringify({ sku: 'SKU-1', requested: 2, available: 10, enough: true }))

    await expect(api.availability('SKU-1', 2)).resolves.toEqual({
      sku: 'SKU-1',
      requested: 2,
      available: 10,
      enough: true,
    })
  })

  it('uses ProblemDetail.detail for non-2xx responses', async () => {
    mockFetch(409, 'Conflict', JSON.stringify({ detail: 'insufficient stock' }))

    const failure = await api.pay('order-1').catch((error: unknown) => error)

    expect(failure).toBeInstanceOf(ApiError)
    expect((failure as ApiError).status).toBe(409)
    expect((failure as ApiError).message).toBe('insufficient stock')
  })

  it('keeps the status text when the error body is not JSON', async () => {
    mockFetch(500, 'Internal Server Error', '<html>boom</html>')

    await expect(api.cancel('order-1')).rejects.toThrow('500 Internal Server Error')
  })

  it('sends JSON for checkout requests', async () => {
    const fetchMock = mockFetch(201, 'Created', JSON.stringify({ order: { id: 'o-1' }, reservation: {} }))

    await api.checkout({ customerId: 'c-1', sku: 'SKU-1', quantity: 1, amount: 10, currency: 'CNY' })

    expect(fetchMock).toHaveBeenCalledWith(
      '/api/checkouts',
      expect.objectContaining({ method: 'POST', headers: { 'Content-Type': 'application/json' } }),
    )
  })
})
