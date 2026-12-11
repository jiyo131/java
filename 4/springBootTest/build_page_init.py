# -*- coding: utf-8 -*-
"""重新拼接 star_page_init.sql（独立交付版建库脚本）
内容 = CREATE DATABASE + schema.sql 全部建表 DDL + data.sql 全部种子 + 演示账号 admin
用法: python build_page_init.py  (在 springBootTest 目录下运行)
"""
import re
from pathlib import Path

ROOT = Path(r"D:/workSpace/java/4")
RES = ROOT / "springBootTest" / "src" / "main" / "resources"
OUT = ROOT / "star_page_init.sql"

ADMIN_PASSWORD = "123456"  # 明文存储
header = """-- ============================================================================
-- 涂山人物志 · 独立交付版建库脚本（自动生成，勿手改）
-- 生成方式: springBootTest/build_page_init.py（拼接 schema.sql + data.sql）
-- 内容: CREATE DATABASE swallowed_star + 全部 18 张表 DDL + 全部种子数据
--       （4 分类 / 18 档案 / 10 委托 / 12 商品 / 6 拍品 / 5 副本 等）
--       + 演示账号 admin（明文密码，口令 123456，管理员权限）
-- 用法: mysql -uroot -p123456 --default-character-set=utf8mb4 < star_page_init.sql
-- 全幂等: CREATE TABLE IF NOT EXISTS + INSERT IGNORE，重复执行不产生重复数据。
--        （老库补列用的 ALTER 已剥离——建表 DDL 已含全部列，重新执行不会因
--          Duplicate column 中断；老库升级请交给后端启动时的幂等迁移。）
-- 注意: 后端 schema.sql / data.sql 修改后，需重新运行生成脚本同步本文件。
-- ============================================================================

CREATE DATABASE IF NOT EXISTS swallowed_star DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_general_ci;
USE swallowed_star;

"""

footer = f"""
-- ============================================================================
-- 演示账号 admin / 123456（明文密码，permission=0 管理员权限）
-- ============================================================================
INSERT IGNORE INTO star_user (id, username, password, nickname, avatar, status, permission) VALUES
(1, 'admin', '{ADMIN_PASSWORD}', '涂山红娘', '/avatars/tushan-honghong.jpg', 1, 0);
"""


def strip_old_db_migrations(sql: str) -> str:
    """剥离只用于「老库补列」的幂等 ALTER 语句。

    schema.sql 里的 ALTER TABLE ... ADD COLUMN 是给已有数据库补列的，
    由后端 spring.sql.init.continue-on-error=true 容忍重复列错误；
    但独立交付脚本是用 mysql 客户端一次性执行的，遇到 Duplicate column 会中断后续语句，
    因此这里把它们去掉——新建库的 CREATE TABLE 已经包含这些列。
    """
    # 只匹配「行尾的分号」作为语句结束——ALTER 的 COMMENT 里可能含 data:image/...;base64 这类分号
    sql = re.sub(r"(?ms)^ALTER TABLE\b.*?;[ \t]*(?=\n|$)", "", sql)
    # 顺带清掉因此变成空行的迁移小标题注释（保留其它注释）
    sql = re.sub(r"(?m)^--\s*\d+\)\s*(头像|图标图片化).*$", "", sql)
    sql = re.sub(r"(?m)^--.*(幂等 ALTER|Duplicate column|continue-on-error|新增列|补列的).*$", "", sql)
    sql = re.sub(r"\n{3,}", "\n\n", sql)
    return sql


schema = (RES / "schema.sql").read_text(encoding="utf-8")
data = (RES / "data.sql").read_text(encoding="utf-8")

schema = strip_old_db_migrations(schema)

# 去掉两个源文件自身的头部大注释块中与后端启动相关的描述，保留原文即可（无副作用）
content = header + schema.strip() + "\n\n" + data.strip() + "\n" + footer
OUT.write_text(content, encoding="utf-8")
print("written:", OUT, len(content), "chars")

