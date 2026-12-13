# NOTICE

FitLog 是一个从 [openGym](https://github.com/DuarteSantos8/openGym)（Copyright (C) 2026 Duarte Santos，
AGPL-3.0）的数据模型与训练记录口径出发、用 Kotlin + Jetpack Compose 重新实现的本地健身记录应用。

## 许可证

本项目整体以 **GNU AGPL v3.0** 授权，全文见 [LICENSE](LICENSE)。
分发本应用（含安装包）时，须同时提供对应完整源码并保留本文件与原作者的版权声明。

## 复用了什么

- **动作库文本数据**（`app/src/main/assets/exercises.json`）：来自 openGym 的 `catalogue/`，动作 id、
  中英文名称、身体部位、器材、类别字段。openGym 自有部分由 AGPL-3.0 覆盖。
- **数据模型与统计口径**：`Workout / Entry / SetRow / Routine / week / dayPlan` 的结构语义，以及
  训练量（排除热身）、PR 判定、Epley 1RM 等计算口径，均按 openGym 的实现重写为 Kotlin。

## 第三方文本来源（MIT）

openGym 动作库中有 1,324 条动作的名称/肌群/说明来自 ExerciseDB v1（AscendAPI），经
[hasaneyldrm/exercises-dataset](https://github.com/hasaneyldrm/exercises-dataset) 引入，MIT 许可：

```
MIT License

Copyright (c) 2026 Hasan Emir Yıldırım

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation and data files (the "Software"),
to deal in the Software without restriction, including without limitation the
rights to use, copy, modify, merge, publish, distribute, sublicense, and/or
sell copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## 未包含的内容（重要）

- **不包含任何动作图片/GIF/动画**。openGym 的 `catalogue/media/**` 由 Gym visual
  （© Aliaksandr Makatserchyk）单独授权给 openGym，不受 AGPL 覆盖，禁止抽取、复用或再分发。
  如需动作媒体，须自行向 <https://gymvisual.com/> 取得许可。
- 不包含 openGym 的服务端、账号系统、云同步、AI 教练、MCP、手表端与多语言资源。
