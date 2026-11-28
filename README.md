# 宠博士 PetMate · MVP

[![CI](https://github.com/jerry8447/petmate/actions/workflows/ci.yml/badge.svg)](https://github.com/jerry8447/petmate/actions/workflows/ci.yml)

按《宠博士APP原型图.pptx》（5 屏 UI）+《宠博士APP详细设计文档 V1.0》（工程规格）全新开发。

## 结构

- `server/` — Java 17 + Spring Boot 3.2（`/api/v1`，端口 8080）：pet / reminder / ai / eco / tracking
- `app/` — Flutter 3 + Riverpod + go_router，5 Tab：问问 / 购物 / 服务 / 经验 / 我的

## 运行

本机环境（已装好）：Flutter 3.50.1（`D:\flutter`）、Temurin JDK 17.0.21（`JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot`）、Maven 3.10.2（`D:\apache-maven-3.10.2`，阿里云镜像）。

```bash
# 服务端（后台脚本：scripts/server_run_bg.ps1，日志在 C:\Users\Administrator\petmate-server-*.log）
cd server && mvn spring-boot:run        # 端口 8080

# 客户端（后台脚本：scripts/flutter_run_bg.ps1，监听 0.0.0.0:8123）
cd app && flutter pub get && flutter run -d web-server --web-port 8123
```

客户端 baseUrl 自动推导：Web 环境跟随页面主机（`:8080`），原生用安卓模拟器回环 `10.0.2.2:8080`。

## CI

GitHub Actions（`.github/workflows/ci.yml`）：push/PR 到 `main` 时自动执行
Flutter `analyze` + `test` 与服务端 Maven 编译，双 job 并行、依赖缓存。

## 许可

本项目为专有软件（见 [LICENSE](LICENSE)），未经书面许可不得复制、修改或分发。

## 设计映射

| 原型 | 页面 | 文档章节 |
|---|---|---|
| S1 问问 | AskPage | 3.2 / 6.2 / 6.4 / 6.5 / 8.1 |
| S2 购物 | MallPage | 7.2 京东选品 |
| S3 服务 | ServicePage | 7.3 美团门店 |
| S4 经验 | DiscoverPage | 7.4 小红书内容 |
| S5 我的 | ProfilePage | 4.1 / 4.2 / 11 隐私 |

> 注：设计文档 3.1 为三 Tab（AI-first），原型为五 Tab；按需求 UI 以原型为准。

## 购物模块 · 拼多多对接（7.2，多多进宝 CPS）

链路：`GET /api/v1/pets/{petId}/products?category=主粮` → 读取档案（品种/年龄/绝育/物种）
→ 生成检索关键词（如「布偶猫 绝育后成猫猫粮」）→ `PddAdapter` 调用拼多多开放平台
`pdd.ddk.goods.search`（MD5 签名 + 2s 超时 + 10 分钟缓存）→ 映射标准模型（7.1）
→ 前端按品类展示商品实拍图与「基于档案」推荐理由。

在 `server/src/main/resources/application.yml` 填入真实凭证即自动切线上：

```yaml
app:
  pdd:
    enabled: true
    client-id: "多多进宝 client_id"
    client-secret: "client_secret"
    access-token: "自用型应用 token（可选）"
    pid: "推广位 ID"
```

未启用 / 超时 / 空结果时自动回落本地兜底（按档案标签与品类过滤），卡片标注「离线兜底」；
处方类目与药品关键词由适配器直接过滤（红线 6.4）。

### CPS 转链与下单回传闭环

| 端点 | 说明 |
|---|---|
| `POST /api/v1/products/{skuId}/promote?petId=` | **CPS 转链**：`pdd.ddk.goods.promotion.url.generate`，pid 归佣金、`customParameters.uid=petId` 宠物维度归因；降级返回拼多多搜索页（mode=degraded） |
| `POST /api/v1/callbacks/order` | 订单回传入库（幂等键 bizOrderId+skuId），落 order_callback 流水 |
| `POST /api/v1/orders/sync` | 拉取 `pdd.ddk.order.list.range.get` 订单行 → `custom_parameters.uid` 回填 petId 入库（多多进宝无主动推送） |
| `GET /api/v1/orders?petId=` | 归因订单查询（「我的-订单」/转化分析） |

客户端购买动作：`promote_click` 埋点 → 转链 → `launchUrl` 跳转促链 → `order_paid` 埋点，
全部携带 pet_id（10 埋点：入口—交互—动作—转化）。注意多多进宝价格单位为「分」，适配器已统一转元。
  
