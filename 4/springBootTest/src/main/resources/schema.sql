-- ============================================================================
-- 涂山人物志 · 首页数据结构
-- 启动时自动执行（幂等：表已存在则跳过，数据由 data.sql 用 INSERT IGNORE 补齐）
--
--   star_category    多级分类（parent_id 自关联，支持任意层级）
--   star_entry       首页档案条目（挂在叶子分类上，供展示 / 检索 / 详情）
--   star_search_log  检索日志（热门搜索词、搜索分析的数据来源）
--   star_user        登录用户（原有）
-- ============================================================================

-- 1) 多级分类 ---------------------------------------------------------------
-- level=1 为一级分类，level=2 为二级分类；parent_id=0 表示顶层。
-- 后端按 parent_id 递归组树，因此新增三级、四级分类无需改表结构。
CREATE TABLE IF NOT EXISTS star_category (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  parent_id   BIGINT       NOT NULL DEFAULT 0      COMMENT '父分类 id，0 表示一级分类',
  code        VARCHAR(48)  NOT NULL                COMMENT '分类编码（唯一，便于前端/脚本引用）',
  name        VARCHAR(48)  NOT NULL                COMMENT '分类名称',
  level       TINYINT      NOT NULL DEFAULT 1      COMMENT '层级：1 一级 / 2 二级 / …',
  icon        VARCHAR(16)  DEFAULT NULL            COMMENT '分类图标（emoji）',
  color       VARCHAR(16)  DEFAULT NULL            COMMENT '分类主色（#RRGGBB），驱动前端角标与卡片光效',
  description VARCHAR(255) DEFAULT NULL            COMMENT '分类说明',
  sort_no     INT          NOT NULL DEFAULT 0      COMMENT '同级排序（小值优先）',
  status      TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 启用 / 0 停用',
  created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_code (code),
  KEY idx_parent (parent_id),
  KEY idx_level_sort (level, sort_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='涂山档案分类表（多级）';

-- 2) 档案条目 ---------------------------------------------------------------
-- tags 用英文逗号分隔（如「呆萌,红线仙,续缘术」），检索时与 name/alias/intro 等字段一起做模糊匹配。
-- hot_score 为人工热度权重，view_count 为真实浏览计数，二者共同决定「热门推荐」排序。
CREATE TABLE IF NOT EXISTS star_entry (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  category_id BIGINT       NOT NULL                COMMENT '所属分类 id（一般挂在二级分类上）',
  name        VARCHAR(64)  NOT NULL                COMMENT '名称',
  alias       VARCHAR(128) DEFAULT NULL            COMMENT '称号 / 别名',
  glyph       VARCHAR(16)  DEFAULT NULL            COMMENT '卡片图标（emoji 或单字），avatar 为空时回退使用',
  avatar      VARCHAR(255) DEFAULT NULL            COMMENT '人物形象图（前端 /avatars/ 下的图片路径）',
  intro       TEXT                                 COMMENT '简介',
  quote       VARCHAR(255) DEFAULT NULL            COMMENT '经典台词',
  bond        VARCHAR(255) DEFAULT NULL            COMMENT '红线羁绊',
  faction     VARCHAR(64)  DEFAULT NULL            COMMENT '所属势力',
  tags        VARCHAR(255) DEFAULT NULL            COMMENT '关键词标签，英文逗号分隔',
  hot_score   INT          NOT NULL DEFAULT 0      COMMENT '热度权重（编辑推荐）',
  view_count  INT          NOT NULL DEFAULT 0      COMMENT '浏览量（详情页累加）',
  sort_no     INT          NOT NULL DEFAULT 0      COMMENT '默认排序（小值优先）',
  status      TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 上架 / 0 下架',
  created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at  DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_name (name),
  KEY idx_category (category_id, status, sort_no),
  KEY idx_hot (status, hot_score, view_count)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='涂山档案条目表';

-- 3) 检索日志 ---------------------------------------------------------------
-- 每次有关键词的检索写一条，用于「热门搜索」与后续搜索分析（失败不影响检索主流程）。
CREATE TABLE IF NOT EXISTS star_search_log (
  id           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  keyword      VARCHAR(64) NOT NULL                COMMENT '检索词',
  user_id      BIGINT      DEFAULT NULL            COMMENT '检索用户 id（未登录为 NULL）',
  result_count INT         NOT NULL DEFAULT 0      COMMENT '命中条数（用于分析零结果词）',
  created_at   DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '检索时间',
  PRIMARY KEY (id),
  KEY idx_keyword (keyword),
  KEY idx_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='涂山档案检索日志表';

-- 4) 用户表（原有，保持兼容） -------------------------------------------------
CREATE TABLE IF NOT EXISTS star_user (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  username    VARCHAR(32)  NOT NULL                COMMENT '账号',
  password    VARCHAR(128) NOT NULL                COMMENT '密码（明文存储）',
  nickname    VARCHAR(64)  DEFAULT NULL            COMMENT '昵称',
  avatar      TEXT         DEFAULT NULL            COMMENT '头像：/avatars/xxx.jpg 预设图 或 data:image/...;base64 上传图',
  status      TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 正常 / 0 停用（停用后无法登录）',
  permission  TINYINT      NOT NULL DEFAULT 1      COMMENT '权限：1 默认权限 / 0 管理员权限（0 才能看到并登录后台管理系统）',
  created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='涂山红线用户表';

-- 5) 红线仙任务 -------------------------------------------------------------
-- 苦情树下的委托告示板：reward 为完成可得情绪值，difficulty 1-3（轻缘 / 深缘 / 宿缘）。
CREATE TABLE IF NOT EXISTS star_redline_task (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  code        VARCHAR(48)  NOT NULL                COMMENT '任务编码（唯一，便于脚本引用）',
  title       VARCHAR(64)  NOT NULL                COMMENT '任务名称',
  subtitle    VARCHAR(128) DEFAULT NULL            COMMENT '副标题 / 一句话说明',
  description VARCHAR(500) DEFAULT NULL            COMMENT '委托详情',
  client      VARCHAR(48)  DEFAULT NULL            COMMENT '委托方',
  glyph       VARCHAR(16)  DEFAULT NULL            COMMENT '任务图标（emoji）',
  icon        VARCHAR(255) DEFAULT NULL            COMMENT '任务图标图片路径，icon 为空时回退 glyph',
  color       VARCHAR(16)  DEFAULT NULL            COMMENT '任务主色（#RRGGBB）',
  difficulty  TINYINT      NOT NULL DEFAULT 1      COMMENT '难度：1 轻缘 / 2 深缘 / 3 宿缘',
  reward      INT          NOT NULL DEFAULT 10     COMMENT '完成可得情绪值',
  duration    VARCHAR(32)  DEFAULT NULL            COMMENT '时限描述',
  scene       VARCHAR(48)  DEFAULT NULL            COMMENT '委托地点',
  tags        VARCHAR(255) DEFAULT NULL            COMMENT '关键词标签，英文逗号分隔',
  sort_no     INT          NOT NULL DEFAULT 0      COMMENT '排序（小值优先）',
  status      TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 可接取 / 0 下架',
  created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_task_code (code),
  KEY idx_task_status (status, sort_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='红线仙任务告示板';

-- 6) 任务接取记录 -----------------------------------------------------------
-- 一个用户对同一任务只有一条记录：status=1 进行中 / 2 已圆满。
-- 「取消接取」直接删除记录，因此可再次接取；已完成记录保留，不可回退。
CREATE TABLE IF NOT EXISTS star_task_record (
  id           BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id      BIGINT   NOT NULL                COMMENT '接取人 id',
  task_id      BIGINT   NOT NULL                COMMENT '任务 id',
  status       TINYINT  NOT NULL DEFAULT 1      COMMENT '1 进行中 / 2 已圆满',
  accepted_at  DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '接取时间',
  completed_at DATETIME DEFAULT NULL            COMMENT '完成时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_task (user_id, task_id),
  KEY idx_record_user (user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='红线仙任务接取记录';

-- 7) 用户情绪值 -------------------------------------------------------------
-- 红线仙的情绪值：完成委托累积而来，用于体现「牵线越多，心动越深」的成长。
CREATE TABLE IF NOT EXISTS star_user_emotion (
  user_id         BIGINT   NOT NULL                COMMENT '用户 id（主键）',
  emotion         INT      NOT NULL DEFAULT 0      COMMENT '当前情绪值',
  total_gain      INT      NOT NULL DEFAULT 0      COMMENT '累计获得情绪值',
  completed_count INT      NOT NULL DEFAULT 0      COMMENT '累计完成委托数',
  camp            TINYINT  NOT NULL DEFAULT 1      COMMENT '修炼阵营：1 修士 / 2 妖族',
  updated_at      DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='红线仙情绪值';

-- 8) 兑换商店商品 -----------------------------------------------------------
-- 苦情树旁的小铺：法宝 / 丹药 / 功法三柜，以情绪值为通货。
-- price 为兑换所需情绪值；stock=-1 表示不限量，>=0 表示剩余库存（兑一次减一）。
CREATE TABLE IF NOT EXISTS star_shop_item (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  code        VARCHAR(48)  NOT NULL                COMMENT '商品编码（唯一，便于脚本引用）',
  category    VARCHAR(16)  NOT NULL                COMMENT '分类：fabao 法宝 / danyao 丹药 / gongfa 功法',
  name        VARCHAR(64)  NOT NULL                COMMENT '商品名称',
  subtitle    VARCHAR(128) DEFAULT NULL            COMMENT '副标题 / 一句话说明',
  description VARCHAR(500) DEFAULT NULL            COMMENT '商品详情',
  glyph       VARCHAR(16)  DEFAULT NULL            COMMENT '商品图标（emoji）',
  icon        VARCHAR(255) DEFAULT NULL            COMMENT '商品图标图片路径，icon 为空时回退 glyph',
  color       VARCHAR(16)  DEFAULT NULL            COMMENT '商品主色（#RRGGBB），驱动前端卡片光效',
  price       INT          NOT NULL DEFAULT 10     COMMENT '兑换所需情绪值',
  exp_gain    INT          NOT NULL DEFAULT 0      COMMENT '服用/参悟可得修为（0 表示不可服用，如法宝）',
  stock       INT          NOT NULL DEFAULT -1     COMMENT '剩余库存，-1 不限量',
  tags        VARCHAR(255) DEFAULT NULL            COMMENT '关键词标签，英文逗号分隔',
  sort_no     INT          NOT NULL DEFAULT 0      COMMENT '排序（小值优先）',
  status      TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 上架 / 0 下架',
  created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_item_code (code),
  KEY idx_item_cat (category, status, sort_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='兑换商店商品表';

-- 9) 兑换记录 ---------------------------------------------------------------
-- 只增不改：兑换即扣情绪值并落一条记录；库存不为 -1 时同步减一。
-- 丹药 / 功法可在「我的主页」服用转为修为：used 1 未使用 / 2 已服用。
CREATE TABLE IF NOT EXISTS star_shop_record (
  id         BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id    BIGINT   NOT NULL                COMMENT '兑换人 id',
  item_id    BIGINT   NOT NULL                COMMENT '商品 id',
  price      INT      NOT NULL DEFAULT 0      COMMENT '成交时消耗的情绪值',
  used       TINYINT  NOT NULL DEFAULT 1      COMMENT '1 未使用 / 2 已服用（法宝无服用概念，恒为 1）',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '兑换时间',
  PRIMARY KEY (id),
  KEY idx_shop_record_user (user_id, item_id),
  KEY idx_shop_record_item (item_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='兑换商店兑换记录';

-- 10) 用户修为（2026-11-16 新增） --------------------------------------------
-- 境界（修士/妖族两线）改由「累计修为」驱动，与情绪值（商店货币）彻底分离：
--   total_cultivation 只增不减，境界永不回退；
--   修为来源：每日打坐（meditate_date 记录最近打坐日，一天一次）+ 服用丹药/参悟功法。
CREATE TABLE IF NOT EXISTS star_user_cultivation (
  user_id           BIGINT   NOT NULL                COMMENT '用户 id（主键）',
  total_cultivation INT      NOT NULL DEFAULT 0      COMMENT '累计修为（境界依据，只增不减）',
  meditate_date     DATE     DEFAULT NULL            COMMENT '最近一次打坐日期（判每日一次）',
  meditate_count    INT      NOT NULL DEFAULT 0      COMMENT '累计打坐次数',
  updated_at        DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='红线仙修为（境界驱动）';

-- 10.1) 用户头像列迁移（2026-12-11 新增，幂等） -------------------------------
-- 已有该列时报 Duplicate column，由 spring.sql.init.continue-on-error=true 忽略。
ALTER TABLE star_user
  ADD COLUMN avatar TEXT DEFAULT NULL COMMENT '头像：/avatars/xxx.jpg 预设图 或 data:image/...;base64 上传图' AFTER nickname;

-- 11) 图标图片化迁移（2026-11-20 新增，幂等） --------------------------------
-- 为任务 / 商品表补 icon 图片列。已有该列时会报 Duplicate column 错误，
-- 由 spring.sql.init.continue-on-error=true 忽略，因此可重复启动。
ALTER TABLE star_redline_task
  ADD COLUMN icon VARCHAR(255) DEFAULT NULL COMMENT '任务图标图片路径，icon 为空时回退 glyph' AFTER glyph;
ALTER TABLE star_shop_item
  ADD COLUMN icon VARCHAR(255) DEFAULT NULL COMMENT '商品图标图片路径，icon 为空时回退 glyph' AFTER glyph;

-- 12) 涂山小游戏战绩（2026-11-20 新增） --------------------------------------
-- 目前仅打地鼠（game_key='whack'）：每局结束结算一次情绪值，
-- 服务端按本表统计当日局数做限次（每日 3 局），防刷上限在 GameService 校验。
CREATE TABLE IF NOT EXISTS star_game_record (
  id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id     BIGINT   NOT NULL                COMMENT '用户 id',
  game_key    VARCHAR(32) NOT NULL DEFAULT 'whack' COMMENT '游戏标识：whack 打地鼠',
  score       INT      NOT NULL DEFAULT 0      COMMENT '本局得分',
  hits        INT      NOT NULL DEFAULT 0      COMMENT '命中次数',
  golden_hits INT      NOT NULL DEFAULT 0      COMMENT '金狐命中次数',
  duration_ms INT      NOT NULL DEFAULT 0      COMMENT '本局时长（毫秒）',
  reward      INT      NOT NULL DEFAULT 0      COMMENT '实得情绪值',
  created_at  DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_user_created (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='涂山小游戏战绩';

-- 13) 好友关系（2026-11-23 新增，我的主页·红线挚友） -------------------------
-- 双向存储：A 与 B 成为好友时写 (A,B) 与 (B,A) 两行，查「我的好友」只扫 user_id。
CREATE TABLE IF NOT EXISTS star_friend (
  id         BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id    BIGINT   NOT NULL                COMMENT '归属用户 id',
  friend_id  BIGINT   NOT NULL                COMMENT '好友用户 id',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '结缘时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_friend (user_id, friend_id),
  KEY idx_friend_of (friend_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='红线挚友（好友关系，双向两行）';

-- 14) 好友申请 ---------------------------------------------------------------
-- 同一方向的申请只有一条记录（uk_req）：同意后落 star_friend 两行并把 status 置 2；
-- 拒绝把 status 置 3、撤回删除记录，被拒后可再次发起（复用原记录改回待处理）。
CREATE TABLE IF NOT EXISTS star_friend_request (
  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  from_user_id BIGINT       NOT NULL                COMMENT '发起人 id',
  to_user_id   BIGINT       NOT NULL                COMMENT '接收人 id',
  message      VARCHAR(128) DEFAULT NULL            COMMENT '申请留言',
  status       TINYINT      NOT NULL DEFAULT 1      COMMENT '1 待处理 / 2 已同意 / 3 已拒绝',
  created_at   DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '发起时间',
  handled_at   DATETIME     DEFAULT NULL            COMMENT '处理时间（同意/拒绝）',
  PRIMARY KEY (id),
  UNIQUE KEY uk_req (from_user_id, to_user_id),
  KEY idx_req_to (to_user_id, status),
  KEY idx_req_from (from_user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='好友申请';

-- 15) 涂山拍卖行 · 拍品（2026-11-23 新增，独立页面 /auction，导航在「打地鼠」之后） ----
-- 拍品即模板：base_price 底价 / step 加价幅度 / buyout_price 一口价（0 = 无一口价）/
-- duration_min 每场时长（分钟）。runtime 三字段是当前场次状态：current_price 当前价
-- （首价 = 底价，此后每次 ≥ 当前价 + step）、leader_user_id 当前领先者、end_time 结拍时间。
-- 结拍（end_time <= now）懒结算：有领先者 → 竞价成交落 star_auction_deal；无人出价 → 流拍；
-- 结算后立刻开下一场（current_price=base_price，leader 清空，end_time=now+duration_min），永不断档。
CREATE TABLE IF NOT EXISTS star_auction_lot (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  code          VARCHAR(48)  NOT NULL                COMMENT '拍品编码（唯一，便于脚本引用）',
  name          VARCHAR(64)  NOT NULL                COMMENT '拍品名称',
  subtitle      VARCHAR(128) DEFAULT NULL            COMMENT '副标题 / 一句话说明',
  description   VARCHAR(500) DEFAULT NULL            COMMENT '拍品详情',
  glyph         VARCHAR(16)  DEFAULT NULL            COMMENT '拍品图标（emoji）',
  icon          VARCHAR(255) DEFAULT NULL            COMMENT '拍品图标图片路径，icon 为空时回退 glyph',
  color         VARCHAR(16)  DEFAULT NULL            COMMENT '拍品主色（#RRGGBB），驱动前端卡片光效',
  base_price    INT          NOT NULL DEFAULT 10     COMMENT '底价（首拍最低出价）',
  step          INT          NOT NULL DEFAULT 10     COMMENT '加价幅度（每次出价至少 +step）',
  buyout_price  INT          NOT NULL DEFAULT 0      COMMENT '一口价（0 = 不设一口价）',
  duration_min  INT          NOT NULL DEFAULT 60     COMMENT '每场拍卖时长（分钟）',
  tags          VARCHAR(255) DEFAULT NULL            COMMENT '关键词标签，英文逗号分隔',
  sort_no       INT          NOT NULL DEFAULT 0      COMMENT '排序（小值优先）',
  status        TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 上架 / 0 下架',
  current_price INT          NOT NULL DEFAULT 0      COMMENT '当前场次最高价（开拍时重置为底价）',
  leader_user_id BIGINT      DEFAULT NULL            COMMENT '当前领先者用户 id（无人出价为 NULL）',
  end_time      DATETIME     DEFAULT NULL            COMMENT '当前场次结拍时间',
  created_at    DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_lot_code (code),
  KEY idx_lot_status (status, sort_no),
  KEY idx_lot_end (end_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='涂山拍卖行拍品（模板+当前场次状态）';

-- 16) 拍卖出价流水 -----------------------------------------------------------
-- 只增不改：每次有效出价落一条（出价即扣情绪值，被超越全额退款，退款不落此表）。
CREATE TABLE IF NOT EXISTS star_auction_bid (
  id         BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
  lot_id     BIGINT   NOT NULL                COMMENT '拍品 id',
  user_id    BIGINT   NOT NULL                COMMENT '出价人 id',
  amount     INT      NOT NULL DEFAULT 0      COMMENT '出价（情绪值）',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '出价时间',
  PRIMARY KEY (id),
  KEY idx_bid_lot (lot_id, created_at),
  KEY idx_bid_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='拍卖行出价流水';

-- 17) 拍卖成交 / 流拍留档 ------------------------------------------------------
-- 只增不改：结拍懒结算或一口价成交时落一条。deal_type：1 竞价成交 / 2 一口价 / 3 流拍。
-- 「我的夺宝」= winner_user_id = 我的 1/2 记录；流拍仅作行史，winner 为 NULL。
CREATE TABLE IF NOT EXISTS star_auction_deal (
  id            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  lot_id        BIGINT      NOT NULL                COMMENT '拍品 id',
  name          VARCHAR(64) NOT NULL                COMMENT '拍品名称快照（轮转重开后 lot 行会复用）',
  glyph         VARCHAR(16) DEFAULT NULL            COMMENT '拍品图标快照',
  color         VARCHAR(16) DEFAULT NULL            COMMENT '拍品主色快照',
  price         INT         NOT NULL DEFAULT 0      COMMENT '成交价（流拍为 0）',
  deal_type     TINYINT     NOT NULL DEFAULT 1      COMMENT '1 竞价成交 / 2 一口价 / 3 流拍',
  winner_user_id BIGINT     DEFAULT NULL            COMMENT '得主用户 id（流拍为 NULL）',
  created_at    DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '成交 / 流拍时间',
  PRIMARY KEY (id),
  KEY idx_deal_winner (winner_user_id),
  KEY idx_deal_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='拍卖行成交/流拍留档';

-- 18) 副本模板（2026-12-11 新增，独立页面 /dungeon） -------------------------
-- 副本 = 一场对战模板：boss 属性 + 境界门槛 + 每日次数 + 通关奖励。
-- min_cultivation 为该副本的累计修为门槛（境界由 RealmLadder 换算成境界名展示）。
CREATE TABLE IF NOT EXISTS star_dungeon (
  id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  code               VARCHAR(48)  NOT NULL                COMMENT '副本编码（唯一，便于脚本引用）',
  name               VARCHAR(64)  NOT NULL                COMMENT '副本名称',
  subtitle           VARCHAR(128) DEFAULT NULL            COMMENT '副标题 / 一句话说明',
  description        VARCHAR(500) DEFAULT NULL            COMMENT '副本详情',
  boss_name          VARCHAR(64)  NOT NULL                COMMENT '首领名称',
  boss_glyph         VARCHAR(16)  DEFAULT NULL            COMMENT '首领图标（emoji），boss_icon 为空时回退',
  boss_icon          VARCHAR(255) DEFAULT NULL            COMMENT '首领立绘路径（public/avatars 下的图片）',
  boss_color         VARCHAR(16)  DEFAULT NULL            COMMENT '副本主色（#RRGGBB），驱动卡片与血条光效',
  boss_hp            INT          NOT NULL DEFAULT 200    COMMENT '首领血量',
  boss_atk           INT          NOT NULL DEFAULT 12     COMMENT '首领基础攻击（每回合 +8% 狂怒，最高 2.5 倍）',
  min_cultivation    INT          NOT NULL DEFAULT 0      COMMENT '进入门槛（累计修为）',
  reward_emotion     INT          NOT NULL DEFAULT 0      COMMENT '通关奖励情绪值',
  reward_cultivation INT          NOT NULL DEFAULT 0      COMMENT '通关奖励修为',
  daily_limit        INT          NOT NULL DEFAULT 3      COMMENT '每日挑战次数',
  sort_no            INT          NOT NULL DEFAULT 0      COMMENT '排序（小值优先）',
  status             TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 开放 / 0 关闭',
  created_at         DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dungeon_code (code),
  KEY idx_dungeon_status (status, sort_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='涂山秘境副本模板';

-- 19) 副本对战记录（每场一行，服务端权威推进） --------------------------------
-- status：1 战斗中 / 2 通关 / 3 阵亡 / 4 撤退。
-- 战斗过程不由前端上报伤害，全部由后端按回合结算，前端只发「这一回合用什么招式」。
CREATE TABLE IF NOT EXISTS star_dungeon_run (
  id            BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id       BIGINT   NOT NULL                COMMENT '挑战者 id',
  dungeon_id    BIGINT   NOT NULL                COMMENT '副本 id',
  player_hp     INT      NOT NULL DEFAULT 0      COMMENT '我方剩余血量',
  player_max_hp INT      NOT NULL DEFAULT 0      COMMENT '我方血量上限（按修为换算）',
  boss_hp       INT      NOT NULL DEFAULT 0      COMMENT '首领剩余血量',
  boss_max_hp   INT      NOT NULL DEFAULT 0      COMMENT '首领血量上限',
  round_no      INT      NOT NULL DEFAULT 0      COMMENT '已进行回合数',
  attack_bonus  INT      NOT NULL DEFAULT 0      COMMENT '本场功法提供的攻击加成',
  status        TINYINT  NOT NULL DEFAULT 1      COMMENT '1 战斗中 / 2 通关 / 3 阵亡 / 4 撤退',
  damage_dealt  INT      NOT NULL DEFAULT 0      COMMENT '累计造成伤害',
  damage_taken  INT      NOT NULL DEFAULT 0      COMMENT '累计受到伤害',
  created_at    DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '开始时间',
  finished_at   DATETIME DEFAULT NULL            COMMENT '结束时间',
  PRIMARY KEY (id),
  KEY idx_run_user (user_id, status),
  KEY idx_run_dungeon (dungeon_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='副本对战记录';
