# 邻享生活 · 本地生活优惠与商户服务平台

基于黑马点评课程项目的 Java 后端练习原型，包含商户查询、优惠券秒杀和探店互动。[原型开发记录](https://gitee.com/drunken_cat/hm-dianping)

## 原型功能

- 商户查询和缓存。使用缓存空值处理缓存穿透，使用逻辑过期和异步重建缓解热点缓存击穿。
- 优惠券秒杀。使用 Redis Lua 校验库存及一人一单，使用 Redis Stream 异步处理订单，消费端使用 Redisson 锁和数据库库存条件更新。
- 探店和用户互动。支持笔记、点赞、关注、关注动态、附近商户和签到。

秒杀原型里的消息队列使用 Redis Stream。

## 本地运行

需要 JDK 8、Maven、MySQL 和 Redis 5 或更新版本。后端默认监听 `8081`，默认连接本机 MySQL `3306` 和 Redis `6379`。

1. 创建空的 MySQL 库 `hmdp`，将 [数据库表结构](src/main/resources/db/hmdp.sql)导入该库。SQL 仅包含表结构，可按需录入演示数据。
2. 设置环境变量 `DB_USERNAME` 和 `DB_PASSWORD`。如果 Redis 启用了认证，也设置 `REDIS_PASSWORD`。
3. 在 Redis 中初始化秒杀消费组。下面的命令在 Redis CLI 中运行一次。

   ```text
   XGROUP CREATE stream.orders g1 0 MKSTREAM
   ```

4. 启动后端。

   ```shell
   mvn spring-boot:run
   ```

图片上传依赖原型配置的静态文件目录，相关路径位于 [SystemConstants.java](src/main/java/com/hmdp/utils/SystemConstants.java)。
