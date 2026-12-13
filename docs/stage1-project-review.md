# 阶段一：openGym 项目审查与 FitLog 改造方案

- 审查对象：https://github.com/DuarteSantos8/openGym
- 审查基线：`main` @ `97f0c91925106f505838e22e7cdc9ce49a323deb`（v1.4.6，2026-11-30）
- 审查方式：部分克隆（`--filter=blob:none --no-checkout`）+ 定向文件读取，**未修改原项目任何文件**，未提交任何 commit
- 本文件为文档产物，阶段一未生成任何 Android/Gradle/Kotlin 源码

---

## 0. 结论摘要（先看这一段）

1. **原项目的 Android 端不是原生应用，是 Capacitor WebView 壳**。`frontend/android/app/src/main/java/ch/duartesantos/opengym/MainActivity.java` 只有 `extends BridgeActivity` + 20 个原生插件注册，没有任何页面代码；UI 与业务逻辑 100% 在 `frontend/src`（622 个非测试 JS/JSX/TS 文件）里，由 WebView 加载打包后的 `dist/`。
2. 因此 FitLog **不能"迁移代码"，只能"迁移模型与口径"**：数据模型（`frontend/src/types/model.ts`）、统计口径（`frontend/src/lib/history.js`）、训练交互范式可以搬；实现必须用 Kotlin 重写。Android 侧可参考的 Kotlin/Compose 样板只有手表模块 `frontend/android/wear/`（14 个 .kt，与手机业务无关）。
3. **原项目已经支持纯本地离线使用**（不登录、不连服务端也能完整训练），所以"本地优先"不是新增能力，而是砍掉同步/账号后的自然结果——这一点降低了改造风险。
4. 真正值得复用的**数据资产**是动作库：`catalogue/exercises/*.json` + `frontend/src/lib/exercises-data.js` 共 **5632 个动作**（11 个体部位、12 个类别、40+ 器材），中文名在 `catalogue/i18n/zh.json`。可剥离媒体后作为 FitLog 内置动作库。
5. **两个许可证红线必须先说清**（详见 §4）：代码 AGPL-3.0；动作图片/GIF 由 Gym visual 单独授权给 openGym，**第三方不得抽取复用**。
6. 本机已具备可用的原生构建链（JDK 17 / Android SDK 35+36 / build-tools / Gradle 8.9 / Maven 仓库可达），阶段三可以直接在命令行编译出 APK，无需 Android Studio。

---

## 1. 原项目架构分析

### 1.1 规模

| 维度 | 数值 |
|---|---|
| Git 文件数 | 22,960 |
| 仓库体积 | ≈420 MB（绝大部分是动作媒体） |
| `catalogue/` | 19,700 个文件（`media/clip/*.mp4`、`media/webp/*.webp`、`exercises/*.json`、`i18n/*.json`） |
| `frontend/` | 2,463（`src` 1,594 / `android` 475 / `ios` 292 / `garmin` 48） |
| `api/` | 264（服务端 + 测试） |
| 源码语言占比 | JavaScript 29.7 MB · Swift 1.1 MB · HTML 0.85 MB · Kotlin 0.61 MB（几乎全是手表） · Java 0.60 MB（全是插件胶水） |

### 1.2 技术栈矩阵（与原目标对照）

| 层 | 原项目 | FitLog 目标 | 判定 |
|---|---|---|---|
| UI | React 19 + react-router + 自研 CSS（`index.css` + 各页 css） | Jetpack Compose + Material 3 | 重写 |
| 状态 | zustand 单例 store（`store/useStore.js`，144 KB） | ViewModel + StateFlow | 重写 |
| 本地存储 | `localStorage['gym_state_v1']` 整篇 JSON + Capacitor Filesystem 镜像 `opengym-state.json` | Room（结构化）+ DataStore（偏好） | 重写，数据模型借鉴 |
| 数据访问 | 无 DAO 层，纯内存 state + 整篇序列化 | Repository + DAO | 新建 |
| 服务端 | Node `node:http` 单文件 3,833 行，JSON 文件存储，多用户 + Passkey | 无 | 删除 |
| 同步 | `rev` 乐观并发，冲突 409 返回服务端 state 由客户端字段级合并 | 无 | 删除 |
| 原生桥 | Capacitor 8 + 20 个自研 Java 插件 | 不需要（V1 无对应功能） | 删除 |
| 构建 | Vite + `cap sync` + Gradle（含 4 个 flavor） | Gradle + AGP + Kotlin | 新建 |

### 1.3 目录地图与 V1 处置

| 目录 / 文件 | 作用 | V1 处置 |
|---|---|---|
| `frontend/src/lib/`（351 个非测试文件） | 全部业务逻辑（训练、历史、统计、进阶、识别） | **选择性借鉴**，Kotlin 重写 |
| `frontend/src/views/`（41 个页面） | Home / Plan / Workout / History / Stats / Library / Settings 等 | 参考信息架构，重写 4+1 页 |
| `frontend/src/components/`（144 个） | 通用组件（SwipeRow、Stepper、TabBar、Toast…） | 参考交互，Compose 重写 |
| `frontend/src/store/` | zustand store + 大量行为测试 | 只读参考 |
| `frontend/src/types/model.ts` | 数据模型权威定义（123 行） | **直接作为 Room 设计输入** |
| `frontend/src/locales/`、`exercise-names/`、`instr/` | 26 语言 | 只取 `zh` |
| `frontend/android/` | Capacitor 壳 + wear 模块 | 删除（wear 只作 Kotlin 样板参考） |
| `frontend/ios/`、`frontend/garmin/` | iOS / Garmin 客户端 | 删除 |
| `catalogue/` | 动作库数据 + 媒体 + 多语言 | **取 exercises + i18n/zh，弃 media** |
| `routines/` | 内置/示例训练计划 JSON（22 个） | 参考格式，可选内置 3–4 套模板 |
| `api/`、`mcp/`、`web/`、`helm/`、`kubernetes/`、`cloudflare/`、`docker-compose.yml` | 服务端、MCP、部署 | 删除 |
| `watch-zepp/`、`fastlane/`、`website/`、`scripts/` | 手表、商店元数据、官网、构建脚本 | 删除 |
| `LICENSE`、`NOTICE.md` | AGPL-3.0 + 第三方声明 | **必须保留并随分发提供** |

### 1.4 Android 端真实形态（关键判断依据）

- `MainActivity.java`：`public class MainActivity extends BridgeActivity`，只做窗口 insets 透传（把状态栏/导航栏/键盘高度写进 CSS 变量 `--native-sat/--native-sab/--native-kb`），无任何 UI。
- 注册的 20 个自研插件全部是平台能力适配：`HealthConnectPlugin`、`ChannelPlugin`、`PrintPlugin`、`SaveImagePlugin`、`RestAlertPlugin`、`LiveActivityPlugin`、`BackupFolderPlugin`、`BarIconsPlugin`、`DeviceAuthPlugin`、`OidcBrowserPlugin`、`AnimationPacksPlugin`、`NudgeCheckPlugin`、`GymReminderPlugin`、`AppIconPlugin`、`NfcTagsPlugin`、`WidgetBridgePlugin`、`WatchBridgePlugin`、`OrientationPlugin`、`ReminderSoundPlugin`、`TextScalePlugin`。
- 构建配置：`minSdk 24`、`compileSdk/targetSdk 36`；flavor = `sideload / play / fdroid / offline`；含闭源依赖（Garmin Connect IQ SDK、Play Services Wearable、ML Kit、Health Connect）。
- 手机端 **没有 Room、没有 ViewModel、没有 Compose**；Kotlin/Compose 只出现在 `wear` 模块。
- 结论：业务语义代码比例约 **12:1 在 JS 侧**，Kotlin 侧等同从零开始。

### 1.5 原数据模型（`frontend/src/types/model.ts`，节选要点）

```
SetRow   { w, r, sec, m, done, phase:'work'|'warmup', type:'straight'|'dropset'|'restpause',
           drops:[{w,r}], clusters:[{r,restSec}], rir, rpe, failure }
Entry    { id, sets:SetRow[], note }
Workout  { id, d:'YYYY-MM-DD', start, end, name, bw, routineIds[], routineId, note, entries:Entry[], vol }
Routine  { id, name, emoji, ex:[{id, sets, reps, repsMin, setsMax, sec, m, note}], folder }
State    { unit:'kg'|'lb', weekStart:0|1, workouts[], routines[],
           week:{0..6 → routineId[]}, dayPlan:{ 'YYYY-MM-DD' → routineId|'rest' }, active }
```

三个必须继承的设计语义：

1. **计划与记录是两套对象**：`Routine.ex` 只是模板槽位，`Workout.entries` 是独立落库的结果，互不引用（只存 id 快照）。
2. **排课只存指针**：`week[dayOfWeek] = [routineId]`，`dayPlan[date] = routineId | 'rest'`。改计划不动历史，改历史不动计划。
3. **一条记录 = 一天**（`d`），`start/end` 是毫秒时间戳，`vol` 是冗余缓存（可重算）。

### 1.6 业务逻辑清单（可借鉴的核心）

| 模块 | 文件 | V1 价值 |
|---|---|---|
| 训练量 | `lib/history.js:workoutVolume/sessionVolume` | **必用**：`Σ(重量×次数)`，默认**排除热身组**，递减组追加，体重动作按体重折算 |
| PR / 最好成绩 | `lib/history.js:bestWeightForEntry/bestWeightFor/beatsWeight` | **必用**：只算 `phase==='work'` 且 `done`；助力器械反向（取 min） |
| 1RM 估算 | `lib/progression.js:epley1RM = w*(1+r/30)` | 可用（统计页可选） |
| 进阶建议 | `lib/progression.js`（linear/greyskull/double/triple/undulating/density/ladder/time，含 deload 0.9 与 stall） | **V1 不用**，仅保留规则名词备后续 |
| 每周次数 | `lib/format.js:weekKey` + `lib/week-left.js` | 用其"周起始可配（周一/周日）"语义 |
| 动作历史 | `lib/history.js:sessionsFor/entriesForExercise/metricRowsForEntry` | 用于"单动作重量变化" |
| 有氧类型 | `lib/activities.js:SPORTS`（14 种）+ `lib/cardio-kind.js`（`kindOfName` 正则识别跑步机/椭圆机/单车…） | 映射为 FitLog 6 类 |
| 有氧数据 | `S.activities[id] = {d, sport, min, km?, note?, src}` | 字段直接可用（min/km/note） |
| 肌群体系 | `lib/muscles.js`：21 个肌群 + `BY_BODYPART` 权重映射 | 简化到 11 body part 即可 |
| 训练内交互 | `views/Workout.jsx`（+ 30 个行为测试） | **重点借鉴**：重量从上一次预填、组号即菜单、滑动删除+撤销、单手 stepper、实时 volume、休息计时 |

### 1.7 值得保留的训练交互设计（用户明确要求"训练记录效率"）

- 进入训练即"上一组同动作重量自动预填"，无需输入；
- 每组一行：`重量` / `次数` 两个大号 stepper，纵列排布，拇指可达；
- 组号本身是菜单（改重量单位、删组、标记热身、加备注）；
- 滑动：左滑删组（带撤销），右滑复制上一组；
- 底部进度条实时显示本次训练量与完成组数；
- 休息计时器常驻（V1 可做轻量前台计时，不做通知）；
- "临时加动作"入口在训练页顶部，不用回计划页。

### 1.8 依赖关系结论（决定删除安全性）

- `frontend/src` → 服务端：**可选**（`lib/api.js` 只在登录/同步路径调用），本地模式不触发；
- `frontend/src` → Capacitor 插件：**多路径耦合**（健康、休息提醒、小组件、手表、NFC、打印、图标包），删除插件必须同步删除对应 `lib/*.js` 调用点，否则运行时报 `registerPlugin` 失败；
- `catalogue/` → 前端：构建期由 `scripts/catalogue/*` 生成 `exercises-data.js` 与 `dist` 媒体，属**构建期依赖**，V1 只需生成一次静态资源；
- `routines/*.json` → 前端：运行时按需加载的示例计划，**无强依赖**。

---

## 2. 功能分类：保留 / 简化 / 删除

### A. 保留并复用（数据模型 + 口径级复用，Kotlin 重实现）

| 原功能 | FitLog 落点 | 复用方式 |
|---|---|---|
| 动作库（5632 条、bodyPart/equipment/category/主次肌群） | 动作库页 + 选择器 | 数据导入（剥离媒体），保留 id 与分类键 |
| 训练计划（routine + 槽位 sets/reps/weight） | 计划页 | 模型简化后重写 |
| 按星期排课 + 单日改期 + 休息日 | `week`/`dayPlan` 语义 | 语义复用（表结构见 §5） |
| 力量训练记录（一次训练多动作多组） | 训练页 | 结构复用（Session/Exercise/Set 三层） |
| 有氧记录（类型/时长/距离/备注） | 有氧记录表单 | 字段与类型划分复用 |
| 历史记录（按日期、详情、编辑、删除） | 记录页 | 交互复用 |
| 基础统计（本周次数、力量量、单动作重量曲线） | 统计页 | **公式复用**（§6） |
| 训练内高效输入（预填/stepper/滑动/实时容量） | 训练页 | 交互范式复用 |

### B. 简化后复用（V1 只保留最小子集）

| 原功能 | V1 处理 |
|---|---|
| 复杂计划（superset、金字塔组、计划递减组、计划休息秒、deload 周期、rotation 轮换、队列队列） | 只保留：动作顺序、组数、次数、参考重量、动作备注。**其余全部不做** |
| 训练进阶算法（9 种 policy + stall + deload） | **V1 不实现**（不自动加重量、不推荐重量），仅"上次重量预填" |
| 复杂动作分类（12 类别 + 40 器材 + fv 变体 + mk 机型 + nd 器械） | 保留 `bodyPart`（11）+ `equipment` 文本 + `category` 文本，仅用于筛选/展示，不做推理 |
| 肌群统计（21 肌群 + 权重 + 体图 + 恢复模型） | 不做热力图/恢复模型；统计页只到"动作级" |
| 训练辅助（RIR/RPE、力竭标记、热身组、递减组、rest-pause、单侧、计时动作、距离动作、杠铃片计算、哑铃库存、器械刻度） | V1 只保留 `重量/次数/done`；**计时动作**作为可选项（平板支撑类），其余不做 |
| 多语言（26 种） | 中文单语（可预留资源结构） |
| 主题（accent 换色、图标包、赛季主题） | Material 3 动态色 + 深浅色即可 |

### C. 删除或不迁移（第一版明确不做）

用户账号/注册登录/Passkey/OIDC、云端同步与冲突合并、服务端 `api/`、`mcp/`、Docker/Helm/K8s/Cloudflare、AI Coach（`api/coach/*`、`views/CoachChat` 等）、社区与训练师（`Community`、`Trainer`、`MyTrainer`）、成就/挑战/年度回顾（`Wrapped`、`challenges`、`prizes`、`advent`）、身体数据与照片（`Measurements`、`ProgressPhotos`、`bodyweight`）、Health Connect/Apple Health、Garmin、Zepp、Wear OS、小组件/Live Activity/NFC/打印/二维码签到、健身房地磁围栏提醒、导入导出（CSV/Hevy/Strong/FitNotes）、分享与 PDF 打印、模块开关（Modules）、引导 Tour、多健身房与器械库存、26 语言包与动作媒体。

---

## 3. 技术迁移方案

### 3.1 原则

1. **重写而非翻译**：JS 代码总量与形态不适合逐行移植；只搬"数据形状 + 计算口径 + 交互规则"。
2. **不做形式架构**：只有一个 `data/` 与 `presentation/` 的轻量分层，Repository 只在"需要跨表拼装"的地方存在。
3. **依赖最小化**：Compose BOM、Navigation Compose、Room、DataStore、Lifecycle/ViewModel、Kotlinx Serialization（仅用于动作库 JSON 导入）。不引入 Hilt、Retrofit、Coil、Paging 等。
4. **离线唯一路径**：所有功能在无网络下可用；`INTERNET` 权限不需要（动作库随 APK）。

### 3.2 技术栈映射

| 原 | 新 |
|---|---|
| zustand `useStore` | `XxxViewModel` + `StateFlow<UiState>` |
| `localStorage` 整篇 JSON | Room 8 张表（§5） |
| `localStorage` 偏好（单位/周起始/主题） | DataStore Preferences |
| 整篇 state 的 `Object.assign(DEF, saved)` 兼容 | Room `Migration` + 显式默认值，禁止破坏性迁移 |
| `vitest` + fast-check | JUnit + Turbine（状态流）+ 纯函数单测 |
| Vite 构建 | Gradle（AGP 8.x + Kotlin 2.x + KSP） |

### 3.3 模块映射（JS → Kotlin）

| 原文件 | Kotlin 对应 |
|---|---|
| `types/model.ts` | `data/local/entity/*` |
| `lib/history.js`（体积/PR/查询） | `domain/usecase/CalcVolume.kt`、`CalcPersonalRecord.kt`、`GetExerciseHistory.kt` |
| `lib/log-workout.js` | `domain/usecase/SaveWorkout.kt` + `WorkoutDraft`（内存态） |
| `lib/activities.js`、`lib/cardio-kind.js` | `domain/model/CardioType.kt`（6 类枚举） |
| `lib/muscles.js` | `data/local/entity/Exercise.kt` 的 `bodyPart` 枚举（11 值） |
| `lib/exercises.js`（搜索/匹配） | `domain/usecase/SearchExercise.kt`（名称归一化 + 前缀/子串打分） |
| `lib/progression.js` | **不迁移**（V1）；仅保留 `epley1RM` 工具函数备用 |
| `store/useStore.js`（排课解析） | `domain/usecase/GetTodayPlan.kt`（`dayPlan` → `week[dayOfWeek]` 的优先级） |

### 3.4 动作库导入方案

- 数据源：`catalogue/exercises/<id>.json`（权威）+ `frontend/src/lib/exercises-data.js`（打包后的扁平数组）；中文名：`catalogue/i18n/zh.json`。
- 生成脚本（一次性，Node 或 Python 均可，产物入 `app/src/main/assets/`）：输出 `exercises.json`，字段裁剪为
  `{id, nameZh, nameEn, bodyPart, equipment, category, primaryMuscle}`。
- 估算：5,632 条 × 约 110 字节 ≈ **600 KB**（无媒体），可接受；若中文名缺失则回退英文名。
- 首启导入：`RoomDatabase.Callback` 或 `DataStore` 标记 + 协程批量 `insertAll`（事务，约 1–2 秒）；失败可重试，不影响其它表。
- **不导入**：`img/gif` 媒体（许可限制）、`fv/mk/nd/hd/ds` 等技术标志（V1 不需要）。

### 3.5 明确不引入

WebView、Hilt、Retrofit/OkHttp、Coil、Paging、WorkManager、Room 全文搜索（FTS）、多模块 Gradle 拆分、Compose Navigation 的深层嵌套图。

---

## 4. 许可证与合规结论

| 项 | 事实 | 对 FitLog 的影响 |
|---|---|---|
| 代码许可 | **AGPL-3.0**（`LICENSE`，`frontend/package.json` 标 `AGPL-3.0-or-later`），另有 §7 "应用商店分发"附加许可 | 若 FitLog 分发（含上架/给他人安装），必须整体以 AGPL-3.0 授权、**提供完整对应源码**、保留版权与许可声明、附许可证副本。AGPL 第 13 条对"网络交互用户"亦要求提供源码（本地 App 无网络服务，实际落入分发条款） |
| 动作媒体 | `catalogue/media/**` 由 **Gym visual**（Aliaksandr Makatserchyk）授权给 openGym，**不受 AGPL 覆盖**；仓库内仅 180×180，禁止抽取/热链；商业用途需自购许可；**不得用于训练 AI 或生成内容** | **V1 不复用任何动作图片/GIF**。动作库用文字 + 分类图标/自绘色块，规避该限制 |
| 动作文本 | 1,324 条 `textSource:"exercisedb"` 来自 ExerciseDB v1（经 hasaneyldrm/exercises-dataset，**MIT**）；其余动作名/描述/翻译为 openGym 自有（AGPL） | 导入动作数据时，在 `NOTICE`/关于页保留 **MIT 声明（Copyright (c) 2026 Hasan Emir Yıldırım）** 与 AGPL 声明；中文名翻译同为 AGPL 覆盖 |
| 体图几何 | `frontend/src/lib/body-paths.js` 来自 MuscleMap（**MIT**） | V1 不做体图；若后续做，需保留 MIT 声明 |
| 其它第三方 | Capacitor、ML Kit、Garmin Connect IQ SDK（闭源）、jsQR、lean-qr、leaflet 等 | 全部随删除模块一并移除，FitLog 不引入 |

> 合规处理方式（不改需求，只做必要声明）：FitLog 仓库根目录保留 `LICENSE`（AGPL-3.0 全文）+ `NOTICE.md`（写明衍生自 openGym、原作者版权、动作文本 MIT 来源、未包含 Gym visual 媒体），App 内"关于"页展示同样信息。

---

## 5. 数据库设计（Room / SQLite）

### 5.1 ER 图

```mermaid
erDiagram
    EXERCISE ||--o{ PLAN_EXERCISE : "被计划引用"
    EXERCISE ||--o{ WORKOUT_EXERCISE : "被记录引用(可空)"
    TRAINING_PLAN ||--o{ PLAN_DAY : "排到星期"
    TRAINING_PLAN ||--o{ PLAN_EXERCISE : "包含槽位"
    WORKOUT_SESSION ||--o{ WORKOUT_EXERCISE : "包含动作"
    WORKOUT_EXERCISE ||--o{ WORKOUT_SET : "包含组"
    TRAINING_PLAN ||--o{ WORKOUT_SESSION : "来源(仅参考)"

    EXERCISE {
        TEXT id PK "内置=catalogue id，自定义=UUID"
        TEXT name "显示名(中文优先)"
        TEXT name_en
        TEXT body_part "11 个枚举值"
        TEXT equipment
        TEXT category
        TEXT primary_muscle
        INTEGER is_custom
        INTEGER is_archived
        INTEGER created_at
    }
    TRAINING_PLAN {
        INTEGER id PK
        TEXT name
        TEXT note
        INTEGER created_at
        INTEGER updated_at
    }
    PLAN_DAY {
        INTEGER id PK
        INTEGER day_of_week "1..7 唯一"
        INTEGER plan_id FK "NULL=休息日"
    }
    PLAN_EXERCISE {
        INTEGER id PK
        INTEGER plan_id FK "CASCADE"
        TEXT exercise_id FK "RESTRICT"
        INTEGER position
        INTEGER target_sets
        INTEGER target_reps
        REAL target_weight "可空"
        TEXT note
    }
    WORKOUT_SESSION {
        INTEGER id PK
        TEXT date "yyyy-MM-dd 本地日期"
        INTEGER started_at
        INTEGER finished_at
        TEXT note
        INTEGER source_plan_id FK "SET NULL"
        TEXT source_plan_name "快照"
    }
    WORKOUT_EXERCISE {
        INTEGER id PK
        INTEGER session_id FK "CASCADE"
        TEXT exercise_id FK "SET NULL"
        TEXT exercise_name "快照，必填"
        INTEGER position
        TEXT note
    }
    WORKOUT_SET {
        INTEGER id PK
        INTEGER workout_exercise_id FK "CASCADE"
        INTEGER set_index
        REAL weight "可空"
        INTEGER reps "可空"
        INTEGER duration_sec "可空(计时动作)"
        INTEGER is_warmup
        INTEGER is_completed
        TEXT note
    }
    CARDIO_RECORD {
        INTEGER id PK
        TEXT date
        TEXT type "run/incline/ride/elliptical/swim/other"
        INTEGER duration_sec
        REAL distance_km "可空"
        TEXT note
        INTEGER created_at
    }
```

### 5.2 字段说明与设计理由

**exercises（动作库）**
- `id TEXT PK`：内置动作用 catalogue 的稳定 id（如 `"0032"`），自定义动作用 UUID —— 历史记录引用不因自增主键重排而错位，也便于日后与 openGym 动作 id 对齐。
- `name` / `name_en`：中文优先，缺失回退英文；`name` 建索引用于搜索。
- `body_part`（11 值）：`upper_legs / waist / back / shoulders / upper_arms / chest / full_body / lower_legs / lower_arms / cardio / neck`（沿用原项目键名，便于导入）。
- `category` / `equipment`：原样保留为文本（不做枚举强约束，避免导入失败）。
- `is_custom` + `is_archived`：**自定义动作只做软删除**，保证"删除动作不破坏历史"；内置动作仅允许隐藏（`is_archived=1`）不允许物理删除。

**training_plans + plan_days（周计划）**
- `plan_days` 固定 7 行（`day_of_week` 唯一），`plan_id IS NULL` 即休息日 —— "设置休息日"就是置空，无需额外的 `is_rest` 列。
- V1 一天只排 1 套计划（原项目是数组），如需多套再升级到关联表。

**plan_exercises（计划槽位）**
- 只放 V1 需要的 5 个计划字段：顺序、组数、次数、参考重量、备注。原项目的 `sec/repsMin/setsMax/rest/policy/pyramid/sg` 全部不建列。
- `exercise_id` 用 `ON DELETE RESTRICT`：计划里的动作不允许被硬删除（自定义动作本身是软删除，实际不会触发）。

**workout_sessions / workout_exercises / workout_sets（力量记录）**
- `date` 用 `TEXT yyyy-MM-dd`（本地日期字符串）：与原项目 `Workout.d` 一致，避免 UTC 存储导致的"跨日错位"，且 SQLite 日期比较/分组简单高效；`started_at/finished_at` 用 epoch millis 保留精确时间。
- `source_plan_id` + `source_plan_name`：仅记录"从哪个计划开始"，计划删除后 `SET NULL`，**名称快照保留**，历史展示不受影响。
- `workout_exercises.exercise_name` **必填快照**：动作改名/删除后历史仍显示当时的名称（用户硬性要求）。
- `workout_sets`：每组一行，独立可增删改；`is_completed` 区分"做了/没做"；`is_warmup` 默认 0，为后续"排除热身"预留；`duration_sec` 供计时类动作（可选），普通动作留空。
- 训练量不存冗余列，`SUM(weight*reps)` 现算（V1 数据量小，避免缓存不一致）。

**cardio_records（有氧）**
- 与力量记录**完全独立**（不同表）：用户已明确"历史记录必须与计划独立"，有氧也不需要挂在某次力量训练上。
- `type` 6 值枚举：`run / incline / ride / elliptical / swim / other`（对应用户列出的跑步、爬坡、骑行、椭圆机、游泳、其他）。
- `distance_km` 可空（用户明确"不要将距离设为所有有氧项目必填"）。

### 5.3 索引

| 表 | 索引 | 用途 |
|---|---|---|
| exercises | `(name)`、`(body_part)`、`(is_custom)` | 搜索、分类浏览、自定义筛选 |
| plan_exercises | `(plan_id, position)` | 计划详情有序加载 |
| plan_days | `(day_of_week)` UNIQUE | 周计划查询、唯一性 |
| workout_sessions | `(date)`、`(date DESC)` | 历史列表分页、周统计范围查询 |
| workout_exercises | `(session_id)`、`(exercise_id)` | 详情加载、单动作历史 |
| workout_sets | `(workout_exercise_id)` | 组列表 |
| cardio_records | `(date)`、`(type)` | 历史与统计 |

### 5.4 删除策略汇总

| 操作 | 行为 |
|---|---|
| 删除计划 | `plan_exercises` 级联删除；`plan_days.plan_id` 置 NULL（该天变休息）；历史记录不受影响（只留 `source_plan_id=NULL` + 名称快照） |
| 删除自定义动作 | 软删除（`is_archived=1`）；历史记录与计划引用保持不变 |
| 删除历史训练 | `workout_exercises` / `workout_sets` 级联删除；不做软删除（用户显式删除即彻底删除，删除前二次确认） |
| 删除有氧记录 | 直接删除该行 |

### 5.5 升级策略

- `@Database(version = N, exportSchema = true)` + `schemas/` 目录入库；
- 只允许 **增量 Migration**（`ALTER TABLE ADD COLUMN` / 建新表 + 数据搬迁），**禁止** `fallbackToDestructiveMigration()`；
- 每次改表必须附带 Migration 单元测试（用 `Room.inMemoryDatabaseBuilder` + `MigrationTestHelper`）。

---

## 6. 统计口径（Kotlin 实现必须与之一致）

| 指标 | 口径 |
|---|---|
| 每周训练次数 | 该周内 `workout_sessions` 行数 + `cardio_records` 行数（UI 分开显示"力量 N 次 / 有氧 M 次 / 合计 N+M"） |
| 每周力量训练次数 | 该周 `workout_sessions` 行数（一次训练一行，与训练时长/动作数无关） |
| 每周有氧训练次数 | 该周 `cardio_records` 行数 |
| 有氧累计时长 | `SUM(cardio_records.duration_sec)`（周/月/全部可切换） |
| 力量训练总训练量 | `SUM(weight * reps)`，条件：`is_completed = 1 AND is_warmup = 0 AND weight > 0 AND reps > 0`；**只统计已完成记录，绝不把计划里的目标组数计入** |
| 单动作历史重量变化 | 按 `workout_exercises.exercise_id`（为空则按 `exercise_name` 快照）分组，每次 session 取该动作的最大已完成组重量，按 date 升序 |
| 周起始日 | DataStore 配置（周一/周日），影响周范围计算与分组 |

---

## 7. 目标项目目录结构

```
FitLog/
├─ app/
│  ├─ build.gradle.kts
│  └─ src/main/
│     ├─ AndroidManifest.xml
│     ├─ assets/exercises.json           # 动作库（无媒体）
│     ├─ res/                            # 主题、字符串、图标
│     └─ java/com/fitlog/
│        ├─ FitLogApp.kt                 # Application + 数据库/仓库装配
│        ├─ MainActivity.kt
│        ├─ data/
│        │  ├─ local/
│        │  │  ├─ entity/               # Exercise, TrainingPlan, PlanDay, PlanExercise,
│        │  │  │                        # WorkoutSession, WorkoutExercise, WorkoutSet, CardioRecord
│        │  │  ├─ dao/                  # 每实体一个 DAO + 统计查询 DAO
│        │  │  ├─ FitLogDatabase.kt
│        │  │  ├─ Migrations.kt
│        │  │  └─ ExerciseSeeder.kt      # assets → 首启导入
│        │  └─ repository/              # PlanRepository, WorkoutRepository, ExerciseRepository,
│        │                              # CardioRepository, StatsRepository
│        ├─ domain/
│        │  ├─ model/                   # WorkoutDraft, SetDraft, CardioType, WeekSchedule...
│        │  └─ usecase/                 # CalcVolume, CalcPersonalRecord, GetTodayPlan,
│        │                              # GetWeekStats, SearchExercise, SaveWorkout, DeletePlan
│        ├─ presentation/
│        │  ├─ home/  plan/  workout/  history/  statistics/  exercise/
│        │  └─ (each: Screen.kt + ViewModel.kt + UiState.kt)
│        ├─ navigation/FitLogNavHost.kt  # 4 个底部入口 + 动作库辅助页
│        ├─ ui/
│        │  ├─ theme/                   # Color, Type, Theme(dark/light, dynamic)
│        │  └─ components/              # NumberStepper, EmptyState, SectionCard, ConfirmDialog
│        └─ util/                       # DateUtils(周起始/ISO), Formatters
├─ build.gradle.kts / settings.gradle.kts / gradle.properties
├─ gradle/libs.versions.toml
├─ LICENSE                              # AGPL-3.0（衍生自 openGym）
├─ NOTICE.md                            # 原作者版权 + 动作文本 MIT + 未含 Gym visual 媒体
└─ docs/
   ├─ stage1-project-review.md          # 本文件
   ├─ stage2-ui-and-db.md               # 阶段二产出
   └─ db-schema.md
```

---

## 8. 开发阶段与验收

| 阶段 | 内容 | 验收（可运行验证，不只看编译） |
|---|---|---|
| 二 | UI 原型（4 主页 + 关键流程）、Room 定稿、ViewModel/Repository 接口 | 文档评审通过；ER 与字段冻结 |
| 三 | 工程骨架：Compose + M3 + 底部导航 + 主题 + Room + DataStore + 首启动作库导入 | `assembleDebug` 通过；真机/模拟器启动可见空首页 + 动作库 5632 条已入库 |
| 四-1 | 动作库（搜索/分类/详情/自定义增删改） | 搜索命中、自定义动作 CRUD、软删除后历史不受影响 |
| 四-2 | 训练计划（周计划 CRUD、休息日、动作增删与排序） | 新建/编辑/删除计划；重启后保持 |
| 四-3 | 首页（今日计划/完成状态/最近一次/快速开始） | 周计划变更后首页即时反映；无计划时显示创建入口 |
| 四-4 | 力量训练记录（从计划开始/临时加动作/组增删改/保存） | 一次训练多动作多组落库；重量预填正确 |
| 四-5 | 有氧记录（6 类、时长必填、距离可选） | 距离留空可保存 |
| 四-6 | 历史（按日期查询、详情、编辑、删除） | 改/删计划后历史不变；删动作后历史名称仍在 |
| 四-7 | 统计（周次数、有氧时长、总训练量、单动作曲线） | 用手录数据核对公式；计划数据不计入 |
| 五 | 全量回归 + 数据库升级测试 + 产出 APK | 14 项测试清单逐条通过；`assembleRelease` 产出可安装 APK |

---

## 9. 可能遇到的问题与风险

| # | 问题 | 影响 | 应对 |
|---|---|---|---|
| 1 | 原 Android 是 WebView 壳，**不存在可迁移的 Kotlin 业务代码** | 工作量 ≈ 全新原生项目（不是"改造"） | 阶段二把范围钉死在 8 张表 + 5 个页面；不做进阶/肌群/健康平台 |
| 2 | 动作媒体许可限制 | 不能照搬 openGym 的视觉资产 | 文字 + 分类图标；如确需图片，用户自行向 gymvisual.com 取得许可 |
| 3 | AGPL-3.0 传染性 | 分发即需开源与署名 | 仓库内置 `LICENSE`/`NOTICE.md`，App 内"关于"页展示；若要闭源分发，须在上架前重新评估（不是技术问题） |
| 4 | 动作库 5632 条的中文名覆盖不全 | 部分动作只能显示英文 | 导入脚本统计缺失率并在阶段二给出实际数字；缺失回退英文 |
| 5 | 5632 条动作对"轻量"定位偏重 | 首次导入耗时、选择器噪音 | 列表默认按"常用/分类"聚合 + 搜索优先；导入用单事务批量插入 |
| 6 | 本机无 Android Studio，依赖首次下载耗时 | 阶段三编译可能较慢/失败 | 已有 JDK 17 + SDK 35/36 + build-tools + Gradle 8.9；Google Maven / Maven Central / Gradle 插件仓库均可达（实测 200）；固定版本并在 `libs.versions.toml` 锁定 |
| 7 | 统计口径易跑偏（把计划计入、把热身计入） | 数据不可信 | 公式写入 usecase 单测：`SUM(weight*reps) WHERE is_completed=1 AND is_warmup=0` |
| 8 | 时区/跨日 | 训练记到错误日期 | 统一用本地 `LocalDate` 字符串存 `date`，时间戳仅作展示 |
| 9 | 用户"每组独立保存"与"草稿态"冲突 | 中途退出丢数据 | `WorkoutDraft` 存 DataStore（内存 + 落盘），保存时一次性事务写 3 张表 |
| 10 | Room 升级 | 用户数据丢失 | 只允许增量 Migration + Migration 测试；禁破坏性迁移 |

---

## 10. 需要用户确认的决策点（阶段二开始前）

1. **动作库范围**：全量 5,632 条（≈600 KB assets，中文名可能部分缺失）还是精简为常用 600–800 条？
2. **是否包含动作图片/GIF**：建议不含（许可限制）；如要含，需你自行取得 Gym visual 许可。
3. **计时类动作**（平板支撑等）：V1 是否纳入力量记录（会增加 `duration_sec` 输入路径与一组输入 UI）？
4. **休息计时器**：V1 是否要（轻量前台计时，不做通知/闹钟）？
5. **有氧与力量的关系**：两者是否在同一天的"记录"列表里合并展示（分开存储、合并展示）？
6. **语言**：仅中文，还是中英双语（影响资源与动作库字段）。
7. **周计划形态**：V1 是否只做"每周固定 + 休息日"（不做 A/B/C 轮换制与队列）？
