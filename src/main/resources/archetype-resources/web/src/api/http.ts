import type {
  AvailabilityResponse,
  CheckoutRequest,
  CheckoutResponse,
  ProblemDetail,
} from './types'

/** 非 2xx 响应：保留 HTTP 状态码与服务端 detail，页面据 message 展示错误。 */
export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: { 'Content-Type': 'application/json', ...(init?.headers ?? {}) },
  })
  const text = await response.text()
  if (!response.ok) {
    let detail = response.status + ' ' + response.statusText
    try {
      const problem = JSON.parse(text) as ProblemDetail
      if (typeof problem.detail === 'string' && problem.detail.length > 0) {
        detail = problem.detail
      }
    } catch {
      // 非 JSON 的错误响应体：保留状态码与原因短语
    }
    throw new ApiError(response.status, detail)
  }
  return (text ? JSON.parse(text) : undefined) as T
}

/** 示例 API 客户端：路径与后端 Controller 一一对应，页面只经由这里发请求。 */
export const api = {
  availability: (sku: string, quantity: number) =>
    request<AvailabilityResponse>(
      '/api/checkouts/availability?sku=' + encodeURIComponent(sku) + '&quantity=' + quantity,
    ),
  checkout: (body: CheckoutRequest) =>
    request<CheckoutResponse>('/api/checkouts', { method: 'POST', body: JSON.stringify(body) }),
  getCheckout: (id: string) =>
    request<CheckoutResponse>('/api/checkouts/' + encodeURIComponent(id)),
  pay: (id: string) =>
    request<CheckoutResponse>('/api/checkouts/' + encodeURIComponent(id) + '/pay', { method: 'POST' }),
  cancel: (id: string) =>
    request<CheckoutResponse>('/api/checkouts/' + encodeURIComponent(id) + '/cancel', { method: 'POST' }),
}
