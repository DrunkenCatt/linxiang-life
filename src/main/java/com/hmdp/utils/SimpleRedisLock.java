package com.hmdp.utils;

import cn.hutool.core.lang.UUID;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

public class SimpleRedisLock implements  ILock{


    private StringRedisTemplate stringRedisTemplate;
    private String name;


    public SimpleRedisLock(StringRedisTemplate stringRedisTemplate, String name) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.name = name;
    }

    private static final String KEY_PREFIX="lock:";
    private static final String UUID_PREFIX=UUID.randomUUID(true)+"-";
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT ;

    static {
        UNLOCK_SCRIPT=new DefaultRedisScript<>();
        UNLOCK_SCRIPT.setLocation(new ClassPathResource("unlock.lua"));
        UNLOCK_SCRIPT.setResultType(Long.class);

    }
    @Override
    public boolean tryLock(long timeoutSec) {

        long id =Thread.currentThread().getId();

        Boolean b = stringRedisTemplate.opsForValue().setIfAbsent(KEY_PREFIX + name, UUID_PREFIX+String.valueOf(id), timeoutSec, TimeUnit.MINUTES);
        //当心拆箱
        return Boolean.TRUE.equals(b);
    }


    @Override
    public void unlock() {
        stringRedisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(KEY_PREFIX+name),UUID_PREFIX+Thread.currentThread().getId());
    }
//    @Override
//    public void unlock() {
//        //当前线程标识
//        String s = UUID_PREFIX + Thread.currentThread().getId();
//        //该用户锁的标识
//        String s1 = stringRedisTemplate.opsForValue().get(KEY_PREFIX + name);
//        if(s.equals(s1)) stringRedisTemplate.delete(KEY_PREFIX + name);
//    }
}
