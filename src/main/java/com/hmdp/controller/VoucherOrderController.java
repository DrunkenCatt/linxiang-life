package com.hmdp.controller;


import com.hmdp.dto.Result;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.UserHolder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;

/**
 * <p>
 *  前端控制器
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@RestController
@RequestMapping("/voucher-order")
public class VoucherOrderController {

    @Resource
    private IVoucherOrderService orderService;

    @PostMapping("/{id}/pay")
    public Result pay(@PathVariable("id") Long orderId) {
        return orderService.payOrder(orderId, UserHolder.getUser().getId())
                ? Result.ok() : Result.fail("订单状态不允许支付");
    }

    @PostMapping("/{id}/cancel")
    public Result cancel(@PathVariable("id") Long orderId) {
        return orderService.cancelOrder(orderId, UserHolder.getUser().getId())
                ? Result.ok() : Result.fail("订单状态不允许取消");
    }

    @PostMapping("seckill/{id}")
    public Result seckillVoucher(@PathVariable("id") Long voucherId) {
        return orderService.seckillVoucher(voucherId);
    }
}
