package com.hmdp.controller;

import com.hmdp.dto.Result;
import com.hmdp.service.VisitorStatsService;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;

@RestController
@RequestMapping("/stats")
public class StatsController {
    @Resource
    private VisitorStatsService stats;

    @PostMapping("/uv/visit")
    public Result recordVisit(@RequestParam String visitorId) {
        return Result.ok(stats.record(visitorId));
    }

    @GetMapping("/uv")
    public Result countVisitors() {
        return Result.ok(stats.count());
    }
}