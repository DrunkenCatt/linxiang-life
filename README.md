# 邻享生活 · 本地生活优惠与商户服务平台

面向本地生活服务的 Java 后端原型，提供商户查询、优惠券秒杀和探店互动。[原型开发记录](https://gitee.com/drunken_cat/hm-dianping)

## 原型功能

- 商户查询和缓存。使用缓存空值处理缓存穿透，使用逻辑过期和异步重建缓解热点缓存击穿。
- 优惠券秒杀。使用 Redis Lua 原子校验时段、库存和一人一单，Redis Stream 与 RabbitMQ 共同完成可靠异步下单，消费端使用数据库条件更新保障库存一致性。
- 探店和用户互动。支持笔记、点赞、关注、关注动态、附近商户和签到。

Redis Stream 负责本地预下单转发，RabbitMQ 负责可靠投递和重试。订单提供模拟支付回调、主动取消和超时关单。

## 本地运行

需要 JDK 8、Maven、MySQL 和 Redis 5 或更新版本。后端默认监听 `8081`，默认连接本机 MySQL `3306` 和 Redis `6379`。

1. 创建空的 MySQL 库 `hmdp`，将 [数据库表结构](src/main/resources/db/hmdp.sql)导入该库。SQL 仅包含表结构，可按需录入演示数据。
2. 设置环境变量 `DB_USERNAME` 和 `DB_PASSWORD`。如果 Redis 启用了认证，也设置 `REDIS_PASSWORD`。
3. 启动 RabbitMQ，并确保应用账号拥有 linxiang.events 交换机及队列的声明权限。应用启动时会自动声明交换机、订单队列、缓存队列和死信队列。

   ```text
   XGROUP CREATE stream.orders g1 0 MKSTREAM
   ```

4. 启动后端。

   ```shell
   mvn spring-boot:run
   ```

图片上传依赖原型配置的静态文件目录，相关路径位于 [SystemConstants.java](src/main/java/com/hmdp/utils/SystemConstants.java)。
