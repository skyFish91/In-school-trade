# 校园闲置交易平台 · 系统实现

> 广东工业大学 · 信息管理与信息系统 · 专业综合设计
> **迭代 1–3 全部交付** ｜ Vue 3 + Spring Boot 3 + MySQL 8
> 最后更新：2026-11-11

| 指标 | 数值 |
| --- | --- |
| 后端 | 101 个 Java 文件 / 7,085 行 |
| 前端 | 27 个页面 / 约 10,900 行 |
| REST 接口 | **99 个** + 1 个 WebSocket 通道 |
| 数据库 | 28 张表 / 6 个限界上下文 |
| 用户故事 | 45 条，落地 42 条（详见第二节） |
| 自动化测试 | 3 个集成测试，覆盖三条主交易链路 |

---

## 一、快速启动

### 方式一：一键启动（推荐，适用于库已就绪）

```
双击「启动系统.bat」
```

脚本会检查并打包后端、安装前端依赖、启动两个服务、打开浏览器。**它不建库**，全新环境请先按方式二完成建库。

### 方式二：全新环境（换机 / 首次）

```bash
# 1. 建库建表（28 张表，脚本幂等）
mysql -uroot -p < db/01-schema.sql

# 2. 基础字典（分类 / 自提点 / 信用规则 / 公告）
mysql -uroot -p < db/02-seed-dict.sql

# 3. 先启动一次后端，让 DataSeeder 写入 5 个演示账号和基础物品
cd backend
../_toolchain/mvn.sh -B package -Dmaven.test.skip=true
java -jar target/campus-trade-backend-1.0.0.jar --server.port=8080
#    看到「开始初始化演示数据…」后按 Ctrl+C 停掉，再回到项目根目录
cd ..

# 4. 再灌补充演示数据（依赖上一步生成的自增 id，顺序不能颠倒）
mysql -uroot -p < db/03-seed-items.sql
mysql -uroot -p < db/05-seed-iter23.sql
mysql -uroot -p < db/07-item-covers.sql   # 商品封面 / 头像 / 证件照 / 投放照（可重复执行）

# 5. 启动前端
cd frontend
npm install
npm run dev
```

访问 http://localhost:5173

> **⚠️ 第 3 步不能省。** `03-seed-items.sql` 和 `05-seed-iter23.sql` 里硬编码了 `seller_id = 2/3/5`、`item_id = 1/8`，
> 这些 id 由 `DataSeeder` 生成。用户表为空时直接跑这两个脚本会撞 `FOREIGN KEY` 约束。
>
> `db/04-migrate-v2.sql` 只用于**从迭代 1 旧库升级**。`01-schema.sql` 已包含迭代 2/3 的全部字段
> （`pay_status`、`t_notification`、`t_pickup_slot` 等），全新环境无需执行。
> 关闭自动播种：启动参数加 `--campus.seed.enabled=false`。

### 方式三：从迭代 1 旧库升级

```bash
mysql -uroot -p < db/04-migrate-v2.sql   # 补字段、建 t_notification
mysql -uroot -p < db/05-seed-iter23.sql  # 迭代 2/3 演示数据
```

### 测试账号（密码均为 `123456`）

| 角色 | 账号 | 姓名 | 演示看点 |
| --- | --- | --- | --- |
| 买家 | `20210003` | 王同学 | 聊天议价、换物、求购、信用档案、工单、订单详情 |
| 卖家 | `20210001` | 陈同学 | 收到的换物请求、催取、自提时段、发布物品 |
| 卖家 | `20210002` | 李同学 | 已实名，可发布 |
| 卖家 | `20210004` | 赵同学 | 未实名（`auth_status = 0`），用于演示准入拦截 |
| 管理员 | `admin` | 平台管理员 | 滞留监控、工单举报、分类与自提点、信用规则、看板 |

演示数据提示：订单 4（护眼台灯）为「已投放待取件」，取件码 `405318`，已滞留 60+ 小时，可用于演示催取 / 清退；
换物请求 3（李同学用篮球换保温杯）为待回应状态。

---

## 二、迭代与故事覆盖

用户故事地图（`w1/`）共 45 条，分五层。本系统的落地情况：

| 层级 | 故事数 | 已落地 | 说明 |
| --- | --- | --- | --- |
| 必须 | 17 | **16** | 缺 A12 处理异常订单的独立处置流程，仅以「冻结」兜底 |
| 灵活 | 19 | **19** | 求购、议价、换物、信用、工单、分类/自提点维护、看板全覆盖 |
| 舒适 | 6 | 5 | 缺独立的「卖家信用看板」，信用信息目前分散在物品详情页与 `/credit` |
| 豪华 | 3 | 2 | 换物差价结算、公告推送已做；**AI 智能推荐未做** |
| **合计** | **45** | **42** | 覆盖率 93% |

迭代划分：

| 迭代 | 定位 | 故事范围 |
| --- | --- | --- |
| 迭代 1 | 最小可用闭环 | B01 B03 B08 B09 B11 B12 S01 S06 S08 S09 A01（11 条必须） |
| 迭代 2 | 补齐「必须」 | B05 实时聊天、S04 回应咨询、S07 自提时段、A03 内容审核、A10 滞留监控（5 条必须） |
| 迭代 3 | 灵活层与运营能力 | B06 议价、B07 推送、B13 异常反馈、B14–B17/S12 信用体系、B18/S03/S13/S14 换物与差价、B20 求购、A04–A08/A11 管理与运营 |

> **口径说明**：`docs/迭代2-3交付说明.md` 早期写「16 条必须全部落地」，与故事地图的 17 条对不上 ——
> 差值就是 A12。该文已同步修正为「17 条必须落地 16 条」。另注意 B04 智能推荐在故事地图中属**豪华层**，
> 不在灵活层。

---

## 三、视觉设计语言

整体采用**深森林绿 + 米白 + 亚麻 + 米金**的现代极简配色，与首页效果图一致，全站（含内页、登录注册、管理后台）共用同一套色板。

| 角色 | 色名 | 色值 | 用途 |
| --- | --- | --- | --- |
| 主色 | 森林绿·深 | `#1B3A2F` | 主按钮、链接、选中态、导航高亮 |
| 主色中 | 森林绿 | `#2F5B4A` | 渐变过渡、图表次色、进度条 |
| 主色深 | 墨绿·夜 | `#12271F` | 管理后台侧栏、登录页左屏 |
| 主色浅 | 苔绿·浅 | `#E7EFE9` | 标签底、浅色区块、表格 hover |
| 文字 | 墨绿灰 | `#1B2E26` / `#45564C` / `#87948C` | 主文字 / 次要 / 弱化 |
| 背景 | 米白 | `#F6F3EC` | 页面底色（叠加淡绿与米金径向渐变） |
| 边框 | 亚麻 | `#ECE6D9` / `#DED7C8` | 分割线、卡片描边 |
| 强调 | 米金 | `#A1864F` / `#7D6538` | 价格、信用等级、管理员入口、页脚金线 |

实现方式：

- 全套色板定义在 `frontend/src/styles/main.css` 的 `:root`，同时覆盖 Element Plus 的 `primary / success / warning / danger / info` 五组色阶（各含 light-3/5/7/8/9 与 dark-2），因此 `el-button`、`el-tag`、`el-alert` 等组件无需逐个改样式即自动跟随。
- 语义别名 `--brand / --ink / --line / --bg` 指向新色板，既有组件样式零改动。
- 组件层再做一轮统一：`.el-button` 圆角 10px、主按钮带 1px 投影，`.el-input / .el-select / .el-textarea` 聚焦时叠 3px 森林绿外环，`.el-tabs` 底线用米金 2px 收尾，`.el-pagination / .el-dialog / .el-dropdown / .el-table` 统一圆角与投影层级。
- 物品封面、用户头像、实名证件照、自提点现场照均为真实图片，统一存放在 `backend/uploads/`，由 `db/07-item-covers.sql` 一次性写入：商品图为 1000×750、4:3 裁切，头像为 400×400 圆形安全区裁切。图片处理链路见 `_toolchain/build_library.py`（中文文件名 → slug 映射、按主体位置调裁切重心）与 `_toolchain/install_covers.py`（落地文件 + 生成 SQL）。原「单字印章」版 SVG 封面仅作为历史占位保留，不再被引用。

**页面骨架**：

- 首页采用「通栏 Hero + 浮动统计卡 + 分区标题 + 大圆角网格」结构。Hero 紧贴顶栏、通栏无圆角、高 400px，主图 `/img/hero-forest.jpg`（`hero.jpg` 水平镜像，书堆落在右侧、自行车让到左边），上覆**森林绿渐变罩**（左侧 `#173a2c` 实色压深托住白字，向右依次降到 90% / 50% / 18%，渐透露出照片）。标题 58px / 字重 800 / 字距 -2px，两行「闲置 / 也值得被认真对待」；下方一行破折号收边的副标题，再往下是 420×54 的白色胶囊搜索框，右侧 42px 墨绿圆形搜索键。
- 统计卡改为**压在 Hero 右下角的四张毛玻璃浮卡**（`rgba(16,45,34,.42)` + `backdrop-filter: blur(16px) saturate(130%)`，`bottom: -32px` 越过 Hero 下沿），以白字显示在售 / 成交 / 注册同学 / 自提点数；玻璃底自带绿调，即使下半截压在米白底上仍可读，hover 时上浮 3px。≤1120px 改为静态整行、`-30px` 上浮；≤900px 两列实底卡。
- 统计条往下依次是：公告条 → **交易流程**（4 张步骤卡，编号 01–04 配 20px 金色短线，卡间用 1px 折角连接，搜索态自动隐藏）→ 商品网格 → **求购精选**（3 张需求卡 + 1 张虚线「我也要求一个」引导卡，正好填满 4 列，数据来自 `GET /api/demands`，只取 `status=0` 征集中）→ **自提网络**（左侧 4 个自提点、右侧 4 条平台保障，数据来自 `GET /api/pickup-points`）。求购与自提点接口失败时整块隐藏，不影响主列表。
- 分类改为**胶囊 chips**（1px 亚麻色描边、选中态深森林绿实心 + 米白字），排序仍是纯文字按钮。
- **全站统一森林绿**：原「首页单独换肤」机制已移除——`theme-forest` 的整套变量并入 `:root`，`Home.vue` 不再切换 `body` 类名。内页、登录注册、管理后台与首页共用同一套色板与顶栏：米白通栏（无下边框与投影）、38px 圆形墨绿 logo、导航 14.5px 深墨绿（选中仅加粗不画下划线）、右端「发布闲置」42px 墨绿胶囊；首页额外隐去 logo 文字与顶栏搜索框（搜索集中在 Hero），内页保留搜索框。登录/注册页的品牌印记同步改为圆形墨绿。
- 商品卡片：18px 圆角、1px 银贝细边，封面顶部叠一层 16% 深色渐变以保证状态角标可读，hover 时整卡上浮 4px、封面放大 1.045 倍。信息区固定为「标题两行 → 价格 + 卖家 → 成色」三段，价格用 19px 金色，与卡内其它字重拉开层级。
- 订单卡改为「一行主体 + 一行页脚」：主体左侧缩略图、中间标题与交易对象、右侧金额；页脚左放订单号与时间（等宽字体）、右放操作按钮，单卡高度从 180px 压到约 132px。
- 页面标题统一走 `.page-title`（23px）+ `.page-desc`（12.5px 次要色），替换原先与卡片小标题同级的 18px 写法。
- 全站容器宽度 1240px，页面底色统一为 `#f6f3ec` 叠两团淡绿 / 米金径向光晕（`background-attachment: fixed`），滚动时不会出现色带；管理后台侧栏用 `#12271F → #0B1813` 深绿渐变。
- 迭代 2/3 新增页面（聊天、换物、信用、滞留监控等）沿用同一套变量，未引入新色值。

---

## 四、技术栈

| 层 | 选型 | 版本 |
| --- | --- | --- |
| 前端 | Vue 3 + Vite + Element Plus + Pinia + Vue Router + Axios | Vue 3.5 / Vite 5.4 / EP 2.8 |
| 后端 | Spring Boot + MyBatis-Plus + JWT + Spring WebSocket | 3.2.10 / 3.5.7 |
| 数据库 | MySQL | 8.0.41 |
| JDK | OpenJDK | 17 |
| 构建 | Maven 3.9.9（项目自带便携版，无需全局安装） | 3.9.9 |

---

## 五、目录结构

```
系统开发/
├── 启动系统.bat              一键启动（不建库）
├── README.md                 本文件
├── docs/
│   └── 迭代2-3交付说明.md     迭代 2/3 的范围、验证与截图索引
├── _shots/                   37 张页面截图（交付用；2026-11-17 定稿，首页于 11-18 按新顶栏重拍）
├── db/
│   ├── 01-schema.sql         28 张表 DDL（幂等）+ 基础字典
│   ├── 02-seed-dict.sql      分类 / 自提点 / 信用规则 / 公告
│   ├── 03-seed-items.sql     补充示例物品（依赖 DataSeeder 的用户 id）
│   ├── 04-migrate-v2.sql     迭代 2/3 增量迁移（仅旧库需要）
│   ├── 05-seed-iter23.sql    迭代 2/3 演示数据（聊天/议价/换物/工单/滞留/收藏）
│   ├── 06-reset-pickup-demo.sql  重置核销演示数据（演示后可复原订单 5）
│   └── 07-item-covers.sql    图片入库：商品封面 / 头像 / 证件照 / 投放照（幂等）
├── 更新商品配图.bat          双击执行 07-item-covers.sql（换图后跑一次）
├── 图片/                     主人提供的原始图片（商品与头像，中文名）
├── _incoming/                收图目录与《图片需求清单.md》
├── backend/                  Spring Boot 后端
│   ├── pom.xml
│   ├── run-backend.sh        开发期启动脚本（免打包）
│   ├── uploads/              对外静态目录：item-*.jpg（28）/ avatar-*.jpg（5）/ *-demo.jpg
│   ├── src/test/java/com/campus/trade/
│   │   └── CoreFlowIntegrationTest.java   核心链路集成测试（3 个用例）
│   └── src/main/java/com/campus/trade/
│       ├── common/           统一响应、异常、用户上下文
│       ├── config/           跨域、分页插件、WebSocket、演示数据初始化
│       ├── security/         JWT 生成与拦截器
│       ├── entity/           28 个实体（对应 28 张表）
│       ├── mapper/           MyBatis-Plus Mapper
│       ├── service/          12 个业务服务（含状态机、信用、滞留监控）
│       ├── controller/       13 个 REST 控制器
│       ├── dto/              请求体
│       └── vo/               响应视图对象
├── frontend/                 Vue 3 前端
│   ├── shots.mjs             交付截图脚本（一次生成 _shots/ 下 37 张）
│   ├── reshoot-home.cjs      首页重拍脚本（1440@1.5x 整页，含懒加载滚动）
│   └── src/
│       ├── api/              接口封装 + 拦截器
│       ├── stores/           Pinia 用户状态
│       ├── router/           36 条路由记录（27 个页面）与权限守卫
│       ├── layouts/          前台布局 / 管理后台布局
│       ├── utils/img.js      上传前压缩（最大边 1280、质量 0.82）
│       └── views/            页面（含 seller/ 2 个与 admin/ 11 个）
└── _toolchain/               Maven 便携版 + 构建脚本（不影响项目本身）
```

---

## 六、已实现功能

### 买家端（14 个页面）

- **浏览与搜索**：首页分类两级筛选、关键词搜索、四种排序（最新 / 最热 / 低价 / 高价）；首页另含交易流程、求购精选、自提网络三块引导区
- **物品详情**：多图、成色、标签、卖家信用与成交数、卖家主页（评价列表）
- **聊天咨询**：WebSocket 实时会话，支持文字、图片、议价卡片；未读数汇总到铃铛
- **议价**：在会话内出价 → 卖家接受 / 拒绝 → 按议价金额下单
- **下单预定**：需实名，可同时选择自提时段（名额抢占）
- **换物**：选中「我用 X 换 Y」，可带差价；对方可接受 / 还价 / 拒绝；发起方可撤回
- **求购广场**：发布需求（预算区间）、浏览他人需求、卖家应答
- **订单**：按状态筛选、查看取件码、改约时段、催取、自助核销、差价结算
- **评价**：1–5 星评价卖家，自动结算信用分
- **信用档案**：信用分环、等级、成交统计、变动明细、收到评价
- **工单与举报**：异常反馈（同单同类去重）、独立举报
- **收藏 / 通知 / 个人中心**：资料修改、实名认证申请、修改密码

### 卖家端（2 个独立页面 + 复用买家页面）

- **发布物品**：标题、两级分类、价格、成色、描述、多图上传、标签
- **我发布的**：按状态分组统计，编辑 / 下架 / 重新上架 / 删除
- **订单处理**：确认预定、拒绝、登记投放
- **登记投放**：选自提点 + 上传现场照片 → 生成 6 位取件码
- **咨询与议价**：卖家中心消息入口、报价应答
- **换物响应**：接受 / 拒绝 / 还差价 / 接受后生成换物订单
- **评价买家**

### 管理端（11 个页面）

- **运营看板**：6 项核心指标 + 近 7 天成交趋势 + 订单状态分布 + 三类待办（待取件包裹 / 待受理工单 / 待处理举报）
- **物品审核**：通过 / 驳回（带原因），详情抽屉
- **实名审核**：查看证件照、通过 / 驳回
- **用户管理**：搜索、封禁 / 解封、信用分与实名状态一览
- **订单监控**：全量订单按状态查看
- **取件核销**：输入 6 位码 → 预览订单与双方信息 → 二次确认核销
- **滞留监控**：四级分级（正常 / ≥24h 关注 / ≥48h 催办 / ≥72h 严重），按点位与级别筛选，催取 / 冻结 / 清退
- **工单与举报**：双标签管理，可填处置说明、指定责任方并联动扣分
- **分类与自提点**：分类 / 自提点 / 自提时段三标签维护
- **信用规则**：规则分值与启停配置，即时生效
- **公告管理**：新建 / 编辑 / 删除、置顶、投放范围

---

## 七、核心业务规则

### 订单状态机

```
0 待卖家确认 ──确认──> 1 已预定 ──投放──> 2 已投放 ──核销──> 3 已完成
     │                   │                  │
     └─────取消──────────┴──────> 4 已取消  └──冻结 / 清退──> 5 异常冻结
```

物品状态联动：

| 事件 | 物品状态变化 |
| --- | --- |
| 买家下单 | 在售(2) → 已预定(3) |
| 订单取消 / 清退退回 | 已预定(3) → 在售(2) |
| 买家核销 | 已预定(3) → 已售出(5) |
| 换物请求被接受 | 双方物品 → 已预定(3) |

### 取件码

- **投放时才生成**，不在下单时生成（对应设计报告的重构结论 R1）
- 6 位数字，全局唯一，有效期 72 小时
- 一单一码，核销后置为已使用；过期置为已过期，需卖家重新投放
- 核销语句带 `AND status = 0` 条件更新，受影响行数为 0 即判定重复核销，不依赖分布式锁

### 自提时段（迭代 2）

- `t_pickup_slot`：点位 × 日期 × 时段 × 容量
- 下单与改期用条件更新抢占名额（`used_count < capacity`），取消与清退释放名额
- 当日已结束的场次不再放出；约满时提示换时段

### 议价（迭代 3）

- 报价挂在聊天会话下，卖家接受 / 拒绝 / 还价
- 卖家接受后，买家带 `bargainId` 下单，订单金额取议价价而非挂牌价

### 换物与差价（迭代 3）

- 发起：`POST /api/swaps`（giveItemId + wantItemId + priceDiff）
- 对方可接受 / 还差价 / 拒绝，发起方可在待回应时撤回
- 接受后生成 `trade_type = 3` 的换物订单并锁定双方物品
- 差价订单结算后 `pay_status = 1`，重复结算被拒

### 信用分

| 场景 | 变动 |
| --- | --- |
| 订单完成（双方） | +3 |
| 收到 5 星评价 | +5 |
| 收到 4 星评价 | +2 |
| 收到 ≤2 星评价 | −3 |
| 主动取消订单 | −2 |

区间 0–150；等级：≥90 优秀 / ≥75 良好 / ≥60 一般 / 其余受限。
分值可由管理端「信用规则」页调整，改动即时影响后续结算。
**信用分只做展示与排序，不参与下单门槛**（与报告 3.7 一致）。

### 滞留分级（迭代 2）

| 级别 | 判定 | 处置 |
| --- | --- | --- |
| 正常 | < 24h | — |
| 关注 | ≥ 24h | 催取 |
| 催办 | ≥ 48h | 催取 |
| 严重 | ≥ 72h | 清退（退回上架 / 异常冻结） |

### 准入规则

- 发布物品、提交预定均要求实名认证通过（`auth_status = 2`）
- 账号被封禁（`status = 1`）时无法发布与下单
- 不能预定自己发布的物品；同一买家对同一物品不能有多个未完结订单
- 非管理员访问 `/api/admin/**` 返回 403；非物品所有者回应换物返回 403

---

## 八、接口清单

统一响应体：`{ code, message, data }`，`code = 0` 表示成功。共 **99 个 REST 接口 + 1 个 WebSocket 通道**。

### 鉴权 `/api/auth`（6）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/register` | 注册 |
| POST | `/login` | 登录（学号 / 手机号 / admin） |
| GET | `/me` | 当前用户 |
| PUT | `/profile` | 修改资料 |
| PUT | `/password` | 修改密码 |
| POST | `/realname` | 提交实名认证 |

### 公共 `/api`（6）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/categories` | 分类树 |
| GET | `/pickup-points` | 自提点列表 |
| GET | `/announcements` | 公告 |
| GET | `/users/{id}/profile` | 卖家公开主页 |
| GET | `/stats/public` | 首页统计条（脱敏） |
| POST | `/upload` | 图片上传 |

### 物品 `/api/items`（7）

`GET /` 列表 · `GET /{id}` 详情（浏览量 +1）· `POST /` 发布 · `PUT /{id}` 编辑 · `PUT /{id}/status` 上下架 · `DELETE /{id}` 删除 · `GET /mine` 我的物品

### 收藏 `/api/favorites`（3）

`POST /{itemId}` 收藏 · `DELETE /{itemId}` 取消 · `GET /` 列表

### 订单 `/api/orders`（12）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/` | 创建预定（可带 `slotId` / `bargainId`） |
| GET | `/` | 列表（`side=buyer/seller`） |
| GET | `/{id}` | 详情（含流转记录） |
| PUT | `/{id}/confirm` | 卖家确认 |
| PUT | `/{id}/cancel` | 取消 |
| POST | `/{id}/deliver` | 登记投放，返回取件码 |
| POST | `/{id}/pickup` | 核销取件 |
| POST | `/{id}/review` | 评价 |
| GET | `/{id}/timeline` | 状态流转时间线 |
| POST | `/{id}/urge` | 催取 |
| PUT | `/{id}/slot` | 改约自提时段 |
| POST | `/{id}/settle` | 差价结算 |

### 聊天与议价 `/api/chat`（10）

`POST /sessions` 开会话 · `GET /sessions` 会话列表 · `GET /sessions/{id}` 会话详情 · `GET /sessions/{id}/messages` 历史 · `POST /sessions/{id}/messages` 发消息 · `POST /sessions/{id}/read` 已读 · `GET /unread` 未读数 · `POST /sessions/{id}/bargains` 出价 · `GET /sessions/{id}/bargains` 报价列表 · `PUT /bargains/{bargainId}/respond` 应答

### 通知 `/api/notifications`（4）

`GET /` 列表 · `GET /unread-count` 未读数 · `POST /read` 全部已读 · `POST /{id}/read` 单条已读

### 换物 `/api/swaps`（5）

`POST /` 发起 · `GET /` 列表 · `PUT /{id}/respond` 接受/还价/拒绝 · `GET /candidates/{wantItemId}` 候选物品 · `PUT /{id}/withdraw` 撤回

### 求购 `/api/demands`（5）

`POST /` 发布 · `GET /` 广场列表 · `GET /mine` 我的求购 · `PUT /{id}/close` 关闭 · `POST /{id}/respond` 应答

### 信用 `/api/credit`（2）

`GET /me` 我的信用 · `GET /users/{userId}` 他人信用

### 工单与举报 `/api/tickets`（4）

`POST /` 提工单 · `GET /` 我的工单 · `GET /{id}` 详情 · `POST /reports` 提交举报

### 自提时段 `/api/pickup-points`（1）

`GET /{pointId}/slots?days=n` 可约场次

### 管理 `/api/admin`（34）

| 分组 | 接口 |
| --- | --- |
| 看板 | `GET /stats` |
| 物品审核 | `GET /items`、`PUT /items/{id}/audit` |
| 实名审核 | `GET /auths`、`PUT /auths/{id}/audit` |
| 用户 | `GET /users`、`PUT /users/{id}/status` |
| 订单 | `GET /orders` |
| 取件核销 | `GET /pickup/preview`、`POST /pickup/verify` |
| 滞留监控 | `GET /pickup/overview`、`GET /pickup/pending`、`POST /pickup/{orderId}/remind`、`POST /pickup/{orderId}/dispose`、`POST /pickup/expire-scan` |
| 自提时段 | `GET /pickup-slots`、`POST /pickup-slots`、`DELETE /pickup-slots/{id}` |
| 工单 | `GET /tickets`、`GET /tickets/{id}`、`PUT /tickets/{id}/handle` |
| 举报 | `GET /reports`、`PUT /reports/{id}/handle` |
| 分类 | `GET /categories`、`POST /categories`、`DELETE /categories/{id}` |
| 自提点 | `GET /pickup-points`、`POST /pickup-points`、`DELETE /pickup-points/{id}` |
| 信用规则 | `GET /credit-rules`、`PUT /credit-rules/{id}` |
| 公告 | `GET /announcements`、`POST /announcements`、`DELETE /announcements/{id}` |

### WebSocket（1）

`ws://localhost:8080/ws/chat?token=<JWT>` —— 单通道，服务端主动推送消息与未读数；握手阶段校验 token，无效即拒绝。

---

## 九、数据库

- 库名：`campus_transactions`
- **28 张表**，6 个限界上下文，字符集 `utf8mb4`，引擎 InnoDB，含物理外键

| 上下文 | 表 |
| --- | --- |
| 用户 | `t_user`、`t_realname_auth`、`t_ban_record`、`t_favorite` |
| 商品 | `t_category`、`t_item`、`t_item_image`、`t_tag`、`t_item_tag`、`t_demand` |
| 交易 | `t_order`、`t_order_log`、`t_chat_session`、`t_message`、`t_bargain`、`t_swap_intent` |
| 交付 | `t_pickup_point`、`t_pickup_slot`、`t_delivery_record`、`t_pickup_code` |
| 信用 | `t_review`、`t_credit_record`、`t_credit_rule` |
| 治理 | `t_ticket`、`t_ticket_log`、`t_report`、`t_announcement`、`t_notification` |

脚本执行顺序见第一节。`01-schema.sql` 幂等：不 `DROP DATABASE`，各表先 `DROP TABLE IF EXISTS` 再建。

> 注意：`w2/db/schema.sql` 原稿中多列索引写成了 `` KEY `idx` (`a,b`) ``，反引号包住了整个列名，
> 会导致 `ERROR 1072: Key column 'a,b' doesn't exist`。本项目的 `db/01-schema.sql` 已修正为
> `` KEY `idx` (`a`,`b`) ``，共修正 40 处。

---

## 十、设计取舍

| 取舍 | 理由 |
| --- | --- |
| 取件码在投放时才生成 | 下单到投放之间可能取消，提前发码会产生无效码；投放是「物品真实存在且可交付」的锚点 |
| 订单状态用 TINYINT 0–5 而非字符串 | 索引效率高、状态机判断为整数比较；中文名在前端映射 |
| 密码用 BCrypt 而非 MD5 | 自带盐值，抗彩虹表；`spring-security-crypto` 单独引入，不引入整套 Security |
| 鉴权用拦截器 + 必要处显式 `requireUid()` | 公开接口带过期 token 访问不报错，只有真正需要身份的接口才拦截 |
| 前端用 hash 路由 | 前端独立部署时刷新不 404，无需后端配置 fallback |
| 图片存本地 `/uploads` | 不接 OSS，避免外部依赖；`/uploads/**` 由后端静态映射，前端经 Vite 代理访问 |
| 管理端物品审核通过才上架 | 校园场景需内容治理，跳过审核会带来违禁品与虚假信息风险 |
| 聊天用 Spring 原生 WebSocket 而非 STOMP | 只有单通道点对点推送，STOMP 的订阅模型属于过度设计 |
| 时段名额用条件更新而非锁 | `UPDATE ... WHERE used_count < capacity` 天然并发安全，无需 Redis 或分布式锁 |
| 演示数据分两个来源（DataSeeder + SQL） | 账号密码需 BCrypt 加密，只能走 Java；业务数据用 SQL 更易改 |

---

## 十一、已知限制

| 项 | 现状 | 建议 |
| --- | --- | --- |
| **A12 处理异常订单** | 仅 `status = 5` 冻结态 + 滞留监控的「冻结」兜底，无独立仲裁 / 退款流程界面 | 补处置单据与双方协商记录 |
| **B04 AI 智能推荐** | 未实现，需浏览 / 搜索行为埋点与召回策略 | 单独一个迭代 |
| 支付 | 模拟结算：现金订单直接标记成交，差价订单用 `pay_status` 记录 | 接入真实支付渠道 |
| 图片 | 前端上传前压缩（`utils/img.js`），后端只校验类型与大小 | 服务端二次转码与 WebP |
| 通知 | 仅站内信 + WebSocket，未接短信 / 邮件 | 接消息网关 |
| 自动化测试 | 后端 3 个集成测试覆盖三条主链路；**前端仍无 Vitest 用例** | 补前端组件测试与前端构建校验 |
| 舒适层「卖家信用看板」 | 信用信息分散在物品详情页与 `/credit`，无独立看板 | 卖家中心加一页 |

---

## 十二、验证记录

### 迭代 1（2026-11-09）

| 步骤 | 结果 |
| --- | --- |
| 买家登录 → 下单（item #2） | 订单创建成功，物品 2→3 已预定 |
| 卖家确认 | 订单 0→1，写流转记录 |
| 卖家登记投放 | 订单 1→2，生成 6 位取件码 `297743` |
| 买家核销取件 | 订单 2→3，物品 3→5 已售出 |
| 双方互评 5 星 | `myScore=5`、`peerReviewed=true` |
| 信用分 | 双方 100 → 108（完成 +3、五星 +5） |
| 管理员审核物品 #11 | 待审核 1→0，在售 9→10 |
| 管理员审核实名 #5 | 待审实名 1→0，`auth_status` 置 2 |

### 迭代 2 / 3（2026-11-10）

```
时段过滤    当日 3 场（10-12 / 14-16 / 18-20）在 21:15 请求时全部过滤，仅返回次日 3 场
聊天推送    页面停留时插入对端消息，消息数 10 → 11，文本即时可见（无刷新）
议价        ¥70 报价 → 卖家拒绝 → statusText=已拒绝
换物        accept 生成 trade_type=3 订单，双方物品置「已预定」；重复发起被拦截
差价结算    首次成功 pay_status=1，二次调用提示已完成
滞留总览    待取 2 / >24h 2 / >48h 2 / >72h 2 / 最长 80h，与明细一致
分类维护    顶级 parentId=0 新增成功；改回顶级后 parent_id 落库为 NULL
工单处理    处置说明 + 责任方扣分 → 申请人收到「工单状态更新：已解决」
越权校验    非管理员访问 /api/admin/** 返回 403；非物品所有者回应换物返回 403
```

**页面层**：37 张截图覆盖全部 27 个页面（含弹窗与状态变体），浏览器控制台报错 0 条。截图于 2026-11-17 按实拍图版界面重拍；首页 `02-首页.png` 于 2026-11-18 随新顶栏 + 通栏 Hero 重拍（`node reshoot-home.cjs`），其余 36 张未变。脚本为 `frontend/shots.mjs`：

```bash
cd frontend && node shots.mjs          # 需 MySQL/后端/前端均在运行
mysql -uroot -p < db/06-reset-pickup-demo.sql   # 15b/15c 会核销订单 5，跑完用它复原
```

**构建**：`npm run build` 通过；后端 `mvn package` 通过，101 个源文件零警告。

### 自动化测试（2026-11-11）

后端 `src/test/java/com/campus/trade/CoreFlowIntegrationTest.java`，3 个集成测试覆盖三条主链路：

| 用例 | 断言要点 |
| --- | --- |
| `orderLifecycle` | 状态机 0→1→2→3；物品 2→3→5；取件码 6 位；错码与重复核销被拒；双方信用分 +3 |
| `bargainOrder` | 报价未接受时下单被拒；接受后订单金额取 ¥70 而非挂牌价 ¥100；订单记录 `bargain_id` |
| `swapAcceptCreatesOrder` | 非物品所有者回应被拒；重复发起被拦截；接受后生成 `trade_type=3`，双方物品同时锁定 |

跑法：

```bash
cd backend && ../_toolchain/mvn.sh -B test
```

结果：`Tests run: 3, Failures: 0, Errors: 0`，BUILD SUCCESS。

测试实现要点：走真实 HTTP（MockMvc）+ 真实 MySQL，`@Transactional` 包住整个测试方法，跑完回滚，**不污染演示数据**；
用户与物品在 `@BeforeEach` 中自建（学号用 `nanoTime` 派生保证唯一），不依赖 `DataSeeder`；
断言直接走 `JdbcTemplate` 读库，绕开 MyBatis 一级缓存，避免读到事务内的旧值。

> 两处环境适配，均已在 `pom.xml` 注释说明：
> ① 排除 `mockito-core` —— 本机 JDK 17.0.12 下 Byte Buddy 内联 mock maker 无法 attach，而本项目测试不用 mock；
> ② `surefire` 设 `forkCount=0` —— 本机物理内存偏紧，fork 出的子 JVM 在初始化阶段就崩（G1 mmap failed）。

---

## 十三、开发环境备注

- 本机未安装 Maven，项目内置 `_toolchain/apache-maven-3.9.9` 便携版
- git-bash 下直接用 `mvn` 会因 MSYS 路径转换报 `ClassNotFoundException`，统一用 `_toolchain/mvn.sh` 包装脚本调用
- 依赖仓库指向 Maven Central（阿里云镜像对 maven 二进制包返回 HTML，不可用）
- 父进程可能注入 `SERVER_PORT` 环境变量，启动时显式带 `--server.port=8080` 可避免端口漂移
