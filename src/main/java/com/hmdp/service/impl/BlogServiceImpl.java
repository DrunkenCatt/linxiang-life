package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.BooleanUtil;
import cn.hutool.setting.SettingUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hmdp.dto.Result;
import com.hmdp.dto.ScrollResult;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Blog;
import com.hmdp.entity.Follow;
import com.hmdp.entity.User;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.service.IBlogService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.service.IFollowService;
import com.hmdp.service.IUserService;
import com.hmdp.utils.SystemConstants;
import com.hmdp.utils.UserHolder;
import jodd.util.StringUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.hmdp.utils.SystemConstants.DEFAULT_PAGE_SIZE;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
@Slf4j
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {


    @Resource
    StringRedisTemplate stringRedisTemplate;

    @Resource
    private IUserService userService;

    @Resource
    private IFollowService followService;

    @Override
    public Result saveBlog(Blog blog) {
        // 获取登录用户
        UserDTO user = UserHolder.getUser();
        blog.setUserId(user.getId());
        // 保存探店博文
        boolean save = save(blog);
        if(!save) return Result.fail("保存博客失败");
        //查询作者所有粉丝并且推送博客id到收件箱
        List<Follow> follows = followService.query().eq("follow_user_id", user.getId()).list();
        for (Follow follow : follows) {
            Long id = follow.getUserId();
            stringRedisTemplate.opsForZSet().add("feed:"+id,blog.getId().toString(),System.currentTimeMillis());
        }
        // 返回id
        return Result.ok(blog.getId());
    }

    @Override
    public Result likeBlog(Long id) {
        Long userId = UserHolder.getUser().getId();
        Double b = stringRedisTemplate.opsForZSet().score("like:blog:" + id, userId.toString());
        if(b==null){
            stringRedisTemplate.opsForZSet().add("like:blog:" + id, userId.toString(),System.currentTimeMillis());
            update().setSql("liked = liked + 1").eq("id",id).update();
        }else{
            stringRedisTemplate.opsForZSet().remove("like:blog:" + id, userId.toString());
            update().setSql("liked = liked - 1").eq("id",id).update();
        }
        return Result.ok();
    }

    @Override
    public Result queryHotBlog(Integer current) {
        // 根据用户查询
        Page<Blog> page = query()
                .orderByDesc("liked")
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // 获取当前页数据
        List<Blog> records = page.getRecords();
        // 查询用户
        records.forEach(blog ->{
            queryBlogUser(blog);
            isLiked(blog);
            log.info("输出用户id:{}",UserHolder.getUser());
        });
        return Result.ok(records);
    }

    @Override
    public Result getBlogById(Integer id) {

        Blog blog = getById(id);
        if(blog==null) return Result.fail("不存在");
        queryBlogUser(blog);
        isLiked(blog);
        return Result.ok(blog);
    }

    @Override
    public Result queryBlogLikes(Long id) {
        //查询top5 id
        Set<String> set = stringRedisTemplate.opsForZSet().range("like:blog:" + id, 0, 4);
        if(set==null || set.isEmpty()) return Result.ok(Collections.emptyList());
        List<Long> ids = set.stream().map(Long::valueOf).collect(Collectors.toList());
        //根据id查询用户
        String join = StringUtil.join(ids, ",");
        List<User> users = userService.query().in("id",ids).last("ORDER BY FIELD (id,"+join+")").list();
        List<UserDTO> collect = users.stream().map(user -> BeanUtil.copyProperties(user, UserDTO.class)).collect(Collectors.toList());

        return Result.ok(collect);
    }

    @Override
    public Result queryBlogOfFollow(Long max, Integer offset) {
        Long id = UserHolder.getUser().getId();
        //从收件箱中找到所有的博客信息
        Set<ZSetOperations.TypedTuple<String>> set = stringRedisTemplate.opsForZSet()
                .reverseRangeByScoreWithScores("feed:" + id, 0, max, offset, 2);
        if(set==null || set.isEmpty()) return  Result.fail("查找失败");

        List<Long> ids = new ArrayList<>();
        long minTime=0l;
        int os=1;
        for (ZSetOperations.TypedTuple<String> typedTuple : set) {
            ids.add(Long.valueOf(typedTuple.getValue()));
            long time=typedTuple.getScore().longValue();
            if(time==minTime){
                os++;
            }else{
                os=1;
                minTime=time;
            }
        }
        String join = StringUtil.join(ids, ",");
        List<Blog> blogs = query().in("id",ids).last("ORDER BY FIELD (id,"+join+")").list();
        for (Blog blog : blogs) {
            queryBlogUser(blog);
            isLiked(blog);
        }
        ScrollResult scrollResult = ScrollResult.builder()
                .list(blogs)
                .minTime(minTime)
                .offset(os)
                .build();
        return Result.ok(scrollResult);
    }

    private void isLiked(Blog blog) {
        if(UserHolder.getUser()==null){
            return ;
        }
        Long userId = UserHolder.getUser().getId();
        Double b = stringRedisTemplate.opsForZSet().score("like:blog:" + blog.getId(), userId.toString());
        blog.setIsLike(b!=null);
    }

    private void queryBlogUser(Blog blog) {
        User user = userService.getById(blog.getUserId());
        blog.setIcon(user.getIcon());
        blog.setName(user.getNickName());
    }
}
