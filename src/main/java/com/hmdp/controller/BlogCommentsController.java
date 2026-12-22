package com.hmdp.controller;

import com.hmdp.dto.Result;
import com.hmdp.entity.BlogComments;
import com.hmdp.service.IBlogCommentsService;
import com.hmdp.utils.UserHolder;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;

@RestController
@RequestMapping("/blog-comments")
public class BlogCommentsController {
    @Resource
    private IBlogCommentsService comments;

    @PostMapping
    public Result create(@RequestBody BlogComments comment) {
        return comments.create(comment, UserHolder.getUser().getId());
    }

    @GetMapping("/of/blog/{blogId}")
    public Result list(@PathVariable Long blogId) {
        return comments.listByBlog(blogId);
    }

    @DeleteMapping("/{id}")
    public Result remove(@PathVariable Long id) {
        return comments.removeByUser(id, UserHolder.getUser().getId());
    }
}
