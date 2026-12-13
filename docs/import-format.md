# 导入文件格式（FitLog JSON）

App 内「计划 → 导入」可以选择一个 JSON 文件，把外部的计划与历史记录并入本地库。
整份导入在一个数据库事务里完成；失败不会留下半份数据。

## 顶层结构

```json
{
  "replaceSameDate": true,
  "plans": [ ... ],
  "week": [ ... ],
  "sessions": [ ... ],
  "cardio": [ ... ]
}
```

- `replaceSameDate`：同一天已有训练记录时是否覆盖。`true` = 先删当天记录再写入；省略或 `false` = 跳过该天（结果里计为"跳过"）。

## plans：训练计划

```json
{
  "name": "推日",
  "note": "胸部、肩部、肱三头肌",
  "exercises": [
    { "exerciseName": "蝴蝶机夹胸", "sets": 4, "reps": 15, "note": "配重块 4 块" },
    { "exerciseName": "哑铃侧平举", "sets": 4, "reps": 15, "weight": 5 }
  ]
}
```

- 同名计划已存在时整段跳过（不重复建计划，也不重复追加动作）。
- `exerciseName` 先按动作库精确匹配，再模糊匹配；都没有则自动建一条自定义动作，保证外键有效。

## week：周安排

```json
[
  { "dayOfWeek": 1 },
  { "dayOfWeek": 2, "planName": "拉日" },
  { "dayOfWeek": 3, "cardioType": "run", "cardioNote": "轻松慢跑 20~30 分钟" }
]
```

- `dayOfWeek`：1=周一 … 7=周日。
- 三者互斥：有 `planName` 是力量日；有 `cardioType` 是有氧日；都为空是休息日。
- `cardioType`：`run` / `incline` / `ride` / `elliptical` / `swim` / `other`。

## sessions：力量训练记录

```json
{
  "date": "2026-10-17",
  "planName": "推日",
  "note": "原始记录 10.17",
  "exercises": [
    {
      "exerciseName": "蝴蝶机夹胸",
      "note": "配重块 4 块",
      "sets": [
        { "reps": 15, "weight": null, "completed": true },
        { "reps": 15, "weight": null }
      ]
    }
  ]
}
```

- `date` 必须是 `yyyy-MM-dd`（本地日期）。
- `exercises` 也可写成 `items`。
- 每组字段：`weight`（kg，可空）、`reps`、`durationSec`（计时动作）、`warmup`、`completed`、`note`。
- 一组至少要有一个 `reps` 或 `durationSec`，否则该组忽略。
- 动作名会存快照，之后改动作库不影响这条记录。

## cardio：有氧记录

```json
[
  { "date": "2026-11-05", "type": "run", "minutes": 25, "distanceKm": 3.2, "note": "" }
]
```

- `minutes` 必填且大于 0；`distanceKm` 可空。

## 统计口径

- 训练量 = 所有有效组（已完成、非热身、重量>0、次数>0）的 重量 × 次数 之和。
- 只有配重块、没有 kg 数值的动作，`weight` 留空、把"配重块 N 块"写进组备注；这类组不计入训练量，但会显示在详情里。
