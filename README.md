# FitLog

本地离线、无账号的 Android 健身记录应用。Kotlin + Jetpack Compose + Material 3 + Room，数据只存在手机里。

从 [openGym](https://github.com/DuarteSantos8/openGym) 的数据模型与训练统计口径出发，用原生技术栈重新实现；
不是它的功能移植，也不是 WebView 套壳。

## 功能

- **首页**：今天的安排（力量 / 有氧 / 休息）、今日完成、最近一次训练、本周摘要
- **训练计划**：一周七天排课（力量计划 / 有氧安排 / 休息）、计划增删改、动作增删与排序、组数/次数/参考重量
- **训练记录**：从今日计划开始或自由训练，重量/次数步进与精确输入、组间休息计时（全局可见）、
  「上次同动作」提示、`⧉` 复制上一组、实时训练量、草稿自动保存（退出不丢）
- **有氧记录**：跑步 / 爬坡 / 骑行 / 椭圆机 / 游泳 / 其他，时长必填、距离可选
- **历史**：时间线、详情、编辑、删除、按动作筛选
- **统计**：本周/本月次数与训练量、各部位周训练量、单动作重量曲线
- **动作库**：5,657 条（5,632 来自 openGym 动作库 + 本地常用动作），中英文搜索、按部位筛选、自定义动作
- **设置**：深浅色主题、配重块单片重量、默认组间休息、导入/导出备份

## 技术栈

| 层 | 实现 |
|---|---|
| UI | Jetpack Compose、Material 3、Navigation Compose |
| 状态 | ViewModel + StateFlow |
| 数据 | Room（8 张表，v1→v3 增量迁移）、DataStore（偏好与训练草稿） |
| 构建 | Gradle 8.9 + AGP 8.5.2 + Kotlin 2.0.21 + KSP |
| 最低版本 | Android 8.0（API 26），compileSdk 35 |

无网络依赖：动作库随 APK 打包，训练数据全在本地 Room。

## 构建

需要 JDK 17 与 Android SDK（platform 35、build-tools 35）。

```bash
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

本仓库没有提交 `local.properties`，请自行指定 SDK 路径：

```properties
sdk.dir=/path/to/Android/Sdk
```

## 目录结构

```
app/src/main/java/com/fitlog/
├─ data/
│  ├─ local/          Room 实体、DAO、数据库、动作导入、草稿、导入导出
│  ├─ repository/     计划 / 训练 / 有氧 / 统计 / 动作库仓库
│  └─ prefs/          设置与草稿（DataStore）
├─ domain/
│  ├─ model/          WorkoutDraft、TodayPlan、WeekStats、CardioType…
│  ├─ usecase/        训练量、1RM 等纯函数
│  └─ ai/             AiCoachService（V1 空实现，预留接口）
├─ presentation/      首页 / 计划 / 训练 / 有氧 / 历史 / 统计 / 动作库 / 设置
├─ navigation/        NavHost 与路由
└─ ui/                主题与通用组件
```

## 数据与兼容

- 计划与训练记录**完全独立**：删除计划不影响历史；历史保存动作名快照，删除动作也不丢名字
- 训练量 = 所有有效组（已完成、非热身、重量>0、次数>0）的 重量 × 次数
- 器械配重块按设置里的"每块 kg"折算（默认 5 kg/片，商用器械主流规格）
- 导入/导出格式见 [docs/import-format.md](docs/import-format.md)；备份文件可直接在新手机导入

## 许可证与来源

- 本项目以 **AGPL-3.0** 授权，见 [LICENSE](LICENSE)；分发时请保留版权与许可声明
- 动作文本来自 openGym 动作库（AGPL-3.0），其中部分来自 ExerciseDB（MIT），详见 [NOTICE.md](NOTICE.md)
- **不包含** openGym 的动作图片/动画：`catalogue/media` 由 Gym visual 单独授权，未随本项目分发

## 变更记录

见 [CHANGELOG.md](CHANGELOG.md)。
