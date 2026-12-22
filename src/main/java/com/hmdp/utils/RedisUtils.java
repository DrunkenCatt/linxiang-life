package com.hmdp.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.extra.ssh.JschUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.hmdp.entity.Shop;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.hmdp.utils.RedisConstants.*;
import static com.hmdp.utils.RedisConstants.LOCK_SHOP_KEY;

@Component
public class RedisUtils {
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    public void set(String key, Object value, Long time, TimeUnit timeUnit){
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value),time,timeUnit);
    }

    public void setByLogic(String key, Object value, Long time, TimeUnit timeUnit){
        RedisData data = RedisData.builder().data(value).expireTime(LocalDateTime.now().plusSeconds(timeUnit.toSeconds(time))
        ).build();
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(data));
    }


    public <R,ID> R queryById(String preInfix, ID id, Class<R> type, Function<ID,R> function,Long time,TimeUnit timeUnit){
        //先去redis中查找
        String json = stringRedisTemplate.opsForValue().get(preInfix + id);
        if(json!=null){
            return JSONUtil.toBean(json,type);
        }
        //没找到就去数据库中找
        R r = function.apply(id);
        if(r==null) set(preInfix+id,"",time,timeUnit);
        else set(preInfix+id,r,time,timeUnit);
        return r;
    }

    private static final ExecutorService CACHE_REBUILD_EXECUTOR =
            Executors.newFixedThreadPool(10);

    public <R,ID> R queryByIdWithLogicExpire(String prefix,ID id,Class<R> type,Function<ID,R> function,Long time,TimeUnit timeUnit) {
        LocalDateTime now = LocalDateTime.now();
        //先去redis中查找
        String json = stringRedisTemplate.opsForValue().get(prefix + id);
        if(json==null){
            return null;
        }
        RedisData data = JSONUtil.toBean(json, RedisData.class);
        JSONObject jsonObject= (JSONObject) data.getData();
        R r = JSONUtil.toBean(jsonObject, type);
        LocalDateTime expireTime = data.getExpireTime();
        if(now.isBefore(expireTime)){
            return r;
        }
        boolean lock = tryLock(String.valueOf(id));
        if(lock){//获取锁重建线程实现更新缓存？
            CACHE_REBUILD_EXECUTOR.execute(()->{
                        try {
                            R r1 = function.apply(id);
                            RedisData redisData = new RedisData();
                            redisData.setData(r1);
                            redisData.setExpireTime(LocalDateTime.now().plusSeconds(20L));
                            stringRedisTemplate.opsForValue().set(prefix+id,JSONUtil.toJsonStr(redisData));
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        } finally {
                            unLock(String.valueOf(id));
                        }
                    }
            );
        }
        return r;
    }
    private boolean tryLock(String key){
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(LOCK_SHOP_KEY + key, "1", LOCK_SHOP_TTL, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }

    private void unLock(String key){
        stringRedisTemplate.delete(LOCK_SHOP_KEY + key);
    }
}
