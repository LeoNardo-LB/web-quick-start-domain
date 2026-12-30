import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import DemoPage from './DemoPage'
import { api } from '../api/http'

vi.mock('../api/http', () => ({
  api: {
    availability: vi.fn(),
    checkout: vi.fn(),
    getCheckout: vi.fn(),
    pay: vi.fn(),
    cancel: vi.fn(),
  },
}))

const mocked = vi.mocked(api)

describe('DemoPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocked.availability.mockResolvedValue({ sku: 'SKU-1', requested: 1, available: 10, enough: true })
    mocked.checkout.mockResolvedValue({
      order: { id: 'ORD-1', customerId: 'customer-1', amount: 100, currency: 'CNY', status: 'CREATED' },
      reservation: { orderId: 'ORD-1', sku: 'SKU-1', quantity: 1, status: 'RESERVED' },
    })
  })

  it('queries availability with the form values', async () => {
    const user = userEvent.setup()
    render(<DemoPage />)

    await user.click(screen.getByRole('button', { name: '查询可用量' }))

    expect(mocked.availability).toHaveBeenCalledWith('SKU-1', 1)
    expect(await screen.findByText(/可用量：10/)).toBeInTheDocument()
  })

  it('creates and renders the result', async () => {
    const user = userEvent.setup()
    render(<DemoPage />)

    await user.click(screen.getByRole('button', { name: '创建' }))

    expect(mocked.checkout).toHaveBeenCalledWith({
      customerId: 'customer-1',
      sku: 'SKU-1',
      quantity: 1,
      amount: 100,
      currency: 'CNY',
    })
    expect(await screen.findByText('ORD-1')).toBeInTheDocument()
    expect(screen.getByText('RESERVED')).toBeInTheDocument()
  })

  it('shows the error detail when the request fails', async () => {
    const user = userEvent.setup()
    mocked.checkout.mockRejectedValue(new Error('insufficient stock'))
    render(<DemoPage />)

    await user.click(screen.getByRole('button', { name: '创建' }))

    expect(await screen.findByText('insufficient stock')).toBeInTheDocument()
  })
})
