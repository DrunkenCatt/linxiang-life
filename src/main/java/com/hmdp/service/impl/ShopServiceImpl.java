package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hmdp.dto.Result;
import com.hmdp.entity.Shop;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.service.IShopService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.utils.RedisUtils;
import com.hmdp.utils.SystemConstants;
import jodd.util.StringUtil;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;

import java.util.*;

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
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {


    @Resource
    StringRedisTemplate stringRedisTemplate;

    @Override
    public Result queryShopByType(Integer typeId, Integer current, Double x, Double y) {
        if(x==null||y==null){
            // 根据类型分页查询
            Page<Shop> page = query()
                    .eq("type_id", typeId)
                    .page(new Page<>(current, SystemConstants.DEFAULT_PAGE_SIZE));
            // 返回数据
            return Result.ok(page.getRecords());
        }
        //2.计算分页数
        int from=(current-1)*SystemConstants.DEFAULT_PAGE_SIZE;
        int end=current*SystemConstants.DEFAULT_PAGE_SIZE;
        //3.查询redis(根据坐标查询半径五公里内的成员并携带距离)并进行分页
        // 查询 redis，根据距离排序，分页查询周围 5 公里内的店铺
        String key = SHOP_GEO_KEY + typeId;  // shopGeoKey 是保存店铺坐标的 key
        GeoResults<RedisGeoCommands.GeoLocation<String>> results = stringRedisTemplate.opsForGeo().radius(
                key,
                new Circle(new Point(x, y), new Distance(5000)),  // 半径 5km
                RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs()
                        .sortAscending().includeDistance()    // 包括距离信息
                        .limit(end)           // 分页：返回条数,从0开始
        );

        // 4. 解析 id
        if (results == null) {
            return Result.ok(Collections.emptyList());
        }
        //五公里内所有店铺，还没分页
        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> list = results.getContent();

        // 4.1. 截取 from ~ end 的部分
        if(list.size()<=from){
            return Result.ok(Collections.emptyList());
        }
        List<Long> ids=new ArrayList<>(list.size());
        Map<String,Double> dis=new HashMap<>(list.size());
        list.stream().skip(from).forEach(result -> {
            // 4.2. 获取店铺 id
            String shopIdStr = result.getContent().getName();
            ids.add(Long.valueOf(shopIdStr));
            // 4.3. 获取距离
            Distance distance = result.getDistance();
            dis.put(shopIdStr,distance.getValue());
            // 此处可以根据 shopIdStr 查询店铺信息
        });
        String join = StringUtil.join(ids, ",");
        List<Shop> shops = query().in("id", ids).last("ORDER BY FIELD (id," + join + ")").list();
        for (Shop shop : shops) {
            shop.setDistance(dis.get(shop.getId().toString()));
        }
        return Result.ok(shops);
    }

    @Resource
    private RedisUtils redisUtils;

    @Override
    public Shop queryShopById(Long id) {
        return redisUtils.queryShop(id, this::getById);
    }
}
