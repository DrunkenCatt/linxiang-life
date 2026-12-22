package com.hmdp.controller;


import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Follow;
import com.hmdp.service.IBlogService;
import com.hmdp.service.IFollowService;
import com.hmdp.service.IUserService;
import com.hmdp.utils.UserHolder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * <p>
 *  前端控制器
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@RestController
@RequestMapping("/follow")
public class FollowController {

    @Autowired
    private IFollowService followService;
    @Resource
    private IBlogService blogService;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private IUserService userService;

    @PutMapping("/{id}/{b}")
    public Result follow(@PathVariable Long id ,@PathVariable Boolean b){
        //插入或删除一条关注数据
        Long currentId = UserHolder.getUser().getId();
        if(b){
            Follow follow = new Follow();
            follow.setFollowUserId(id);
            follow.setUserId(currentId);
            follow.setCreateTime(LocalDateTime.now());
            followService.save(follow);
            stringRedisTemplate.opsForSet().add("follows:"+currentId,id.toString());

        }else{
            followService.remove(new QueryWrapper<Follow>().eq("user_id",currentId).eq("follow_user_id",id));
            stringRedisTemplate.opsForSet().remove("follows:"+currentId,id.toString());
        }
        return Result.ok();
    }

    @GetMapping("/or/not/{followUserId}")
    public Result isFollow(@PathVariable Integer followUserId ){
        //查询当前用户是否关注该作者
        Long currentId = UserHolder.getUser().getId();
        Follow follow = followService.query().eq("user_id", currentId).eq("follow_user_id", followUserId).one();
        if(follow!=null) return Result.ok(true);
        else return Result.ok(false);
    }

    @GetMapping("/common/{id}")
    private Result queryCommonFollow(@PathVariable Long id){
        Set<String> set = stringRedisTemplate.opsForSet().intersect("follows:" + id, "follows:" + UserHolder.getUser().getId());
        if(set == null || set.isEmpty()){
            return Result.ok();
        }
        List<Long> ids = set.stream().map(Long::valueOf).collect(Collectors.toList());
        List<UserDTO> userDTOs = userService.listByIds(ids).stream().map(user -> BeanUtil.copyProperties(user, UserDTO.class)).collect(Collectors.toList());

        return Result.ok(userDTOs);
    }
}
