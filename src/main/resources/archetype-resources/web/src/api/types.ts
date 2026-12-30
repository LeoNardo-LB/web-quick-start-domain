// 与后端 HTTP 契约一一对应的类型；字段名与 JSON 保持一致，改后端 Controller 时同步这里。
export interface AvailabilityResponse {
  sku: string
  requested: number
  available: number
  enough: boolean
}

export interface OrderResponse {
  id: string
  customerId: string
  amount: number
  currency: string
  status: string
}

export interface ReservationResponse {
  orderId: string
  sku: string
  quantity: number
  status: string
}

export interface CheckoutResponse {
  order: OrderResponse
  reservation: ReservationResponse
}

export interface CheckoutRequest {
  customerId: string
  sku: string
  quantity: number
  amount: number
  currency: string
}

/** RFC 7807 错误体：非 2xx 时优先取 detail 显示。 */
export interface ProblemDetail {
  status?: number
  title?: string
  detail?: string
}
