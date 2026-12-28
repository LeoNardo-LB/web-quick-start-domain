# 跨上下文交互模式（选型与约束）

> 本文件是业务无关的架构/工程约束指南。当前模板示例业务的实现见 [business/sample-interactions.md](business/sample-interactions.md)；改业务前读 [business/business-code-map.md](business/business-code-map.md)。

## 1. 三种交互方式

Gateway、编排、领域事件不是互斥的“架构流派”，而是回答不同问题：

| 方式 | 谁控制流程 | 本质 | 适用场景 |
|---|---|---|---|
| **Gateway / caller-owned Port + ACL** | 调用方 | 同步请求/响应；调用方定义所需接口，infrastructure 实现并翻译对方模型 | 只需要一个同步能力/数据；想隔离对方模型 |
| **Orchestration / 应用层编排 / Process Manager** | 中心协调者 | 一个 AppService 按顺序调用多个上下文，决定事务与回滚 | 一个用例跨多个上下文，需要顺序和一致结果 |
| **Domain events / choreography** | 发布者（订阅者被动） | 状态变化后发布事实，订阅者自行反应；发布者不知道订阅者 | 后续副作用、多个消费者、异步/最终一致 |
| Shared Kernel | 双向协商 | 共享一小块极稳定模型/代码 | 极小、极稳定、强耦合部分；不建议当默认 |

**Gateway 是“怎么调”，编排和领域事件是“谁控制流程”**；三者可以组合（编排可以调用 Gateway）。

## 2. 不要和 Context Mapping 关系混淆

DDD Crew 总结的 context map pattern（Partnership、Shared Kernel、Customer/Supplier、Conformist、Anticorruption Layer、Open Host Service、Published Language、Separate Ways、Big Ball of Mud）描述团队/模型边界和治理关系，不是每次调用的代码写法。

实际实现里常见的角色词：

- **Anticorruption Layer**：调用方用 Gateway 端口隔离并翻译对方模型。
- **Open Host Service + Published Language**：上下文通过公开应用服务/公开事件契约对外提供能力；契约只放 ID/基本类型。
- Shared Kernel / Conformist / Partnership / Customer/Supplier 等是关系选择，不是运行时交互机制。

## 3. 选型规则

| 你的问题 | 选哪种 |
|---|---|
| 只缺一个同步能力/数据，想隔离对方模型 | Gateway + ACL |
| 一个用例要按顺序协调多个上下文，并统一回滚 | 编排（本地事务）；跨服务才 Saga |
| 已经发生的事实要让多个订阅者反应，发布者不应知道他们 | Domain events（进程内）；跨进程用 integration event + outbox |
| 有一个极小极稳定的共享模型 | Shared Kernel；慎用 |

**默认规则**：能用单上下文用例解决就不要引入跨上下文；需要同步能力时由调用方定义最小端口，由 integration 适配器翻译；需要顺序和统一本地回滚时放在 `app.workflow.<name>` 的 `*AppService`；已发生事实用 `domain.<ctx>.event` public record，发布者不依赖订阅者。直接 import 对方 domain/Repository、共享表、跨上下文外键都是反模式，不是第四种方式。

## 4. 失败与事务语义

- **Domain event 不等于 integration event**：前者进程内通知（Spring `@EventListener`，与发布者同事务）；后者跨上下文/进程可靠送达，需要 outbox/消息基础设施。
- 同一数据源内的编排用 `@Transactional`；跨服务才需要 Saga/补偿，不要为单进程假装分布式事务。
- 领域事件的同步监听器抛异常会回滚发布方事务，因此监听器不得做不可回滚的外部副作用。
- 长流程（外部 SDK/AI 调用、多个短事务）放在 `app.workflow.<name>.*Workflow`（无 `@Transactional`）：先由 AppService 短事务写状态，事务外调用外部端口，再由 AppService 短事务写回。没有自动补偿，失败语义必须显式设计并测试。
- 跨进程、after-commit、可靠重试或 outbox 需要单独设计和审批，不要直接引入消息中间件。

## 5. 由包角色强制的边界

[architecture.md](architecture.md) 中的 ArchUnit 规则强制：普通 `app.<ctx>` 只能碰自己的 domain/app；`app.workflow.*` 不得 import domain；同步跨上下文调用只由 `infrastructure.integration.*` 实现且 public 适配器必须实现 app 端口；`domain.<ctx>.event` 必须是 public record 且字段不携带领域对象。选型讨论不能绕开这些规则。

## 6. 参考

- [Martin Fowler — Gateway (PoEAA)](https://martinfowler.com/eaaCatalog/gateway.html)
- [Martin Fowler — Bounded Context](https://martinfowler.com/bliki/BoundedContext.html)
- [DDD Crew — Context Mapping](https://github.com/ddd-crew/context-mapping)
- [Microsoft — Domain events: design and implementation](https://learn.microsoft.com/en-us/dotnet/architecture/microservices/microservice-ddd-cqrs-patterns/domain-events-design-implementation)
- [Microsoft — Anti-corruption layer pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/anti-corruption-layer)
- [microservices.io — Saga](https://microservices.io/patterns/data/saga.html)
- [microservices.io — Domain event](https://microservices.io/patterns/data/domain-event.html)
- [microservices.io — Transactional outbox](https://microservices.io/patterns/data/transactional-outbox.html)
- [Spring Modulith — Working with Application Events](https://docs.spring.io/spring-modulith/reference/events.html)
