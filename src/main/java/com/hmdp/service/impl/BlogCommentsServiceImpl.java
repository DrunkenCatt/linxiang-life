package com.hmdp.service.impl;

import com.hmdp.entity.BlogComments;
import com.hmdp.dto.Result;
import com.hmdp.entity.User;
import java.time.LocalDateTime;
import java.util.List;
import com.hmdp.mapper.BlogCommentsMapper;
import com.hmdp.service.IBlogCommentsService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class BlogCommentsServiceImpl extends ServiceImpl<BlogCommentsMapper, BlogComments> implements IBlogCommentsService {

    @Override
    public Result create(BlogComments comment, Long userId) {
        if (comment.getBlogId() == null || comment.getContent() == null ||
                comment.getContent().trim().isEmpty() || comment.getContent().length() > 500) {
            return Result.fail("评论内容无效");
        }
        comment.setId(null).setUserId(userId).setLiked(0).setStatus(false)
                .setCreateTime(LocalDateTime.now()).setUpdateTime(LocalDateTime.now());
        return save(comment) ? Result.ok(comment.getId()) : Result.fail("评论保存失败");
    }

    @Override
    public Result listByBlog(Long blogId) {
        List<BlogComments> comments = query().eq("blog_id", blogId).eq("status", false)
                .orderByDesc("create_time").list();
        return Result.ok(comments);
    }

    @Override
    public Result removeByUser(Long id, Long userId) {
        return remove(query().eq("id", id).eq("user_id", userId)) ? Result.ok() : Result.fail("评论不存在");
    }
}
