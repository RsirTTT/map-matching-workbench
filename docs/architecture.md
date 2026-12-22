# 从一次单步回放读懂工作台

建议先在「短时跳点」轨迹第 2709 点暂停，点击「下一个点」，跟踪以下调用。界面从第 1 点计数，数组下标从 0 开始。

| 步骤 | 入口 | 重点 |
|---|---|---|
| 1. 发送回放操作 | [RoadTrackPanel.vue](../frontend/src/views/RoadTrackPanel.vue) | 页面组合各模块，共享地图引用、采样点数组和可播放状态。单步调用 pauseAndSeek。 |
| 2. 构造请求 | [usePlayback.js](../frontend/src/composables/usePlayback.js) | seek 更新游标，调用 [matchingWindow](../frontend/src/utils/track.js) 截取当前点及之前的点。遇到断点停止回溯。 |
| 3. 接收输入 | [RoadMatchController.java](../backend/src/main/java/org/civicgis/controller/RoadMatchController.java) | 校验 [RoadMatch.Window](../backend/src/main/java/org/civicgis/dto/RoadMatch.java)，将请求交给服务。 |
| 4. 取得路网 | [RoadMatchServiceImpl.java](../backend/src/main/java/org/civicgis/service/impl/RoadMatchServiceImpl.java) | recentWindow 剔除跨越过大跳点的历史。调用 [RoadMapper.matchingRoads](../backend/src/main/java/org/civicgis/mapper/RoadMapper.java)，按包围盒筛选可参与匹配的道路。 |
| 5. 评分 | [RoadMatcher.java](../backend/src/main/java/org/civicgis/domain/RoadMatcher.java) | 在内存中进行候选投影和路径评分。算法不访问数据库。服务把道路几何和名称补回结果。详见[算法指南](map-matching.md)。 |
| 6. 显示 | [createTrackLayers.js](../frontend/src/map/createTrackLayers.js) | showRoadMatch 更新候选、搜索圈和投影点。切换轨迹会取消旧请求，已取消的响应不能重画旧图层。 |

## 修改功能时从哪里入手

- **轨迹导入**。在 [useTrackLibrary.js](../frontend/src/composables/useTrackLibrary.js) 看 readTrack、drawBatches 和 saveTrack。TXT 和历史记录分别解析后共用分批绘制，只有文件导入触发保存。后端 [Track](../backend/src/main/java/org/civicgis/dto/Track.java) 定义采样点、上传内容和列表摘要。[TrackServiceImpl](../backend/src/main/java/org/civicgis/service/impl/TrackServiceImpl.java) 校验坐标与时间，[TrackMapper](../backend/src/main/java/org/civicgis/mapper/TrackMapper.java) 读写 JSONB。
- **视口查询**。[useRoadViewport.js](../frontend/src/composables/useRoadViewport.js) 控制防抖、取消和分页。控制器将查询交给 RoadService，RoadServiceImpl 校验范围和分页参数，再调用 RoadMapper。按编号查不到道路时由服务返回 HTTP 404。
- **路网下载**。[RoadDownloadServiceImpl](../backend/src/main/java/org/civicgis/service/impl/RoadDownloadServiceImpl.java) 管理任务、校验快照和整理字段。[OverpassClient](../backend/src/main/java/org/civicgis/client/OverpassClient.java) 请求外部数据，[RoadImportMapper](../backend/src/main/java/org/civicgis/mapper/RoadImportMapper.java) 在下载和校验完成后用一条 SQL 原子写入并统计。下载等待期间无需持有数据库事务。
- **底图与密钥**。[CivicMap.vue](../frontend/src/components/CivicMap.vue) 管理地图生命周期和交互，[useBasemap.js](../frontend/src/composables/useBasemap.js) 管理底图选择、连接、失败回退与释放。[BasemapKeyServiceImpl](../backend/src/main/java/org/civicgis/service/impl/BasemapKeyServiceImpl.java) 处理加解密，BasemapKeyMapper 只读写密文和随机数。
- **测试**。[前端工作流测试](../frontend/test/mapWorkflow.test.js) 使用模拟请求和真实 OpenLayers 要素。[PostGIS 测试](../backend/src/test/java/org/civicgis/PostgisIntegrationTest.java) 使用项目独立测试库。启动和测试命令见 [README](../README.md)。

## 目录约定

控制器只依赖服务接口。以保存轨迹为例，按以下顺序阅读。

1. [controller/TrackController](../backend/src/main/java/org/civicgis/controller/TrackController.java) 接收 HTTP 请求，校验 [dto/Track.Upload](../backend/src/main/java/org/civicgis/dto/Track.java)。
2. [service/TrackService](../backend/src/main/java/org/civicgis/service/TrackService.java) 定义保存、列表和采样点读取三个操作。
3. [service/impl/TrackServiceImpl](../backend/src/main/java/org/civicgis/service/impl/TrackServiceImpl.java) 检查时间与坐标，将采样点序列化为 JSON，并将数据库返回的元数据转换为 Track.Summary。
4. [mapper/TrackMapper](../backend/src/main/java/org/civicgis/mapper/TrackMapper.java) 定义 MyBatis 接口，[TrackMapper.xml](../backend/src/main/resources/mapper/TrackMapper.xml) 用动态条件处理游标与来源筛选。[entity/TrackEntity](../backend/src/main/java/org/civicgis/entity/TrackEntity.java) 只映射列表需要的列，点数组按编号单独读取。

MyBatis Starter 为标有 `@Mapper` 的接口生成代理。[PostGIS 配置](../backend/src/main/resources/application-postgis.yml) 指定 XML 位置及下划线到驼峰的映射。XML 的 namespace 对应接口全名，语句 id 对应方法名，`#{...}` 绑定参数。Spring 继续管理连接池和事务。

- [路网查询](../backend/src/main/resources/mapper/RoadMapper.xml) 用 ArrayTypeHandler 读取 PostgreSQL 的节点编号数组，保留节点顺序。服务层将 GeoJSON 和节点数组转换为匹配算法的输入。
- [路网入库](../backend/src/main/resources/mapper/RoadImportMapper.xml) 和轨迹保存都在写入时返回结果，用 `affectData="true"` 标明写操作并刷新缓存。集成测试通过主动回滚轨迹保存来验证事务边界。
- [底图密钥](../backend/src/main/resources/mapper/BasemapKeyMapper.xml) 处理二进制列。避免开启会记录 SQL 参数的调试日志。

匹配算法放在 domain，外部请求放在 client，共用范围校验放在 validation。道路匹配中，RoadMapper 返回 RoadLinkEntity，RoadMatchServiceImpl 转换成算法需要的 RoadMatcher.Road，接口返回 RoadMatch.Result。数据库字段、算法模型和返回结构可分别演进。

Vue 文件按 template、script setup、style scoped 排列。纯入口 App.vue 无专属样式。共用按钮、表单和颜色保留在 style.css。OpenLayers 运行时生成的控件通过 :deep 选择，框选矩形使用 :global。组合函数保留在独立模块，方便单独测试和回收请求、定时器。

## 前端目录

| 目录 | 职责与入口 |
|---|---|
| [api](../frontend/src/api/) | [HTTP 请求与错误处理](../frontend/src/api/http.js)、[路网和匹配](../frontend/src/api/roads.js)、[轨迹读写](../frontend/src/api/tracks.js)、[底图密钥和谷歌会话](../frontend/src/api/basemaps.js) |
| [views](../frontend/src/views/) | 工作台页面，组合地图、调参区和回放栏 |
| [components](../frontend/src/components/) | 地图与下载面板，保留组件专属样式 |
| [composables](../frontend/src/composables/) | Vue 状态、请求取消、播放调度和生命周期 |
| [map](../frontend/src/map/) | OpenLayers 图层、底图适配与坐标处理 |
| [utils](../frontend/src/utils/) | TXT 解析、匹配窗口、范围校验和格式化 |
| [styles](../frontend/src/styles/) | 全局颜色、表单和通用按钮 |

以增加一个匹配参数为例，先在视图中添加输入项，再在 usePlayback 中把已应用的值传给 matchRoads。只有服务地址、请求方法或参数编码变化时才需要修改 api/roads.js。第三方 SDK 在隔离框架中运行，入口保留在 [public/provider-map.js](../frontend/public/provider-map.js)。
