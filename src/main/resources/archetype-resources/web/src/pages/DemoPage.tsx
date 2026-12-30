import { useState } from 'react'
import { Alert, Button, Card, Col, Descriptions, Form, Input, InputNumber, Row, Space, Statistic, Tag, Typography } from 'antd'
import { api } from '../api/http'
import type { AvailabilityResponse, CheckoutResponse } from '../api/types'

interface FormValues {
  customerId: string
  sku: string
  quantity: number
  amount: number
  currency: string
}

const initialValues: FormValues = {
  customerId: 'customer-1',
  sku: 'SKU-1',
  quantity: 1,
  amount: 100,
  currency: 'CNY',
}

/**
 * 示例页面：可用性查询 -> 创建 -> 支付/取消。它演示 web/ 如何经由 src/api 调后端并展示结果；
 * 生成真实项目后随 docs/business 一起整体替换。
 */
export default function DemoPage() {
  const [form] = Form.useForm<FormValues>()
  const [availability, setAvailability] = useState<AvailabilityResponse | null>(null)
  const [checkout, setCheckout] = useState<CheckoutResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)

  const run = async (action: () => Promise<void>) => {
    setLoading(true)
    setError(null)
    try {
      await action()
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : String(failure))
    } finally {
      setLoading(false)
    }
  }

  const queryAvailability = () =>
    run(async () => {
      const values = await form.validateFields()
      setAvailability(await api.availability(values.sku, values.quantity))
    })

  const create = () =>
    run(async () => {
      const values = await form.validateFields()
      setCheckout(await api.checkout(values))
    })

  const act = (action: 'pay' | 'cancel') =>
    run(async () => {
      if (!checkout) return
      setCheckout(action === 'pay' ? await api.pay(checkout.order.id) : await api.cancel(checkout.order.id))
    })

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <Card title="示例操作">
        <Form form={form} layout="vertical" initialValues={initialValues}>
          <Row gutter={16}>
            <Col xs={24} sm={8}>
              <Form.Item label="客户 ID" name="customerId" rules={[{ required: true, message: '请输入客户 ID' }]}>
                <Input />
              </Form.Item>
            </Col>
            <Col xs={24} sm={8}>
              <Form.Item label="SKU" name="sku" rules={[{ required: true, message: '请输入 SKU' }]}>
                <Input />
              </Form.Item>
            </Col>
            <Col xs={12} sm={4}>
              <Form.Item label="数量" name="quantity" rules={[{ required: true, message: '请输入数量' }]}>
                <InputNumber min={1} style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col xs={12} sm={4}>
              <Form.Item label="金额" name="amount" rules={[{ required: true, message: '请输入金额' }]}>
                <InputNumber min={0.01} precision={2} style={{ width: '100%' }} />
              </Form.Item>
            </Col>
          </Row>
          <Form.Item label="币种" name="currency" rules={[{ required: true, message: '请输入币种' }]}>
            <Input style={{ width: 120 }} maxLength={3} />
          </Form.Item>
        </Form>
        <Space wrap>
          <Button autoInsertSpace={false} onClick={queryAvailability} loading={loading}>
            查询可用量
          </Button>
          <Button autoInsertSpace={false} type="primary" onClick={create} loading={loading}>
            创建
          </Button>
          <Button autoInsertSpace={false} disabled={!checkout} onClick={() => act('pay')} loading={loading}>
            支付
          </Button>
          <Button autoInsertSpace={false} disabled={!checkout} danger onClick={() => act('cancel')} loading={loading}>
            取消
          </Button>
        </Space>
        {error ? <Alert style={{ marginTop: 16 }} type="error" showIcon title="请求失败" description={error} /> : null}
        {availability ? (
          <Alert
            style={{ marginTop: 16 }}
            type={availability.enough ? 'success' : 'warning'}
            showIcon
            title={'可用量：' + availability.available + '，请求：' + availability.requested}
            description={availability.enough ? '库存足够' : '库存不足'}
          />
        ) : null}
      </Card>

      {checkout ? (
        <Card title="当前结果">
          <Row gutter={16}>
            <Col xs={24} sm={12}>
              <Statistic title="订单 ID" value={checkout.order.id} />
            </Col>
            <Col xs={12} sm={6}>
              <Statistic title="订单状态" value={checkout.order.status} />
            </Col>
            <Col xs={12} sm={6}>
              <Statistic title="预占状态" value={checkout.reservation.status} />
            </Col>
          </Row>
          <Descriptions style={{ marginTop: 16 }} size="small" column={2} bordered>
            <Descriptions.Item label="客户">{checkout.order.customerId}</Descriptions.Item>
            <Descriptions.Item label="金额">
              {checkout.order.amount} {checkout.order.currency}
            </Descriptions.Item>
            <Descriptions.Item label="SKU">{checkout.reservation.sku}</Descriptions.Item>
            <Descriptions.Item label="数量">
              <Tag color="blue">{checkout.reservation.quantity}</Tag>
            </Descriptions.Item>
          </Descriptions>
        </Card>
      ) : (
        <Typography.Text type="secondary">还没有创建结果：先点“创建”。</Typography.Text>
      )}
    </Space>
  )
}
