-- 连接维护库 postgres 后单独执行，开启自动提交，不要放在事务中。
-- 仅首次建库需要。已有同名库时跳过本文件，不删除或重建原库。
CREATE DATABASE map_matching_workbench;
