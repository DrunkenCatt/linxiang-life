package com.hmdp.utils;


import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Component
public class RedisIdWorker {


    private static final long BEGIN_TIMESTAMP=1640995200L;
    private static final long BITS=32L;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    public long nextId(String prefix){
        //生成时间戳
        LocalDateTime now = LocalDateTime.now();
        long timeStamp = now.toEpochSecond(ZoneOffset.UTC);
        timeStamp=timeStamp-BEGIN_TIMESTAMP;
        //生成自增序列号
        String date = now.format(DateTimeFormatter.ofPattern("yyyy:MM:dd"));
        long s=stringRedisTemplate.opsForValue().increment("icr:"+prefix+":"+date);
        return timeStamp << BITS | s;
    }
}
