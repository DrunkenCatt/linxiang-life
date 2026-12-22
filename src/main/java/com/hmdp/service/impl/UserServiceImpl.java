package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.lang.UUID;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.LoginFormDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.User;
import com.hmdp.mapper.UserMapper;
import com.hmdp.service.IUserService;
import com.hmdp.utils.RegexUtils;
import com.hmdp.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.core.io.ClassPathResource;
import org.springframework.beans.factory.annotation.Value;
import java.util.Collections;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpSession;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.*;
import com.hmdp.utils.RateLimiter;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
@Slf4j
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    private static final DefaultRedisScript<Long> CONSUME_CODE =
            new DefaultRedisScript<>();

    static {
        CONSUME_CODE.setLocation(new ClassPathResource("consume-code.lua"));
        CONSUME_CODE.setResultType(Long.class);
    }

    @Value("${app.auth.log-demo-code:false}")
    private boolean logDemoCode;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Autowired
    private RateLimiter rateLimiter;

    @Override
    public Result sendCode(String phone, HttpSession session) {
        if(RegexUtils.isPhoneInvalid(phone)){
            return Result.fail("手机号格式错误");
        }

        if (!rateLimiter.allow(LOGIN_CODE_KEY + "limit:" + phone, 5, 600_000L)) {
            return Result.fail("验证码请求过于频繁");
        }
        String code = RandomUtil.randomNumbers(6);
        stringRedisTemplate.opsForValue().set(LOGIN_CODE_KEY + phone, code, LOGIN_CODE_TTL, TimeUnit.MINUTES);
        if (logDemoCode) {
            log.info("演示验证码 {}", code);
        }
        return Result.ok();
    }

    @Override
    public Result login(LoginFormDTO loginForm, HttpSession session) {
        String phone=loginForm.getPhone();
        if(RegexUtils.isPhoneInvalid(phone)){
            return Result.fail("手机号格式错误");
        }
        String code = loginForm.getCode();
        if (code == null || !code.matches("[0-9]{6}") ||
                !Long.valueOf(1L).equals(stringRedisTemplate.execute(
                        CONSUME_CODE, Collections.singletonList(LOGIN_CODE_KEY + phone), code))) {
            return Result.fail("验证码错误或已过期");
        }
        User user = query().eq("phone", phone).one();
        if(user==null){
            user=new User();
            user.setPhone(phone);
            user.setNickName("user_"+RandomUtil.randomString(10));
            save(user);
        }

        //session.setAttribute("user", BeanUtil.copyProperties(user, UserDTO.class));
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        Map<String, Object> userMap = BeanUtil.beanToMap(userDTO, new HashMap<>(),
                CopyOptions.create()
                        .setIgnoreNullValue(true)
                        .setFieldValueEditor((fieldName, fieldValue) -> fieldValue.toString()));
        String token=UUID.randomUUID().toString(true);
        String tokenKey = LOGIN_USER_KEY + token;
        stringRedisTemplate.opsForHash().putAll(tokenKey, userMap);
        stringRedisTemplate.expire(tokenKey, LOGIN_USER_TTL, TimeUnit.MINUTES);

        return Result.ok(token);
    }

    @Override
    public Result logout(String token) {
        stringRedisTemplate.delete(LOGIN_USER_KEY + token);
        return Result.ok();
    }

    @Override
    public Result userSign() {
        UserDTO user = UserHolder.getUser();
        LocalDate now = LocalDate.now();
        //指定日期格式
        String suffix = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key=USER_SIGN_KEY+user.getId()+suffix;
        //怎么获取今天是本月第几天，这个作为偏移量
        int day = now.getDayOfMonth();
        stringRedisTemplate.opsForValue().setBit(key,day-1,true);
        return Result.ok();
    }

    @Override
    public Result getUserAllSign() {
        UserDTO user = UserHolder.getUser();
        LocalDate now = LocalDate.now();
        //指定日期格式
        String suffix = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key=USER_SIGN_KEY+user.getId()+suffix;
        //怎么获取今天是本月第几天，这个作为偏移量
        int day = now.getDayOfMonth();
        List<Long> res = stringRedisTemplate.opsForValue().bitField(key,
                BitFieldSubCommands.create().get(BitFieldSubCommands.BitFieldType.unsigned(day)).valueAt(0));
        Long num = res.get(0);
        int count=0;
        for(;num!=0;num>>>=1){
            if((num&1)==1){
                count++;
            }
        }
        return Result.ok(count);

    }
}
