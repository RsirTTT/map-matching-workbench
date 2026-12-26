# MapLab

MapLab 基于 OSM 路网，支持地图匹配和路线规划。在「地图匹配」中回放 GPS 轨迹、调整参数，用人工标注评估匹配准确率。在「路线规划」中选取起终点，对比不同算法的路线、搜索耗时和展开节点数。

[![MapLab 在上海黄浦第 33 个模拟轨迹点对比三条候选路段](docs/images/lab-match.png)](docs/images/lab-match.png)

*第 33 点位于金陵中路和龙门路附近。三条候选路段的相对得分接近，绿色为选中路段，蓝色虚线圈为搜索范围。*

| 区间标注 | 多路线规划 |
| --- | --- |
| [![选中淮海中路，预览第 60 至 82 点的区间标注](docs/images/lab-range.png)](docs/images/lab-range.png) | [![双向 A* 配合 Yen 生成三条路线并显示搜索统计](docs/images/lab-route.png)](docs/images/lab-route.png) |
| 拖动双滑块选取连续轨迹，在地图上点选路段。图中预计新增 23 个标注，保存时自动跳过已标注点。 | 本例得到 508、515 和 534 米三条路线。点击方案查看途经道路，面板展示本次搜索耗时和展开节点数。 |

<details>
<summary>展开查看早期版本的轨迹回放</summary>

![MapLab 全景：上海黄浦模拟轨迹回放、匹配参数和候选道路得分](docs/images/workbench.png)

*上海黄浦 · 240 点模拟轨迹。回放至第 67 点时，工作台选中淮海中路，偏移约 1 米。*

</details>

### 功能预览

| 框选下载 OSM 路网 | 切换卫星底图 |
| --- | --- |
| [![下载路网面板与地图上的矩形选区](docs/images/download.png)](docs/images/download.png) | [![切换至 Sentinel-2 影像，保留轨迹和候选道路](docs/images/imagery.png)](docs/images/imagery.png) |
| 点击下载图标，在地图上框选区域，确认面积后再下载入库。 | 选择 Sentinel-2 影像，路网、轨迹和回放进度保持不变。 |

| 配置 Google 卫星影像 | 查看道路详情 |
| --- | --- |
| [![Google 卫星影像的空白密钥配置弹窗](docs/images/google-key.png)](docs/images/google-key.png) | [![选中淮海中路后显示道路属性与 OSM 标签入口](docs/images/road-detail.png)](docs/images/road-detail.png) |
| 首次选择 Google 时弹出密钥配置窗口。图中尚未启用 Google，背景仍为 Sentinel-2。 | 点击路段查看编号、类型、方向和长度。与轨迹重叠时按住 Shift 点击。 |

### 从下载到查看图层

| 按点、线、面选择数据 | 调整图层样式 |
| --- | --- |
| [![展开下载类别，勾选交通设施、驾车服务、道路与建筑轮廓](docs/images/osm-categories.png)](docs/images/osm-categories.png) | [![在图层菜单中把道路改成蓝色、3 像素宽的实线](docs/images/layer-style.png)](docs/images/layer-style.png) |
| 展开类别，按需勾选子项。下载后在「图层」里控制显示。 | 点击子项右侧的彩色图标即可预览。点可调半径，线可调宽度和虚实，面可调填充、透明度和边线。 |

**查看要素详情**　打开「点 · POI 兴趣点」中的「驾车服务」，点击停车场图标，查看 OSM 编号、代表点坐标和原始标签。多个要素重叠时，可在详情框顶部切换。

[![选中上海黄浦停车场，地图高亮代表点并显示驾车服务详情](docs/images/feature-detail.png)](docs/images/feature-detail.png)

地图与路网 © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)。影像由 [EOX](https://s2maps.eu/) 提供，包含经处理的 2024 年 Copernicus Sentinel 数据。

**首次启动只建表，路网、轨迹和底图密钥表均为空。** 已有实例保留原数据。可导入自己的 TXT 或手动执行一份示例 SQL。回放和匹配无需地图密钥，下载 OSM 路网和显示在线底图需要联网。

### 本地路线规划

在左上角切到「路线规划」，依次点击地图设置起点和终点，选择单向或双向 Dijkstra、A*，设置方案上限和备选策略，再点「开始规划」。点击方案可切换里程和道路明细。蓝线是选中路线，灰线是备选路线，虚线是选点与道路之间的偏移。可交换起终点、重新取点或点击「查看全程」。切换模式会暂停回放并保留原轨迹进度。

首次使用请先下载覆盖起终点和周边的道路、转向限制。路线只基于本机已有数据和局部搜索范围计算，适合算法调试，不用于实际行车导航。[算法与限制](docs/road-track.md#本地路线规划)

## 第一次运行

以下步骤适用于 macOS 普通用户，在仓库根目录执行。启动脚本使用 Unix 用户身份和本地套接字，尚未验证 Windows。建议把仓库放在较短的路径下，以免 PostgreSQL 套接字路径过长。

### 1. 检查环境

| 工具 | 要求 | 用途 |
| --- | --- | --- |
| JDK、Maven | Java 17、Maven 3.9 | 编译和运行 Spring Boot |
| Node.js、npm | 建议 Node.js 22.12 以上 | 构建 Vue 3 和 OpenLayers |
| PostgreSQL、PostGIS | PostgreSQL 18 和匹配该版本的 PostGIS | 道路空间查询、增量导入和轨迹存储 |
| Python | Python 3.10 以上，使用标准库 | 管理本机实例和导入样本 |

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
mvn -v
node -v
npm -v
python3 --version
pg_config --version
ls "$(pg_config --sharedir)/extension/postgis.control"
```

确认 Maven 使用 Java 17，且 `pg_config` 指向 PostgreSQL 18。路网入库通过 `RETURNING OLD/NEW` 区分新增和更新。若最后一条命令找不到文件，先检查 PostGIS 是否与该 PostgreSQL 安装匹配。

### 2. 构建并启动

首次构建需要从 npm 和 Maven 仓库获取依赖。先构建前端，后端打包时会将 `frontend/dist` 一并放入 JAR。

```sh
(cd frontend && npm ci && npm run build)
(cd backend && mvn package)
```

**使用本机 PostgreSQL**。对已执行 000–009 脚本、已授权应用账号的实例，运行 `sh scripts/start-system.sh`，访问 [工作台](http://127.0.0.1:8080/)。默认连接 `127.0.0.1:5432/map_matching_workbench`，用户名 `mm_workbench_app`。可通过 `GIS_DB_URL`、`GIS_DB_USER`、`GIS_DB_PASSWORD` 覆盖连接参数。首次运行生成独立底图加密文件 `.runtime/basemap-key`，请私下备份。按 Ctrl+C 仅停止后端。本模式不管理数据库进程，不执行初始化或示例导入。

**可选的独立测试实例**。以下 Python 启停、账号和样本管理命令仅用于独立实例。

```sh
python3 scripts/workbench.py start
```

打开 [MapLab](http://127.0.0.1:5174/)。首次启动会在 `.local/workbench/` 创建独立 PostgreSQL 实例，初始化 `map_matching_workbench` 的表和索引，再启动后端。无需手工执行 SQL。请预留本机端口 5174 和 55440。

已有前端依赖和完整 Maven 缓存时，可以将上面两条构建命令换成离线版本。

```sh
(cd frontend && npm run build)
(cd backend && mvn -o -s offline-settings.xml -gs offline-settings.xml package)
```

### 3. 在路口做一次对照实验

这一步可选。服务启动后，在仓库根目录执行以下命令。它通过项目私有套接字执行 [轨迹 INSERT 示例](db/examples/insert_track.sql)，只写入一条 240 点的合成轨迹，重复执行不会新增副本。若以前导入过 13 点版本，旧记录会保留。也可以用项目库所有者在 SQL 客户端执行该文件。应用账号无权写入模拟标识列。

```sh
python3 scripts/workbench.py example
```

1. 刷新页面，选择「上海黄浦 · 路口转弯（模拟 · 240 点）」。先缩小地图，让路口周围约 1 公里的街区可见。点击「图层」右侧的下载图标，用当前视口或框选范围下载 OSM 路网。等待入库完成，定位轨迹，将进度拖到第 **33 / 240** 点。没有路网时可以回放，但没有匹配候选。
2. 搜索半径设为 60 米，连续点数设为 1，点击「应用并重算」。观察距离最近的道路。
3. 保持其他参数不变，将连续点数改成 4，再次重算。历史路网快照中，选中道路会从龙门路变为金陵中路。更新路网或调整其他参数后结果可能不同。
4. 点击「重新开始」观察转弯。橙点表示原始位置，蓝色虚线圈表示搜索半径，绿色道路为选中结果，红色道路为其他候选。点击道路可查看属性，轨迹重叠时按住 Shift 点击。

面板百分比表示当前候选之间的相对得分，不能用作真实准确率。[算法与调参指南](docs/map-matching.md) 给出了第 33 点的计算过程。

### 4. 导入自己的轨迹

准备 UTF-8 TXT 文件，坐标使用 WGS84，经度在前。以下两行可直接保存为文件。

```text
121.4750000,31.2300000,2026-12-20T02:00:00Z
121.4750300,31.2300100,2026-12-20T02:00:01Z
```

点击「导入 TXT」，保存后可在轨迹列表重新选择。每条轨迹最多 20,000 个有效点。试点范围外需要先下载对应道路。点击「图层」右侧的下载图标，选择视口或框选范围，确认后从 Overpass 下载入库。按点、线、面展开选择子类，默认只下载道路。转向限制作为道路规则单独勾选。下载后在「图层」菜单开启显示。该操作会向外部服务发送选区和类别，按类别入库。已有本机库请依次执行 [007](db/007_map_features.sql) 和 [008](db/008_feature_geometry.sql)，给应用账号授予新表的 SELECT、INSERT、UPDATE 权限。

### 5. 给轨迹点标注参考道路

暂停在一个路口，点击底栏「人工标注」。点选一条或多条实际经过的路段，再点击「保存并下一点」。也可以标记「无法判断」或「路网缺失」。[操作说明与读写接口](docs/road-track.md#人工标注)

## 技术栈与代码入口

| 层次 | 技术与职责 | 入口 |
| --- | --- | --- |
| 地图与回放 | Vue 3、Vite、OpenLayers。处理视口、图层、投影与回放 | [地图组件](frontend/src/components/CivicMap.vue) · [回放控制](frontend/src/composables/usePlayback.js) |
| 接口与业务 | Spring Boot 4、Spring MVC。校验请求，截取最近连续点 | [控制器](backend/src/main/java/org/civicgis/controller) · [匹配服务](backend/src/main/java/org/civicgis/service/impl/RoadMatchServiceImpl.java) |
| 地图匹配 | Java 17、滑动窗口 HMM、Viterbi。综合投影距离和路网连通性选路 | [RoadMatcher](backend/src/main/java/org/civicgis/domain/RoadMatcher.java) |
| 持久化 | MyBatis XML、PostgreSQL、PostGIS。按视口查路，使用 GiST 空间索引和 JSONB | [Mapper SQL](backend/src/main/resources/mapper) · [数据库脚本](db) |

[架构导读](docs/architecture.md) 串起一次单步回放的调用过程。[操作与 API 手册](docs/road-track.md) 说明 TXT 格式、历史分页、下载限制和可选底图。

### 数据库初始化顺序

[启动脚本](scripts/workbench.py) 会检查已有表，按需执行下列脚本。编号表示新库初始化顺序，已有库无需重建。建表脚本不能直接在已有表上重复执行。

| 脚本 | 用途 |
| --- | --- |
| [000](db/000_create_database.sql) | 在维护库中创建工作台数据库，仅首次建库时执行 |
| [001](db/001_road_network.sql) | 启用 PostGIS，创建道路表和空间索引 |
| [002](db/002_road_tags.sql) | 增加 OSM 原始标签列 |
| [003](db/003_gps_track.sql) | 创建轨迹表，按顺序保存采样点 |
| [004](db/004_simulated_tracks.sql) | 增加模拟轨迹唯一标识，供可选示例去重 |
| [005](db/005_basemap_key.sql) | 创建底图密钥密文表 |
| [006](db/006_point_annotations.sql) | 保存人工标注及其与具体道路的关联和几何快照 |
| [007](db/007_map_features.sql) | 交通设施、驾车服务和转向限制的分类点位、原始标签和空间索引 |
| [008](db/008_feature_geometry.sql) | 保留原有点位，扩展类别并支持线和单环面 |
| [009](db/009_esri_basemap.sql) | 为已有底图密钥表增加 Esri 支持 |

如需在已有 PostgreSQL 实例手动建库，使用有建库权限的账号在 DataGrip 连接维护库 `postgres`，开启自动提交，单独执行 [000](db/000_create_database.sql)。已有同名库时跳过此步。随后切换到 `map_matching_workbench`，使用 psql 按顺序执行 001–009，这些文件含 psql 专用命令。手动建库不会创建应用账号或配置权限。默认启动脚本管理项目自己的独立实例，无需预先手工建库。

## 日常开发

- **前端热更新**。保持后端运行，执行 `(cd frontend && npm run dev)`，打开 [开发页面](http://127.0.0.1:5173/)。开发服务器将 `/api` 转发至本机 8080 端口。使用独立测试实例时，在 `frontend/.env.development.local` 设置 `DEV_API_TARGET=http://127.0.0.1:5174`。
- **环境配置**。[公共配置](frontend/.env) 设置默认经纬度和缩放级别，[开发配置](frontend/.env.development) 设置端口和代理。个人覆盖分别写到 `frontend/.env.local` 和 `frontend/.env.development.local`，修改后重新启动 Vite。打包版需重新构建。
- **停止和更新**。执行 `python3 scripts/workbench.py stop` 会同时停止项目后端和项目数据库，保留本地数据。替换正在使用的 JAR 前先停止服务，再按构建步骤重新启动。重复执行 start 不会热更新。
- **连接数据库**。本机地址为 `127.0.0.1:55440`，数据库为 `map_matching_workbench`，业务 schema 为 `civic`。如需 DataGrip 共用应用账号，在服务运行时执行 `python3 scripts/workbench.py datagrip`。此操作会设置本机登录密码并重启后端。如需自定义或更换密码，执行 `python3 scripts/workbench.py set-password`，按提示输入两次。仅支持英文字母、数字、下划线和短横线。密码保存在 Git 忽略的 `.local/workbench/datagrip-password.txt`，启动时通过 `GIS_DB_PASSWORD` 注入 Spring Boot。

### 运行测试

```sh
(cd frontend && npm test)
(cd backend && mvn test)
python3 scripts/workbench.py test
```

前两条分别运行前端测试和 Java 单元测试。第三条依赖已缓存的 Maven 依赖，在独立的 `civic_test` 库检查空间查询、路网更新、轨迹回滚和密钥存取。默认跳过联网 Overpass 用例。

在项目库执行以下查询，改变包围盒大小，对比索引使用、实际行数和缓冲区读取量。小样本可能出现顺序扫描。

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT osm_way_id FROM civic.road_link
WHERE ST_Intersects(geom, ST_MakeEnvelope(121.47,31.22,121.475,31.225,4326))
ORDER BY osm_way_id LIMIT 401;
```

## 数据来源与使用边界

- 在线下载的路网来自 OpenStreetMap，© OpenStreetMap contributors，按 [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/) 提供。可选 SQL 中的坐标是沿上海 OSM 道路生成的模拟点。仓库不附带道路快照或轨迹文件。
- 项目仅用于本机调试，没有用户隔离。请使用脱敏轨迹，不对公网开放。不要提交 `.local/`、个人环境文件、真实轨迹或密钥。浏览器可读取所有 `VITE_` 配置。
- 未验证真实行车匹配准确率、高并发性能或生产部署。第三方地图的覆盖、授权、费用和坐标对齐需单独核实。
