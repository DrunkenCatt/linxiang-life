package com.hmdp.service.impl;

import cn.hutool.json.JSONUtil;
import com.hmdp.entity.ShopType;
import com.hmdp.mapper.ShopTypeMapper;
import com.hmdp.service.IShopTypeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.*;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    public List<ShopType> queryTypeList() {
        // 先从缓存查询
        String cacheJson = stringRedisTemplate.opsForValue().get(CACHE_SHOP_TYPE_KEY);
        if(cacheJson != null){
            List<ShopType> typeList = JSONUtil.toList(cacheJson, ShopType.class);
            return typeList;
        }

        // 缓存未命中，从数据库查询
        List<ShopType> typeList = query().orderByAsc("sort").list();

        // 写入缓存
        stringRedisTemplate.opsForValue().set(CACHE_SHOP_TYPE_KEY, JSONUtil.toJsonStr(typeList), CACHE_SHOP_TYPE_TTL, TimeUnit.HOURS);

        return typeList;
    }
}
