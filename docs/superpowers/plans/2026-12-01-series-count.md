# 剧集未看数量与小角标实施计划

执行方式：superpowers:executing-plans，当前 master 分支，不创建分支或 worktree，不自动提交。

目标：媒体库 Series 海报直接展示现有 UserData.UnplayedItemCount；大于零显示数字，零且 Played=true 显示矢量勾号，字段缺失、null 或负数隐藏。正数优先于 Played 标记，避免显示矛盾状态。

约束：标准圆圈 21dp / 11sp，长辈 30dp / 16sp；超过 99 显示 99+。白字蓝底保持。首页数量仍来自最近添加 ChildCount；长辈最近添加左上角，媒体库均右上角。继续保留现有代理、订阅、播放、分页、触摸防误触和列表位置。

- [x] 先补 SeriesCountCheck：JSON 字段解析、数量/已看/缺失/电影、卡片复用、实际列表请求仅一次且无详情查询；观察编译失败后实现。
- [x] JellyfinApi.Item 解析未看数，libraryItems 显式 EnableUserData=true；不增加数量或详情请求。
- [x] LibraryUi.PosterCard 加复用角标，bind/unbind 清空旧状态；首页圆圈同步缩小，设计稿同步示例和尺寸。
- [x] Debug + 测试包构建，在荣耀核对受控场景、真实剧集列表；清理测试包和临时截图，保留用户偏好。

验证关注：缺字段不能按零处理；ChildCount 是季数不能作未看集数；复用到电影不得残留；大于99保持99+；不对首页分组误用未看数。Android 版本 0.6.69（83）。iOS 和服务配置不变。
