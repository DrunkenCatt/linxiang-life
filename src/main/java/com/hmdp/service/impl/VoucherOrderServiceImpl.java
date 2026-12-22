package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.hmdp.dto.Result;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.utils.RedisIdWorker;
import com.hmdp.utils.UserHolder;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.aop.framework.AopContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {
    @Resource
    private ISeckillVoucherService iSeckillVoucherService;

    @Resource
    private RedisIdWorker redisIdWorker;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private RedissonClient redissonClient;

    private static final DefaultRedisScript<Long> JUDGE_SCRIPT ;

    static {
        JUDGE_SCRIPT=new DefaultRedisScript<>();
        JUDGE_SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
        JUDGE_SCRIPT.setResultType(Long.class);

    }
    private static final ExecutorService SECKILL_ORDER_EXECUTOR = Executors.newSingleThreadExecutor();

    @PostConstruct
    private void init() {
        // 注释掉后台订单处理线程，避免应用关闭时 Redis 连接被销毁导致的错误
         SECKILL_ORDER_EXECUTOR.submit(new VoucherOrderHandler());
    }
    private class VoucherOrderHandler implements Runnable{
        String queueName="stream.orders";
        @Override
        public void run() {
            while (true){
                try {
                    // 1.获取消息队列中的订单信息
                    List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                            Consumer.from("g1", "c1"),
                            StreamReadOptions.empty().count(1).block(Duration.ofSeconds(2)),
                            StreamOffset.create(queueName, ReadOffset.lastConsumed())

                    );
                    //2.无消息
                    if(list==null||list.isEmpty()){
                        continue;
                    }
                    //3.有消息则解析为订单对象
                    MapRecord<String, Object, Object> mapRecord = list.get(0);
                    Map<Object, Object> map = mapRecord.getValue();
                    VoucherOrder voucherOrder = BeanUtil.fillBeanWithMap(map, new VoucherOrder(), true);
                    //4.创建订单
                    createVoucherOrder(voucherOrder);
                    //5.ack
                    stringRedisTemplate.opsForStream().acknowledge(queueName,"g1",mapRecord.getId());
                } catch (Exception e) {
                    log.error("处理订单异常", e);
                    handlePendingList();
                }
            }
        }

        private void handlePendingList() {
            while (true){
                try {
                    // 1.获取pending队列中的订单信息
                    List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                            Consumer.from("g1", "c1"),
                            StreamReadOptions.empty().count(1),
                            StreamOffset.create(queueName, ReadOffset.from("0"))

                    );
                    //2.无消息
                    if(list==null||list.isEmpty()){
                        break;
                    }
                    //3.有消息则解析为订单对象
                    MapRecord<String, Object, Object> mapRecord = list.get(0);
                    Map<Object, Object> map = mapRecord.getValue();
                    VoucherOrder voucherOrder = BeanUtil.fillBeanWithMap(map, new VoucherOrder(), true);
                    //4.创建订单
                    createVoucherOrder(voucherOrder);
                    //5.ack
                    stringRedisTemplate.opsForStream().acknowledge(queueName,"g1",mapRecord.getId());
                } catch (Exception e) {
                    log.error("处理pending队列订单异常", e);
                    try {
                        Thread.sleep(20);
                    } catch (InterruptedException ex) {
                        throw new RuntimeException(ex);
                    }
                }
            }
        }
    }
    //阻塞队列方式
//    private BlockingQueue<VoucherOrder> orderTasks = new ArrayBlockingQueue<>(1024 * 1024);
//    private class VoucherOrderHandler implements Runnable{
//
//        @Override
//        public void run() {
//            while (true){
//                try {
//                    // 1.获取队列中的订单信息
//                    VoucherOrder voucherOrder = orderTasks.take();
//                    // 2.创建订单
//                    createVoucherOrder(voucherOrder);
//                } catch (Exception e) {
//                    log.error("处理订单异常", e);
//                }
//            }
//        }
//    }
    private void createVoucherOrder(VoucherOrder voucherOrder) {
        Long userId = voucherOrder.getUserId();
        Long voucherId = voucherOrder.getVoucherId();
        // 创建锁对象
        RLock redisLock = redissonClient.getLock("lock:order:" + userId);
        // 尝试获取锁
        boolean isLock = redisLock.tryLock();
        // 判断
        if (!isLock) {
            // 获取锁失败，直接返回失败或者重试
            log.error("不允许重复下单！");
            return;
        }

        try {
            proxy.getResult(voucherOrder);
        } finally {
            // 释放锁
            redisLock.unlock();
        }
    }

    private IVoucherOrderService proxy;
    //消息队列版本
    public Result seckillVoucher(Long voucherId) {
        Long id = UserHolder.getUser().getId();
        long orderId = redisIdWorker.nextId("order");
        Long number = stringRedisTemplate.execute(JUDGE_SCRIPT, Collections.emptyList(), voucherId.toString()
                , id.toString(),String.valueOf(orderId));

        int i = number.intValue();
        if(i!=0) return Result.fail(i == 1? "库存不足" : "用户不能重复购买");
        //为0则幽泽哥购买将优惠卷id，用户id和订单id(预下单先生成)插入阻塞队列异步进行下单

        //返回订单id
        proxy=(IVoucherOrderService) AopContext.currentProxy();
        return Result.ok(orderId);
    }


    //使用阻塞队列版本
//    public Result seckillVoucher(Long voucherId) {
//        Long id = UserHolder.getUser().getId();
//        Long number = stringRedisTemplate.execute(JUDGE_SCRIPT, Collections.emptyList(), voucherId.toString()
//                , id.toString());
//
//        int i = number.intValue();
//        if(i!=0) return Result.fail(i == 1? "库存不足" : "用户不能重复购买");
//        //为0则幽泽哥购买将优惠卷id，用户id和订单id(预下单先生成)插入阻塞队列异步进行下单
//        long orderId = redisIdWorker.nextId("order");
//        VoucherOrder voucherOrder = new VoucherOrder();
//        voucherOrder.setId(orderId);
//        voucherOrder.setVoucherId(voucherId);
//        voucherOrder.setUserId(id);
//        orderTasks.add(voucherOrder);
//        //返回订单id
//        proxy=(IVoucherOrderService) AopContext.currentProxy();
//        return Result.ok(orderId);
//    }


        //纯后端版本
//    public Result seckillVoucher(Long voucherId) {
//        SeckillVoucher voucher = iSeckillVoucherService.getById(voucherId);
//        LocalDateTime now = LocalDateTime.now();
//        if(!now.isAfter(voucher.getBeginTime())){
//            return Result.fail("秒杀未开始");
//        }
//        if(!now.isBefore(voucher.getEndTime())){
//            return Result.fail("秒杀已结束");
//        }
//        if(voucher.getStock()<1){
//            return Result.fail("优惠卷不足");
//        }
//        Long id = UserHolder.getUser().getId();
////        synchronized (id.toString().intern()){
////            IVoucherOrderService iVoucherOrderService = (IVoucherOrderService) AopContext.currentProxy();
////            return iVoucherOrderService.getResult(voucherId);
////        }
////        SimpleRedisLock order = new SimpleRedisLock(stringRedisTemplate, "order:"+id);
////        boolean lock = order.tryLock(5);
//        RLock rLock = redissonClient.getLock("lock:order:");
//        boolean lock = rLock.tryLock();
//        if(!lock){
//            return Result.fail("不允许重复下单");
//        }
//
//        try {
//            IVoucherOrderService iVoucherOrderService = (IVoucherOrderService) AopContext.currentProxy();
//            return iVoucherOrderService.getResult(voucherId);
//        } catch (IllegalStateException e) {
//            throw new RuntimeException(e);
//        } finally {
//            rLock.unlock();
//        }
//    }


    @Transactional
    public Result getResult(VoucherOrder voucherOrder) {
        Long voucherId = voucherOrder.getVoucherId();
        Long userId = voucherOrder.getUserId();
        VoucherOrder order = query()
                .eq("voucher_id", voucherId)
                .eq("user_id", userId).one();
        if(order!=null) return Result.fail("用户已经存在该优惠");
        boolean update = iSeckillVoucherService.update()
                //.set("stock", voucher.getStock() - 1)
                .setSql("stock=stock-1")
                .eq("voucher_id", voucherId)
                .gt("stock",0)
                .update();
        if(!update) return Result.fail("优惠卷不足");
        save(voucherOrder);

        return Result.ok(voucherOrder.getId());
    }
}
