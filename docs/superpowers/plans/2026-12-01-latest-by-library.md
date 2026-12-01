# 最近添加分库实施计划

> 执行方式：superpowers:executing-plans，在当前 master 分支执行，不创建 worktree，不自动提交或推送。

**Goal:** Android 按用户可见视频库展示最近添加，保留服务端分组结果。
**Architecture:** HomeFeed 保存有序分库快照，API 每库查询 Items/Latest；HomeContent 共享两种模式，HomeRail 按库保存位置，LibraryUi 绘制数字角标。
**Tech Stack:** Java、原生 Android Views、RecyclerView、OkHttp；不新增依赖。
**Spec:** [首页模式设计](../../prototype/首页模式设计.md)。

## 约束与验收关注点

- 不改 iOS、服务配置、代理、自动登录和播放链路。Android 版本递增至 0.6.65（79）。
- 每库最多 16 项，传 parentId 与 groupItems=true，不跨库混排或客户端去重；顺序及已看过滤由服务端决定。
- 排除用户 LatestItemsExcludes 和合集、播放列表、直播、文件夹等；音乐、书籍、照片属于现有视频客户端不支持的类型，亦排除。
- 空库隐藏；每个库独立浏览位置；新快照失败时保留旧内容，不伪装为空库。
- 标准为横向海报，长辈仅在无续播、无接下来时显示分库纵向大横卡。
- 集数仅数字，蓝底白字圆形；标准右上角、长辈左上角，长辈类型始终右上角，单集集号距底边 12dp。
- 最近添加卡片无播放图标，单集进入所属剧集详情。

## 任务

- [x] 先补 HomeFeed 分库快照、空分组和不可变性检查，观察失败，再实现数据结构与查询筛选。
  - 文件：HomeFeed.java、JellyfinApi.java、HomeFeedCheck.java；不改网络认证。
- [x] 接入首页缓存与按库渲染，保留独立滚动位置与标题入口。
  - 文件：MainActivity.java、HomeContent.java、HomeRail.java、LibraryUi.java。
- [x] 增加 OkHttp 拦截器 fixture 请求参数验证及界面断言，构建 Debug 和测试 APK，在荣耀验证。
  - 文件：LatestLibrariesCheck.java、LoadingTransitionCheck.java；回归 home-modes / latest-poster。
- [x] 归档验证结果，清理测试包，重新打开主 App，保留用户订阅及模式设置。

## 执行记录

2026-12-01：检查原有缓存、图片复用、触摸防误触和真机状态；荣耀在线。已确认设计稿改动保留，执行范围仅 Android 与共享文档。

分库 HomeFeed 检查先因缺少新接口失败，再实现并通过。荣耀 controlled / home-modes / latest-poster / latest-libraries-real 均 ALL_PASS；真实账号返回 2 个库、32 条最近添加（11 个 Series、5 个 Episode，余为电影）。标题箭头进入对应媒体库并返回正常，临时标准模式展示不写入设备偏好，结束恢复原长辈模式。Debug、测试 APK 与 Release 构建通过。复核未改播放与认证配置；具体检查及清理见验收记录。
