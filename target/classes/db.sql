-- ============================================================
-- 千禾小铺 · 云托管 MySQL 数据库结构
-- 由原云开发 7 个集合映射而来；时间统一为毫秒时间戳(bigint)，
-- 与云函数 Date.now() 口径一致。金额单位为分(int)。
-- 数据库名默认 zhou_shop，可在环境变量 MYSQL_DATABASE 覆盖。
-- ============================================================

CREATE DATABASE IF NOT EXISTS `zhou_shop` DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE `zhou_shop`;

-- 期/系列表
CREATE TABLE IF NOT EXISTS `series` (
  `id`          varchar(48)  NOT NULL COMMENT '期id',
  `title`       varchar(200) NOT NULL DEFAULT '' COMMENT '期名称',
  `coverUrl`    varchar(1000) NOT NULL DEFAULT '' COMMENT '封面COS地址',
  `bundlePrice` int          NOT NULL DEFAULT 0 COMMENT '本期打包价(分)',
  `picCount`    int          NOT NULL DEFAULT 0 COMMENT '本期图片数(冗余)',
  `sort`        int          NOT NULL DEFAULT 0 COMMENT '排序值',
  `status`      varchar(16)  NOT NULL DEFAULT 'online' COMMENT 'online/offline',
  `createTime`  bigint       NOT NULL DEFAULT 0,
  `updateTime`  bigint       NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_status_sort` (`status`, `sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='期/系列';

-- 插画库
CREATE TABLE IF NOT EXISTS `picture` (
  `id`         varchar(48)   NOT NULL COMMENT '插画id',
  `seriesId`   varchar(48)   NOT NULL COMMENT '所属期',
  `name`       varchar(200)  NOT NULL DEFAULT '' COMMENT '插画名称',
  `previewUrl` varchar(1000) NOT NULL DEFAULT '' COMMENT '预览缩略图COS地址(仅展示)',
  `originUrl`  varchar(1000) NOT NULL DEFAULT '' COMMENT '高清原图COS地址(私有,仅后端合成读取,接口绝不返回)',
  `price`      int           NOT NULL DEFAULT 99 COMMENT '单张价格(分)',
  `sort`       int           NOT NULL DEFAULT 0,
  `createTime` bigint        NOT NULL DEFAULT 0,
  `updateTime` bigint        NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_series_sort` (`seriesId`, `sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='插画库';

-- 绑定表：QQ 双向唯一。qq 建唯一索引；解绑时把 qq 改为 qq__unbound__<ts> 释放。
-- _openid 不建唯一索引，由服务层 getActiveBind 保证逻辑唯一，从而支持解绑后重绑。
CREATE TABLE IF NOT EXISTS `user_bind` (
  `id`           varchar(48) NOT NULL,
  `openid`       varchar(100) NOT NULL COMMENT '微信openid',
  `qq`           varchar(64)  NOT NULL COMMENT '绑定QQ(唯一;解绑追加后缀释放)',
  `bindTime`     bigint       NOT NULL DEFAULT 0,
  `source`       varchar(16)  NOT NULL DEFAULT 'mini' COMMENT 'mini/admin',
  `status`       varchar(16)  NOT NULL DEFAULT 'bound' COMMENT 'bound/unbound',
  `lastSignature` varchar(32) NOT NULL DEFAULT '' COMMENT '上次署名,供D2默认带入',
  `unbindTime`   bigint       NOT NULL DEFAULT 0,
  `unbindBy`     varchar(32)  NOT NULL DEFAULT '',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_qq` (`qq`),
  KEY `idx_openid_status` (`openid`, `status`, `bindTime`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='微信-QQ绑定';

-- 用户持有记录(藏品)
CREATE TABLE IF NOT EXISTS `user_pic` (
  `id`              varchar(48)   NOT NULL,
  `openid`          varchar(100)  NOT NULL,
  `picId`           varchar(48)   NOT NULL,
  `seriesId`        varchar(48)   NOT NULL,
  `buyType`         varchar(16)   NOT NULL DEFAULT 'single' COMMENT 'single/package',
  `watermarkStatus` varchar(16)   NOT NULL DEFAULT 'none' COMMENT 'none/processing/done/failed',
  `orderId`         varchar(64)   NOT NULL DEFAULT '',
  `picName`         varchar(200)  NOT NULL DEFAULT '' COMMENT '下单时名称快照',
  `outFileUrl`      varchar(1000) NOT NULL DEFAULT '' COMMENT '水印成品COS地址',
  `createTime`      bigint        NOT NULL DEFAULT 0,
  `doneTime`        bigint        NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_openid_pic` (`openid`, `picId`),
  KEY `idx_openid_status` (`openid`, `watermarkStatus`),
  KEY `idx_order` (`orderId`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户藏品';

-- 水印合成记录(每张图一条)
CREATE TABLE IF NOT EXISTS `watermark_record` (
  `id`         varchar(48)   NOT NULL,
  `openid`     varchar(100)  NOT NULL,
  `picId`      varchar(48)   NOT NULL,
  `batchId`    varchar(64)   NOT NULL COMMENT '批次号',
  `signature`  varchar(32)   NOT NULL DEFAULT '' COMMENT '本批锁定署名',
  `qqSnapshot` varchar(32)   NOT NULL DEFAULT '' COMMENT '初始绑定QQ快照',
  `outFileUrl` varchar(1000) NOT NULL DEFAULT '' COMMENT '高清水印成品COS地址',
  `status`     varchar(16)   NOT NULL DEFAULT 'processing' COMMENT 'processing/done/failed',
  `errorMsg`   varchar(500)  NOT NULL DEFAULT '',
  `createTime` bigint        NOT NULL DEFAULT 0,
  `doneTime`   bigint        NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_openid_pic` (`openid`, `picId`),
  KEY `idx_batch` (`batchId`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='水印合成记录';

-- 订单表(后端留痕,前端不展示)。order 为保留字,统一用反引号。
CREATE TABLE IF NOT EXISTS `order` (
  `id`            varchar(48)  NOT NULL,
  `orderId`       varchar(64)  NOT NULL COMMENT '商户订单号',
  `openid`        varchar(100) NOT NULL,
  `qqSnapshot`    varchar(32)  NOT NULL DEFAULT '',
  `seriesId`      varchar(48)  NOT NULL,
  `picIds`        text         COMMENT '图片id数组JSON;打包为["all"]',
  `unlockPicIds`  text         COMMENT '实际解锁图片id数组JSON',
  `grantedPicIds` text         COMMENT '已发放图片id数组JSON',
  `amount`        int          NOT NULL DEFAULT 0 COMMENT '金额(分)',
  `buyType`       varchar(16)  NOT NULL DEFAULT 'single',
  `payStatus`     int          NOT NULL DEFAULT 0 COMMENT '0待支付 1成功 2关闭',
  `expireTime`    bigint       NOT NULL DEFAULT 0 COMMENT '隐式兜底关单时间',
  `createTime`    bigint       NOT NULL DEFAULT 0,
  `payTime`       bigint       NOT NULL DEFAULT 0,
  `closeTime`     bigint       NOT NULL DEFAULT 0,
  `closeReason`   varchar(32)  NOT NULL DEFAULT '',
  `transactionId` varchar(100) NOT NULL DEFAULT '',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_orderid` (`orderId`),
  KEY `idx_openid_status` (`openid`, `payStatus`),
  KEY `idx_expire` (`expireTime`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单';

-- 系统配置(价格/超时/限购/水印模板参数)
CREATE TABLE IF NOT EXISTS `sys_config` (
  `id`         varchar(48) NOT NULL DEFAULT 'global',
  `valuesJson` text        NOT NULL COMMENT '配置JSON',
  `createTime` bigint      NOT NULL DEFAULT 0,
  `updateTime` bigint      NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统配置';

-- 默认配置(幂等写入)
INSERT INTO `sys_config` (`id`, `valuesJson`, `createTime`, `updateTime`)
VALUES ('global',
  '{"defaultSinglePrice":99,"orderExpireMinutes":30,"limitPerQqSeries":1,"watermarkFontSize":48,"watermarkOpacity":0.22,"watermarkAngle":-22,"watermarkColor":"#ffffff","watermarkGapX":220,"watermarkGapY":160,"watermarkLines":"signature|qq"}',
  UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000)
ON DUPLICATE KEY UPDATE `id` = `id`;
